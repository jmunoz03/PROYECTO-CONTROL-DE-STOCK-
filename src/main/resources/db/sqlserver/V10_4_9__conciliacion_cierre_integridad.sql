/* ============================================================================
   FIRME38 - ETAPA 10.4.9
   Cierre de integridad y refresco de borradores - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Implementa:
   - Unicidad en base de ClaveAnulacion para Conciliacion y ExtractoImportacion
     mediante indices unicos filtrados.
   - Rechazo de reutilizacion de una clave de anulacion en la otra entidad.
   - SP_Fin_Conciliacion_Crear: valida el payload de un replay y calcula
     SaldoEsperado/Diferencia desde el estado BORRADOR.
   - SP_Fin_Conciliacion_Asociar: valida que los movimientos pertenezcan al
     periodo de la conciliacion.
   - SP_Fin_Conciliacion_Desasociar: exige motivo.
   - SP_Fin_Conciliacion_Refrescar: agrega movimientos nuevos del periodo a un
     borrador de forma idempotente, auditada y sin duplicar vinculos.
   ----------------------------------------------------------------------------
   Codigos de error de negocio:
     54000-54099 validacion (HTTP 400)
     54100-54199 conflicto/idempotencia/concurrencia (HTTP 409)
     54200-54299 recurso inexistente o protegido (HTTP 404/409)
     54300-54399 autorizacion (HTTP 403)
   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No modifica MovimientoFinanciero, saldos ni StockActual.
   - No ejecuta DELETE/TRUNCATE/DROP sobre datos historicos.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO

/* ----------------------------------------------------------------------------
   0. PREFLIGHT: no debe haber claves de anulacion duplicadas ni cruzadas.
   ---------------------------------------------------------------------------- */
IF EXISTS (
    SELECT 1 FROM dbo.Conciliacion
    WHERE ClaveAnulacion IS NOT NULL
    GROUP BY ClaveAnulacion
    HAVING COUNT(*) > 1
)
BEGIN
    THROW 54260, 'PREFLIGHT: existen claves de anulacion duplicadas en Conciliacion.', 1;
END;
GO

IF EXISTS (
    SELECT 1 FROM dbo.ExtractoImportacion
    WHERE ClaveAnulacion IS NOT NULL
    GROUP BY ClaveAnulacion
    HAVING COUNT(*) > 1
)
BEGIN
    THROW 54261, 'PREFLIGHT: existen claves de anulacion duplicadas en ExtractoImportacion.', 1;
END;
GO

IF EXISTS (
    SELECT 1
    FROM dbo.Conciliacion c
    INNER JOIN dbo.ExtractoImportacion i ON i.ClaveAnulacion = c.ClaveAnulacion
    WHERE c.ClaveAnulacion IS NOT NULL
)
BEGIN
    THROW 54262, 'PREFLIGHT: una clave de anulacion esta compartida entre conciliacion e importacion.', 1;
END;
GO

/* ----------------------------------------------------------------------------
   1. INDICES UNICOS FILTRADOS DE CLAVE DE ANULACION
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.Conciliacion')
      AND name = N'UX_Conciliacion_ClaveAnulacion'
)
BEGIN
    CREATE UNIQUE INDEX UX_Conciliacion_ClaveAnulacion
        ON dbo.Conciliacion (ClaveAnulacion)
        WHERE ClaveAnulacion IS NOT NULL;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ExtractoImportacion')
      AND name = N'UX_ExtractoImportacion_ClaveAnulacion'
)
BEGIN
    CREATE UNIQUE INDEX UX_ExtractoImportacion_ClaveAnulacion
        ON dbo.ExtractoImportacion (ClaveAnulacion)
        WHERE ClaveAnulacion IS NOT NULL;
END;
GO

/* ----------------------------------------------------------------------------
   2. CONCILIACION: CREAR (replay validado + saldos en BORRADOR)
   ---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Crear
    @IdCuentaFinanciera INT,
    @FechaDesde DATE,
    @FechaHasta DATE,
    @SaldoInicialInformado DECIMAL(14,2),
    @SaldoFinalInformado DECIMAL(14,2),
    @Observaciones VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdConciliacion INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Existente INT,
            @CantExt INT = 0, @CantInt INT = 0, @Rc INT, @FechaBaja DATETIME2(0),
            @MotivoFusion VARCHAR(500), @Esperado DECIMAL(14,2), @Dif DECIMAL(14,2),
            @ExistCuenta INT, @ExistDesde DATE, @ExistHasta DATE,
            @ExistSaldoIni DECIMAL(14,2), @ExistSaldoFin DECIMAL(14,2), @ExistObs VARCHAR(500);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54001, 'La clave de idempotencia no puede superar 100 caracteres.', 1;
        IF @FechaDesde IS NULL OR @FechaHasta IS NULL
            THROW 54002, 'El periodo de conciliacion es obligatorio.', 1;
        IF @FechaDesde > @FechaHasta
            THROW 54003, 'La fecha desde no puede ser posterior a la fecha hasta.', 1;
        IF @SaldoInicialInformado IS NULL OR @SaldoFinalInformado IS NULL
            THROW 54004, 'Los saldos informados son obligatorios.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Existente = IdConciliacion, @ExistCuenta = IdCuentaFinanciera,
               @ExistDesde = FechaDesde, @ExistHasta = FechaHasta,
               @ExistSaldoIni = SaldoInicialInformado, @ExistSaldoFin = SaldoFinalInformado,
               @ExistObs = Observaciones
        FROM dbo.Conciliacion
        WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            /* El replay solo es valido si repite exactamente el mismo payload. */
            IF @ExistCuenta <> @IdCuentaFinanciera
               OR @ExistDesde <> @FechaDesde
               OR @ExistHasta <> @FechaHasta
               OR @ExistSaldoIni <> @SaldoInicialInformado
               OR @ExistSaldoFin <> @SaldoFinalInformado
               OR ISNULL(@ExistObs, '') <> ISNULL(@Observaciones, '')
                THROW 54116, 'La clave de idempotencia ya fue usada con otro contenido de conciliacion.', 1;
            SET @IdConciliacion = @Existente;
            COMMIT TRANSACTION;
            RETURN;
        END;

        /* La misma clave no puede reutilizarse como clave de anulacion. */
        IF EXISTS (SELECT 1 FROM dbo.Conciliacion WHERE ClaveAnulacion = @ClaveIdempotencia)
           OR EXISTS (SELECT 1 FROM dbo.ExtractoImportacion WHERE ClaveAnulacion = @ClaveIdempotencia)
            THROW 54117, 'La clave de idempotencia ya fue usada como clave de anulacion.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54301, 'Solo un Administrador puede crear conciliaciones.', 1;

        SELECT @EstadoCuenta = Estado
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @EstadoCuenta IS NULL THROW 54200, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54005, 'La cuenta financiera no esta activa.', 1;

        IF EXISTS (
            SELECT 1 FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
            WHERE IdCuentaFinanciera = @IdCuentaFinanciera
              AND Estado IN ('BORRADOR', 'CONFIRMADA')
              AND FechaDesde <= @FechaHasta
              AND FechaHasta >= @FechaDesde
        )
            THROW 54110, 'Ya existe una conciliacion vigente que se superpone con el periodo indicado.', 1;

        /* Saldo esperado del periodo segun movimientos internos confirmados. */
        SELECT @Esperado = @SaldoInicialInformado + ISNULL(SUM(Signo * Importe), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO'
          AND FechaMovimiento >= CAST(@FechaDesde AS DATETIME2)
          AND FechaMovimiento < DATEADD(day, 1, CAST(@FechaHasta AS DATETIME2));
        SET @Dif = CAST(@SaldoFinalInformado - @Esperado AS DECIMAL(14,2));

        INSERT INTO dbo.Conciliacion
            (IdCuentaFinanciera, FechaDesde, FechaHasta, SaldoInicialInformado, SaldoFinalInformado,
             SaldoEsperado, Diferencia, Estado, Observaciones, IdUsuario, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @FechaDesde, @FechaHasta, @SaldoInicialInformado, @SaldoFinalInformado,
             @Esperado, @Dif, 'BORRADOR', @Observaciones, @IdUsuario, @ClaveIdempotencia);

        SET @IdConciliacion = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado, Vigente, IdUsuario, FechaActualizacion)
        SELECT @IdConciliacion, m.IdMovimientoFinanciero, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME()
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdCuentaFinanciera = @IdCuentaFinanciera
          AND m.Estado = 'CONFIRMADO'
          AND m.FechaMovimiento >= CAST(@FechaDesde AS DATETIME2)
          AND m.FechaMovimiento < DATEADD(day, 1, CAST(@FechaHasta AS DATETIME2))
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ConciliacionItem ci
              WHERE ci.IdMovimientoFinanciero = m.IdMovimientoFinanciero AND ci.Vigente = 1
          );
        SET @CantInt = @@ROWCOUNT;

        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdExtractoMovimiento, Estado, Vigente, IdUsuario, FechaActualizacion)
        SELECT @IdConciliacion, e.IdExtractoMovimiento, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME()
        FROM dbo.ExtractoMovimiento e
        INNER JOIN dbo.ExtractoImportacion imp ON imp.IdImportacion = e.IdImportacion
        WHERE e.IdCuentaFinanciera = @IdCuentaFinanciera
          AND e.Fecha BETWEEN @FechaDesde AND @FechaHasta
          AND e.Estado = 'PENDIENTE'
          AND imp.Estado = 'IMPORTADO'
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ConciliacionItem ci
              WHERE ci.IdExtractoMovimiento = e.IdExtractoMovimiento AND ci.Vigente = 1
          );
        SET @CantExt = @@ROWCOUNT;

        /* Coincidencia automatica solo cuando es inequivoca en ambos sentidos. */
        CREATE TABLE #cand
        (
            IdItemExterno BIGINT NOT NULL,
            IdItemInterno BIGINT NOT NULL,
            IdMovimientoFinanciero BIGINT NOT NULL,
            Dif DECIMAL(14,2) NOT NULL
        );

        INSERT INTO #cand (IdItemExterno, IdItemInterno, IdMovimientoFinanciero, Dif)
        SELECT ext.IdConciliacionItem, inte.IdConciliacionItem, im.IdMovimientoFinanciero,
               CAST(ex.Signo * ex.Importe - im.Signo * im.Importe AS DECIMAL(14,2))
        FROM dbo.ConciliacionItem ext
        INNER JOIN dbo.ExtractoMovimiento ex ON ex.IdExtractoMovimiento = ext.IdExtractoMovimiento
        INNER JOIN dbo.ConciliacionItem inte ON inte.IdConciliacion = @IdConciliacion
             AND inte.IdMovimientoFinanciero IS NOT NULL AND inte.Estado = 'PENDIENTE' AND inte.Vigente = 1
        INNER JOIN dbo.MovimientoFinanciero im ON im.IdMovimientoFinanciero = inte.IdMovimientoFinanciero
        WHERE ext.IdConciliacion = @IdConciliacion
          AND ext.IdMovimientoFinanciero IS NULL
          AND ext.IdExtractoMovimiento IS NOT NULL AND ext.Estado = 'PENDIENTE' AND ext.Vigente = 1
          AND ex.Signo = im.Signo
          AND ABS(ex.Signo * ex.Importe - im.Signo * im.Importe) <= 0.01
          AND ABS(DATEDIFF(day, ex.Fecha, CAST(im.FechaMovimiento AS DATE))) <= 3;

        SELECT IdItemExterno, IdItemInterno, IdMovimientoFinanciero, Dif
        INTO #match
        FROM #cand c
        WHERE (SELECT COUNT(*) FROM #cand c2 WHERE c2.IdItemExterno = c.IdItemExterno) = 1
          AND (SELECT COUNT(*) FROM #cand c3 WHERE c3.IdItemInterno = c.IdItemInterno) = 1;

        UPDATE ci
        SET ci.IdMovimientoFinanciero = m.IdMovimientoFinanciero,
            ci.Estado = 'CONCILIADO',
            ci.Diferencia = m.Dif,
            ci.IdUsuario = @IdUsuario,
            ci.FechaActualizacion = SYSDATETIME()
        FROM dbo.ConciliacionItem ci
        INNER JOIN #match m ON m.IdItemExterno = ci.IdConciliacionItem;

        UPDATE ex
        SET ex.Estado = 'CONCILIADO'
        FROM dbo.ExtractoMovimiento ex
        INNER JOIN dbo.ConciliacionItem ci ON ci.IdExtractoMovimiento = ex.IdExtractoMovimiento
        INNER JOIN #match m ON m.IdItemExterno = ci.IdConciliacionItem;

        SET @FechaBaja = SYSDATETIME();
        SET @MotivoFusion = 'Fusion automatica: movimiento interno absorbido por item externo.';
        UPDATE ci
        SET ci.Vigente = 0,
            ci.FechaBaja = @FechaBaja,
            ci.IdUsuarioBaja = @IdUsuario,
            ci.MotivoBaja = @MotivoFusion,
            ci.IdUsuario = @IdUsuario,
            ci.FechaActualizacion = @FechaBaja
        FROM dbo.ConciliacionItem ci
        INNER JOIN #match m ON m.IdItemInterno = ci.IdConciliacionItem
        WHERE ci.Vigente = 1;

        DROP TABLE #match;
        DROP TABLE #cand;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CREAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Cuenta=', @IdCuentaFinanciera, ';Desde=', CONVERT(VARCHAR(10), @FechaDesde, 23),
                     ';Hasta=', CONVERT(VARCHAR(10), @FechaHasta, 23),
                     ';Internos=', @CantInt, ';Externos=', @CantExt,
                     ';Esperado=', @Esperado, ';Diferencia=', @Dif), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF OBJECT_ID(N'tempdb..#match') IS NOT NULL DROP TABLE #match;
        IF OBJECT_ID(N'tempdb..#cand') IS NOT NULL DROP TABLE #cand;
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ----------------------------------------------------------------------------
   3. CONCILIACION: ASOCIAR (validacion de periodo)
   ---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Asociar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @IdMovimientoFinanciero BIGINT = NULL,
    @IdExtractoMovimiento BIGINT = NULL,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @IdCuenta INT, @EstadoConc VARCHAR(20), @Desde DATE, @Hasta DATE,
            @MovActual BIGINT, @ExtActual BIGINT, @EstadoItem VARCHAR(20), @VigenteItem BIT,
            @SignoInt SMALLINT, @ImporteInt DECIMAL(14,2),
            @SignoExt SMALLINT, @ImporteExt DECIMAL(14,2),
            @Dif DECIMAL(14,2), @Usado INT, @OtroItem BIGINT, @Rc INT,
            @EstadoImport VARCHAR(20);

    BEGIN TRY
        IF @IdMovimientoFinanciero IS NULL AND @IdExtractoMovimiento IS NULL
            THROW 54030, 'Debe indicar el movimiento interno o el externo a asociar.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede asociar movimientos.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera, @EstadoConc = Estado, @Desde = FechaDesde, @Hasta = FechaHasta
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK) WHERE IdConciliacion = @IdConciliacion;
        IF @IdCuenta IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @EstadoConc = 'ANULADA' THROW 54120, 'No se puede operar sobre una conciliacion ANULADA.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54121, 'Solo se pueden asociar movimientos en conciliaciones BORRADOR.', 1;

        SELECT @MovActual = IdMovimientoFinanciero, @ExtActual = IdExtractoMovimiento,
               @EstadoItem = Estado, @VigenteItem = Vigente
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @EstadoItem IS NULL THROW 54202, 'El item de conciliacion no existe.', 1;
        IF @VigenteItem = 0 THROW 54122, 'El item de conciliacion fue dado de baja.', 1;

        IF @IdMovimientoFinanciero IS NOT NULL AND @MovActual IS NULL
        BEGIN
            IF @ExtActual IS NULL THROW 54031, 'El item no tiene movimiento externo para asociar.', 1;
            IF NOT EXISTS (
                SELECT 1 FROM dbo.MovimientoFinanciero
                WHERE IdMovimientoFinanciero = @IdMovimientoFinanciero
                  AND IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO'
            )
                THROW 54032, 'El movimiento interno no existe, no esta confirmado o no pertenece a la cuenta.', 1;
            IF NOT EXISTS (
                SELECT 1 FROM dbo.MovimientoFinanciero
                WHERE IdMovimientoFinanciero = @IdMovimientoFinanciero
                  AND CAST(FechaMovimiento AS DATE) BETWEEN @Desde AND @Hasta
            )
                THROW 54036, 'El movimiento interno esta fuera del periodo de la conciliacion.', 1;

            SELECT @OtroItem = MIN(ci.IdConciliacionItem), @Usado = COUNT(*)
            FROM dbo.ConciliacionItem ci
            WHERE ci.Vigente = 1
              AND ci.IdMovimientoFinanciero = @IdMovimientoFinanciero
              AND ci.IdConciliacionItem <> @IdItem;

            IF @Usado > 0
            BEGIN
                IF EXISTS (
                    SELECT 1 FROM dbo.ConciliacionItem
                    WHERE IdConciliacionItem = @OtroItem
                      AND IdConciliacion = @IdConciliacion
                      AND IdExtractoMovimiento IS NULL
                      AND Estado = 'PENDIENTE'
                      AND Vigente = 1
                      AND @Usado = 1
                )
                BEGIN
                    UPDATE dbo.ConciliacionItem
                    SET Vigente = 0, FechaBaja = SYSDATETIME(), IdUsuarioBaja = @IdUsuario,
                        MotivoBaja = 'Fusion manual: item interno absorbido por otro item.',
                        IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
                    WHERE IdConciliacionItem = @OtroItem;
                END
                ELSE
                    THROW 54123, 'El movimiento interno ya esta asociado a otra conciliacion o item vigente.', 1;
            END;

            UPDATE dbo.ConciliacionItem SET IdMovimientoFinanciero = @IdMovimientoFinanciero,
                   IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
            WHERE IdConciliacionItem = @IdItem;
            SET @MovActual = @IdMovimientoFinanciero;
        END
        ELSE IF @IdExtractoMovimiento IS NOT NULL AND @ExtActual IS NULL
        BEGIN
            IF @MovActual IS NULL THROW 54033, 'El item no tiene movimiento interno para asociar.', 1;
            IF NOT EXISTS (
                SELECT 1 FROM dbo.ExtractoMovimiento e
                INNER JOIN dbo.ExtractoImportacion imp ON imp.IdImportacion = e.IdImportacion
                WHERE e.IdExtractoMovimiento = @IdExtractoMovimiento
                  AND e.IdCuentaFinanciera = @IdCuenta
                  AND e.Estado IN ('PENDIENTE', 'REVISADO')
                  AND imp.Estado = 'IMPORTADO'
            )
                THROW 54034, 'El movimiento externo no existe, esta anulado o no pertenece a la cuenta.', 1;
            IF NOT EXISTS (
                SELECT 1 FROM dbo.ExtractoMovimiento
                WHERE IdExtractoMovimiento = @IdExtractoMovimiento
                  AND Fecha BETWEEN @Desde AND @Hasta
            )
                THROW 54037, 'El movimiento externo esta fuera del periodo de la conciliacion.', 1;

            SELECT @OtroItem = MIN(ci.IdConciliacionItem), @Usado = COUNT(*)
            FROM dbo.ConciliacionItem ci
            WHERE ci.Vigente = 1
              AND ci.IdExtractoMovimiento = @IdExtractoMovimiento
              AND ci.IdConciliacionItem <> @IdItem;

            IF @Usado > 0
            BEGIN
                IF EXISTS (
                    SELECT 1 FROM dbo.ConciliacionItem
                    WHERE IdConciliacionItem = @OtroItem
                      AND IdConciliacion = @IdConciliacion
                      AND IdMovimientoFinanciero IS NULL
                      AND Estado = 'PENDIENTE'
                      AND Vigente = 1
                      AND @Usado = 1
                )
                BEGIN
                    UPDATE dbo.ConciliacionItem
                    SET Vigente = 0, FechaBaja = SYSDATETIME(), IdUsuarioBaja = @IdUsuario,
                        MotivoBaja = 'Fusion manual: item externo absorbido por otro item.',
                        IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
                    WHERE IdConciliacionItem = @OtroItem;
                END
                ELSE
                    THROW 54124, 'El movimiento externo ya esta asociado a otra conciliacion o item vigente.', 1;
            END;

            UPDATE dbo.ConciliacionItem SET IdExtractoMovimiento = @IdExtractoMovimiento,
                   IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
            WHERE IdConciliacionItem = @IdItem;
            SET @ExtActual = @IdExtractoMovimiento;
        END
        ELSE IF @MovActual IS NOT NULL AND @ExtActual IS NOT NULL
            THROW 54125, 'El item ya tiene ambos movimientos asociados.', 1;
        ELSE
            THROW 54126, 'El item ya tiene el movimiento indicado.', 1;

        IF @MovActual IS NULL OR @ExtActual IS NULL
        BEGIN
            COMMIT TRANSACTION;
            RETURN;
        END;

        SELECT @SignoInt = Signo, @ImporteInt = Importe
        FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero = @MovActual;
        SELECT @SignoExt = Signo, @ImporteExt = Importe, @EstadoImport = imp.Estado
        FROM dbo.ExtractoMovimiento e
        INNER JOIN dbo.ExtractoImportacion imp ON imp.IdImportacion = e.IdImportacion
        WHERE e.IdExtractoMovimiento = @ExtActual;

        SET @Dif = CAST(@SignoExt * @ImporteExt - @SignoInt * @ImporteInt AS DECIMAL(14,2));

        UPDATE dbo.ConciliacionItem
        SET Estado = 'CONCILIADO', Diferencia = @Dif, Motivo = @Motivo,
            IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        IF @EstadoImport = 'IMPORTADO'
            UPDATE dbo.ExtractoMovimiento SET Estado = 'CONCILIADO'
            WHERE IdExtractoMovimiento = @ExtActual;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'ASOCIAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'ASOCIAR', 'OK', @Motivo,
             CONCAT('Conciliacion=', @IdConciliacion, ';Interno=', @MovActual, ';Externo=', @ExtActual, ';Dif=', @Dif));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ----------------------------------------------------------------------------
   4. CONCILIACION: DESASOCIAR (motivo obligatorio)
   ---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Desasociar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @Mov BIGINT, @Ext BIGINT,
            @Vigente BIT, @EstadoItem VARCHAR(20), @Rc INT;

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54035, 'El motivo de la desasociacion es obligatorio.', 1;
        SET @Motivo = LTRIM(RTRIM(@Motivo));

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede desasociar movimientos.', 1;

        SELECT @EstadoConc = Estado FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @EstadoConc IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @EstadoConc = 'ANULADA' THROW 54130, 'No se puede operar sobre una conciliacion ANULADA.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54131, 'Solo se puede desasociar en conciliaciones BORRADOR.', 1;

        SELECT @Mov = IdMovimientoFinanciero, @Ext = IdExtractoMovimiento,
               @Vigente = Vigente, @EstadoItem = Estado
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @Mov IS NULL AND @Ext IS NULL THROW 54202, 'El item no existe.', 1;
        IF @Vigente = 0 THROW 54132, 'El item fue dado de baja.', 1;
        IF @Mov IS NULL OR @Ext IS NULL OR @EstadoItem <> 'CONCILIADO'
            THROW 54133, 'El item no esta conciliado.', 1;

        UPDATE dbo.ConciliacionItem
        SET IdMovimientoFinanciero = NULL, Estado = 'PENDIENTE', Diferencia = NULL,
            Motivo = @Motivo, IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado, Vigente, IdUsuario, FechaActualizacion)
        VALUES (@IdConciliacion, @Mov, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME());

        IF NOT EXISTS (
            SELECT 1 FROM dbo.ConciliacionItem ci
            WHERE ci.IdExtractoMovimiento = @Ext AND ci.Vigente = 1
        )
            UPDATE dbo.ExtractoMovimiento SET Estado = 'PENDIENTE'
            WHERE IdExtractoMovimiento = @Ext AND Estado <> 'ANULADO';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'DESASOCIAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'DESASOCIAR', 'OK', @Motivo,
             CONCAT('Conciliacion=', @IdConciliacion, ';Interno=', @Mov, ';Externo=', @Ext));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ----------------------------------------------------------------------------
   5. CONCILIACION: REFRESCAR BORRADOR (idempotente y auditado)
   ---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Refrescar
    @IdConciliacion INT,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @InsertadosInternos INT OUTPUT,
    @InsertadosExternos INT OUTPUT,
    @SaldoEsperado DECIMAL(14,2) OUTPUT,
    @Diferencia DECIMAL(14,2) OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @Rc INT,
            @IdCuenta INT, @Desde DATE, @Hasta DATE,
            @SaldoIni DECIMAL(14,2), @SaldoFin DECIMAL(14,2),
            @IdExistente INT;

    BEGIN TRY
        SET @InsertadosInternos = 0;
        SET @InsertadosExternos = 0;
        SET @SaldoEsperado = NULL;
        SET @Diferencia = NULL;

        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54070, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54071, 'La clave de idempotencia no puede superar 100 caracteres.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede refrescar conciliaciones.', 1;

        SELECT @Estado = Estado, @IdCuenta = IdCuentaFinanciera, @Desde = FechaDesde, @Hasta = FechaHasta,
               @SaldoIni = SaldoInicialInformado, @SaldoFin = SaldoFinalInformado
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @Estado IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @Estado = 'ANULADA' THROW 54120, 'No se puede operar sobre una conciliacion ANULADA.', 1;
        IF @Estado <> 'BORRADOR' THROW 54134, 'Solo se puede refrescar una conciliacion BORRADOR.', 1;

        /* Idempotencia: misma clave + misma conciliacion => mismo resultado sin reescribir. */
        SELECT @IdExistente = TRY_CONVERT(INT, IdEntidad)
        FROM dbo.AuditoriaFinanciera
        WHERE TipoOperacion = 'REFRESCAR_CONCILIACION'
          AND ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF @IdExistente <> @IdConciliacion
                THROW 54154, 'La clave de refresco ya fue usada por otra conciliacion.', 1;
            SELECT @SaldoEsperado = SaldoEsperado, @Diferencia = Diferencia
            FROM dbo.Conciliacion WHERE IdConciliacion = @IdConciliacion;
            COMMIT TRANSACTION;
            RETURN;
        END;

        /* La clave no puede pertenecer a otra operacion ya auditada. */
        IF EXISTS (
            SELECT 1 FROM dbo.AuditoriaFinanciera
            WHERE ClaveIdempotencia = @ClaveIdempotencia
              AND TipoOperacion <> 'REFRESCAR_CONCILIACION'
        )
            THROW 54155, 'La clave de idempotencia ya fue usada en otra operacion.', 1;

        INSERT INTO dbo.ConciliacionItem
            (IdConciliacion, IdMovimientoFinanciero, Estado, Vigente, IdUsuario, FechaActualizacion)
        SELECT @IdConciliacion, m.IdMovimientoFinanciero, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME()
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdCuentaFinanciera = @IdCuenta
          AND m.Estado = 'CONFIRMADO'
          AND m.FechaMovimiento >= CAST(@Desde AS DATETIME2)
          AND m.FechaMovimiento < DATEADD(day, 1, CAST(@Hasta AS DATETIME2))
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ConciliacionItem ci
              WHERE ci.IdMovimientoFinanciero = m.IdMovimientoFinanciero AND ci.Vigente = 1
          );
        SET @InsertadosInternos = @@ROWCOUNT;

        INSERT INTO dbo.ConciliacionItem
            (IdConciliacion, IdExtractoMovimiento, Estado, Vigente, IdUsuario, FechaActualizacion)
        SELECT @IdConciliacion, e.IdExtractoMovimiento, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME()
        FROM dbo.ExtractoMovimiento e
        INNER JOIN dbo.ExtractoImportacion imp ON imp.IdImportacion = e.IdImportacion
        WHERE e.IdCuentaFinanciera = @IdCuenta
          AND e.Fecha BETWEEN @Desde AND @Hasta
          AND e.Estado = 'PENDIENTE'
          AND imp.Estado = 'IMPORTADO'
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ConciliacionItem ci
              WHERE ci.IdExtractoMovimiento = e.IdExtractoMovimiento AND ci.Vigente = 1
          );
        SET @InsertadosExternos = @@ROWCOUNT;

        SELECT @SaldoEsperado = @SaldoIni + ISNULL(SUM(Signo * Importe), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO'
          AND FechaMovimiento >= CAST(@Desde AS DATETIME2)
          AND FechaMovimiento < DATEADD(day, 1, CAST(@Hasta AS DATETIME2));
        SET @Diferencia = CAST(@SaldoFin - @SaldoEsperado AS DECIMAL(14,2));

        UPDATE dbo.Conciliacion
        SET SaldoEsperado = @SaldoEsperado, Diferencia = @Diferencia
        WHERE IdConciliacion = @IdConciliacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REFRESCAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)), 'REFRESCAR', 'OK',
             CONCAT('Internos=', @InsertadosInternos, ';Externos=', @InsertadosExternos,
                     ';Esperado=', @SaldoEsperado, ';Diferencia=', @Diferencia), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ----------------------------------------------------------------------------
   6. ANULACION: rechazo de claves cruzadas entre conciliacion e importacion
   ---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Anular
    @IdConciliacion INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @Rc INT, @FechaAnulacion DATETIME2(0),
            @ClaveExistente VARCHAR(100), @IdExistente INT;

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54060, 'El motivo de anulacion es obligatorio.', 1;
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54061, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54062, 'La clave de idempotencia no puede superar 100 caracteres.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede anular conciliaciones.', 1;

        IF EXISTS (SELECT 1 FROM dbo.ExtractoImportacion WHERE ClaveAnulacion = @ClaveIdempotencia)
            THROW 54153, 'La clave de anulacion ya fue usada por una importacion de extracto.', 1;

        SELECT @IdExistente = IdConciliacion FROM dbo.Conciliacion
        WHERE ClaveAnulacion = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF @IdExistente <> @IdConciliacion
                THROW 54150, 'La clave de anulacion ya fue usada por otra conciliacion.', 1;
            COMMIT TRANSACTION;
            RETURN;
        END;

        SELECT @Estado = Estado, @ClaveExistente = ClaveAnulacion
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @Estado IS NULL THROW 54201, 'La conciliacion no existe.', 1;

        IF @Estado = 'ANULADA'
        BEGIN
            IF @ClaveExistente IS NOT NULL AND @ClaveExistente <> @ClaveIdempotencia
                THROW 54151, 'La conciliacion ya fue anulada con otra clave.', 1;
            COMMIT TRANSACTION;
            RETURN;
        END;
        IF @Estado NOT IN ('BORRADOR', 'CONFIRMADA')
            THROW 54152, 'La conciliacion no puede anularse en su estado actual.', 1;

        SET @FechaAnulacion = SYSDATETIME();

        UPDATE dbo.ConciliacionItem
        SET Vigente = 0,
            FechaBaja = @FechaAnulacion,
            IdUsuarioBaja = @IdUsuario,
            MotivoBaja = @Motivo,
            IdUsuario = @IdUsuario,
            FechaActualizacion = @FechaAnulacion
        WHERE IdConciliacion = @IdConciliacion
          AND Vigente = 1;

        UPDATE e
        SET e.Estado = CASE WHEN imp.Estado = 'ANULADO' THEN 'ANULADO' ELSE 'PENDIENTE' END,
            e.FechaBaja = CASE WHEN imp.Estado = 'ANULADO' THEN @FechaAnulacion ELSE NULL END,
            e.IdUsuarioBaja = CASE WHEN imp.Estado = 'ANULADO' THEN @IdUsuario ELSE NULL END,
            e.MotivoBaja = CASE WHEN imp.Estado = 'ANULADO' THEN @Motivo ELSE NULL END
        FROM dbo.ExtractoMovimiento e
        INNER JOIN dbo.ExtractoImportacion imp ON imp.IdImportacion = e.IdImportacion
        WHERE e.IdExtractoMovimiento IN (
            SELECT ci.IdExtractoMovimiento
            FROM dbo.ConciliacionItem ci
            WHERE ci.IdConciliacion = @IdConciliacion
              AND ci.IdExtractoMovimiento IS NOT NULL
        )
        AND NOT EXISTS (
            SELECT 1 FROM dbo.ConciliacionItem ci2
            WHERE ci2.IdExtractoMovimiento = e.IdExtractoMovimiento
              AND ci2.Vigente = 1
        )
        AND e.Estado <> 'ANULADO';

        UPDATE dbo.Conciliacion
        SET Estado = 'ANULADA',
            FechaAnulacion = @FechaAnulacion,
            IdUsuarioAnulacion = @IdUsuario,
            MotivoAnulacion = @Motivo,
            ClaveAnulacion = @ClaveIdempotencia
        WHERE IdConciliacion = @IdConciliacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ANULAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)),
             'ANULAR', 'OK', @Motivo, CONCAT('EstadoAnterior=', @Estado), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Extracto_Anular
    @IdImportacion INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @Rc INT, @IdExistente INT,
            @ClaveExistente VARCHAR(100), @Fecha DATETIME2(0);

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54090, 'El motivo de anulacion es obligatorio.', 1;
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54091, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54092, 'La clave de idempotencia no puede superar 100 caracteres.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede anular importaciones.', 1;

        IF EXISTS (SELECT 1 FROM dbo.Conciliacion WHERE ClaveAnulacion = @ClaveIdempotencia)
            THROW 54173, 'La clave de anulacion ya fue usada por una conciliacion.', 1;

        SELECT @IdExistente = IdImportacion FROM dbo.ExtractoImportacion
        WHERE ClaveAnulacion = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF @IdExistente <> @IdImportacion
                THROW 54170, 'La clave de anulacion ya fue usada por otra importacion.', 1;
            COMMIT TRANSACTION;
            RETURN;
        END;

        SELECT @Estado = Estado, @ClaveExistente = ClaveAnulacion
        FROM dbo.ExtractoImportacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdImportacion = @IdImportacion;
        IF @Estado IS NULL THROW 54205, 'La importacion no existe.', 1;
        IF @Estado = 'ANULADO'
        BEGIN
            IF @ClaveExistente IS NOT NULL AND @ClaveExistente <> @ClaveIdempotencia
                THROW 54171, 'La importacion ya fue anulada con otra clave.', 1;
            COMMIT TRANSACTION;
            RETURN;
        END;

        IF EXISTS (
            SELECT 1
            FROM dbo.ExtractoMovimiento e
            INNER JOIN dbo.ConciliacionItem ci ON ci.IdExtractoMovimiento = e.IdExtractoMovimiento AND ci.Vigente = 1
            WHERE e.IdImportacion = @IdImportacion
        )
            THROW 54172, 'No se puede anular la importacion: sus movimientos estan en conciliaciones vigentes.', 1;

        SET @Fecha = SYSDATETIME();

        UPDATE dbo.ExtractoMovimiento
        SET Estado = 'ANULADO', FechaBaja = @Fecha, IdUsuarioBaja = @IdUsuario, MotivoBaja = @Motivo
        WHERE IdImportacion = @IdImportacion AND Estado <> 'ANULADO';

        UPDATE dbo.ExtractoImportacion
        SET Estado = 'ANULADO', FechaAnulacion = @Fecha, IdUsuarioAnulacion = @IdUsuario,
            MotivoAnulacion = @Motivo, ClaveAnulacion = @ClaveIdempotencia
        WHERE IdImportacion = @IdImportacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ANULAR_EXTRACTO', 'ExtractoImportacion', CAST(@IdImportacion AS VARCHAR(100)),
             'ANULAR', 'OK', @Motivo, 'Importacion anulada y movimientos liberados.', @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ----------------------------------------------------------------------------
   7. PERMISOS MINIMOS
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (
    SELECT 1 FROM sys.database_permissions dp
    JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
    WHERE p.name = N'firme38_app' AND dp.class = 1
      AND dp.major_id = OBJECT_ID(N'dbo.SP_Fin_Conciliacion_Refrescar')
      AND dp.permission_name = N'EXECUTE' AND dp.state = N'G'
)
    GRANT EXECUTE ON dbo.SP_Fin_Conciliacion_Refrescar TO firme38_app;

PRINT 'V10_4_9: cierre de integridad y refresco de borradores aplicado en SIAM_TEST.';
GO
