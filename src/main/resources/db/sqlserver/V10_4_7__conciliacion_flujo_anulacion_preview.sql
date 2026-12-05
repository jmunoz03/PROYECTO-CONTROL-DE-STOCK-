/* ============================================================================
   FIRME38 - ETAPA 10.4.7
   Flujo seguro, anulacion y previsualizacion de extractos - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Implementa:
   - Protocolo de concurrencia con sp_getapplock:
       FIN_CONC:GLOBAL  -> crear, confirmar, asociar, desasociar, revisar,
                           anular, importar y anular extractos.
       FIN_PREVIEW:<usuario>:<cuenta> -> registrar previsualizacion.
   - SP_Fin_Conciliacion_Anular transaccional y auditado.
   - Previsualizacion server-side con token aleatorio (solo se persiste hash),
     vencimiento, propietario, una PENDIENTE por usuario/cuenta y consumo atomico.
   - Importacion basada exclusivamente en las filas canonicalizadas del servidor.
   - Idempotencia global y respuestas de conflicto diferenciadas.
   ----------------------------------------------------------------------------
   Codigos de error de negocio:
     54000-54099 validacion (HTTP 400)
     54100-54199 conflicto/idempotencia/concurrencia (HTTP 409)
     54200-54299 recurso inexistente o protegido (HTTP 404/409)
     54300-54399 autorizacion (HTTP 403)
   No modifica MovimientoFinanciero, saldos ni StockActual.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'Operacion permitida solo en SIAM_TEST', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

/* ----------------------------------------------------------------------------
   1. TABLA DE PREVISUALIZACION + COLUMNAS DE IMPORTACION
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ExtractoPrevisualizacion', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ExtractoPrevisualizacion
    (
        IdPreview            BIGINT IDENTITY(1,1) NOT NULL,
        TokenHash            CHAR(64) NOT NULL,
        IdUsuario            INT NOT NULL,
        IdCuentaFinanciera   INT NOT NULL,
        NombreArchivo        VARCHAR(200) NOT NULL,
        HashArchivo          CHAR(64) NOT NULL,
        HashFilas            CHAR(64) NOT NULL,
        FilasJson            NVARCHAR(MAX) NOT NULL,
        FilasTotal           INT NOT NULL CONSTRAINT DF_ExtractoPreview_Total DEFAULT (0),
        FilasValidas         INT NOT NULL CONSTRAINT DF_ExtractoPreview_Validas DEFAULT (0),
        FilasError           INT NOT NULL CONSTRAINT DF_ExtractoPreview_Error DEFAULT (0),
        Duplicadas           INT NOT NULL CONSTRAINT DF_ExtractoPreview_Duplicadas DEFAULT (0),
        Estado               VARCHAR(20) NOT NULL
            CONSTRAINT DF_ExtractoPreview_Estado DEFAULT ('PENDIENTE'),
        IdImportacion        INT NULL,
        FechaCreacion        DATETIME2(0) NOT NULL
            CONSTRAINT DF_ExtractoPreview_Fecha DEFAULT (SYSDATETIME()),
        FechaVencimiento     DATETIME2(0) NOT NULL,
        FechaConsumo         DATETIME2(0) NULL,
        FechaAnulacion       DATETIME2(0) NULL,
        MotivoAnulacion      VARCHAR(500) NULL,
        CONSTRAINT PK_ExtractoPrevisualizacion PRIMARY KEY (IdPreview),
        CONSTRAINT UQ_ExtractoPrevisualizacion_Token UNIQUE (TokenHash),
        CONSTRAINT CK_ExtractoPrevisualizacion_Estado
            CHECK (Estado IN ('PENDIENTE','CONSUMIDA','ANULADA')),
        CONSTRAINT CK_ExtractoPrevisualizacion_Filas CHECK (FilasValidas >= 0),
        CONSTRAINT FK_ExtractoPrevisualizacion_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario),
        CONSTRAINT FK_ExtractoPrevisualizacion_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_ExtractoPrevisualizacion_Importacion FOREIGN KEY (IdImportacion)
            REFERENCES dbo.ExtractoImportacion (IdImportacion)
    );

    CREATE INDEX IX_ExtractoPrevisualizacion_Usuario_Cuenta
        ON dbo.ExtractoPrevisualizacion (IdUsuario, IdCuentaFinanciera, Estado);
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ExtractoPrevisualizacion')
      AND name = N'UX_ExtractoPrevisualizacion_Pendiente'
)
BEGIN
    CREATE UNIQUE INDEX UX_ExtractoPrevisualizacion_Pendiente
        ON dbo.ExtractoPrevisualizacion (IdUsuario, IdCuentaFinanciera)
        WHERE Estado = 'PENDIENTE';
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'TokenHash') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD TokenHash CHAR(64) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'HashFilas') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD HashFilas CHAR(64) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'IdPreview') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD IdPreview BIGINT NULL;
END;
GO

IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_ExtractoImportacion_Preview')
BEGIN
    ALTER TABLE dbo.ExtractoImportacion
        ADD CONSTRAINT FK_ExtractoImportacion_Preview
            FOREIGN KEY (IdPreview) REFERENCES dbo.ExtractoPrevisualizacion (IdPreview);
END;
GO

/* ============================================================================
   2. CONCILIACION: CREAR
   ============================================================================ */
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
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Existente INT,
            @CantExt INT = 0, @CantInt INT = 0, @Rc INT, @FechaBaja DATETIME2(0),
            @MotivoFusion VARCHAR(500);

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

        SELECT @Existente = IdConciliacion
        FROM dbo.Conciliacion
        WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdConciliacion = @Existente;
            COMMIT TRANSACTION;
            RETURN;
        END;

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

        INSERT INTO dbo.Conciliacion
            (IdCuentaFinanciera, FechaDesde, FechaHasta, SaldoInicialInformado, SaldoFinalInformado,
             Estado, Observaciones, IdUsuario, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @FechaDesde, @FechaHasta, @SaldoInicialInformado, @SaldoFinalInformado,
             'BORRADOR', @Observaciones, @IdUsuario, @ClaveIdempotencia);

        SET @IdConciliacion = CAST(SCOPE_IDENTITY() AS INT);

        /* Movimientos internos confirmados del periodo. */
        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado, Vigente)
        SELECT @IdConciliacion, m.IdMovimientoFinanciero, 'PENDIENTE', 1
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

        /* Movimientos externos importados del periodo aun no vinculados. */
        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdExtractoMovimiento, Estado, Vigente)
        SELECT @IdConciliacion, e.IdExtractoMovimiento, 'PENDIENTE', 1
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

        /* La fusion ya no elimina: da de baja logica el item interno absorbido. */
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
                     ';Internos=', @CantInt, ';Externos=', @CantExt), @ClaveIdempotencia);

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

/* ============================================================================
   3. CONCILIACION: CONFIRMAR
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Confirmar
    @IdConciliacion INT,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCuenta INT,
            @Desde DATE, @Hasta DATE, @SaldoIni DECIMAL(14,2), @SaldoFin DECIMAL(14,2),
            @Esperado DECIMAL(14,2), @Dif DECIMAL(14,2), @Existente INT,
            @OtraClave VARCHAR(100), @Rc INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54010, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54011, 'La clave de idempotencia no puede superar 100 caracteres.', 1;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Existente = IdConciliacion, @OtraClave = ClaveConfirmacion
        FROM dbo.Conciliacion
        WHERE IdConciliacion = @IdConciliacion;

        IF EXISTS (
            SELECT 1 FROM dbo.Conciliacion
            WHERE ClaveConfirmacion = @ClaveIdempotencia
              AND IdConciliacion <> @IdConciliacion
        )
            THROW 54111, 'La clave de confirmacion ya fue usada por otra conciliacion.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede confirmar conciliaciones.', 1;

        SELECT @Estado = Estado, @IdCuenta = IdCuentaFinanciera, @Desde = FechaDesde, @Hasta = FechaHasta,
               @SaldoIni = SaldoInicialInformado, @SaldoFin = SaldoFinalInformado
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @Estado IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @Estado = 'ANULADA' THROW 54112, 'No se puede confirmar una conciliacion ANULADA.', 1;
        IF @Estado = 'CONFIRMADA'
        BEGIN
            IF @OtraClave IS NOT NULL AND @OtraClave <> @ClaveIdempotencia
                THROW 54113, 'La conciliacion ya fue confirmada con otra clave.', 1;
            COMMIT TRANSACTION;
            RETURN;
        END;
        IF @Estado <> 'BORRADOR' THROW 54114, 'La conciliacion no esta en estado BORRADOR.', 1;

        IF EXISTS (
            SELECT 1 FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
            WHERE IdConciliacion <> @IdConciliacion
              AND IdCuentaFinanciera = @IdCuenta
              AND Estado IN ('BORRADOR', 'CONFIRMADA')
              AND FechaDesde <= @Hasta
              AND FechaHasta >= @Desde
        )
            THROW 54115, 'Existe otra conciliacion vigente que se superpone con este periodo.', 1;

        SELECT @Esperado = @SaldoIni + ISNULL(SUM(Signo * Importe), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO'
          AND FechaMovimiento >= CAST(@Desde AS DATETIME2)
          AND FechaMovimiento < DATEADD(day, 1, CAST(@Hasta AS DATETIME2));

        SET @Dif = CAST(@SaldoFin - @Esperado AS DECIMAL(14,2));

        UPDATE dbo.Conciliacion
        SET Estado = 'CONFIRMADA', SaldoEsperado = @Esperado, Diferencia = @Dif,
            FechaConfirmacion = SYSDATETIME(), ClaveConfirmacion = @ClaveIdempotencia
        WHERE IdConciliacion = @IdConciliacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CONFIRMAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)),
             'CONFIRMAR', 'OK', CONCAT('Esperado=', @Esperado, ';Informado=', @SaldoFin, ';Diferencia=', @Dif),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   4. CONCILIACION: ASOCIAR
   ============================================================================ */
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
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @IdCuenta INT, @EstadoConc VARCHAR(20),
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

        SELECT @IdCuenta = IdCuentaFinanciera, @EstadoConc = Estado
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

/* ============================================================================
   5. CONCILIACION: DESASOCIAR
   ============================================================================ */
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
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @Mov BIGINT, @Ext BIGINT,
            @Vigente BIT, @EstadoItem VARCHAR(20), @Rc INT;

    BEGIN TRY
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

/* ============================================================================
   6. CONCILIACION: REVISAR
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Revisar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @Motivo VARCHAR(500),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @EstadoItem VARCHAR(20),
            @Vigente BIT, @IdExtracto BIGINT, @Rc INT;

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54050, 'El motivo de revision es obligatorio.', 1;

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
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede revisar diferencias.', 1;

        SELECT @EstadoConc = Estado FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @EstadoConc IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @EstadoConc = 'ANULADA' THROW 54140, 'No se puede revisar una conciliacion ANULADA.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54141, 'Solo se puede revisar en conciliaciones BORRADOR.', 1;

        SELECT @EstadoItem = Estado, @Vigente = Vigente, @IdExtracto = IdExtractoMovimiento
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @EstadoItem IS NULL THROW 54202, 'El item de conciliacion no existe.', 1;
        IF @Vigente = 0 THROW 54142, 'El item fue dado de baja.', 1;

        UPDATE dbo.ConciliacionItem
        SET Estado = 'REVISADO', Motivo = @Motivo, IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        IF @IdExtracto IS NOT NULL
            UPDATE dbo.ExtractoMovimiento SET Estado = 'REVISADO'
            WHERE IdExtractoMovimiento = @IdExtracto AND Estado <> 'ANULADO';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'REVISAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'REVISAR', 'OK',
             @Motivo, CONCAT('Conciliacion=', @IdConciliacion, ';EstadoAnterior=', @EstadoItem));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   7. CONCILIACION: ANULAR
   ============================================================================ */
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
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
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

        /* Baja logica de todos los items vigentes. El trigger registra el evento BAJA. */
        UPDATE dbo.ConciliacionItem
        SET Vigente = 0,
            FechaBaja = @FechaAnulacion,
            IdUsuarioBaja = @IdUsuario,
            MotivoBaja = @Motivo,
            IdUsuario = @IdUsuario,
            FechaActualizacion = @FechaAnulacion
        WHERE IdConciliacion = @IdConciliacion
          AND Vigente = 1;

        /* Liberar extractos solo si no existe otra referencia vigente. */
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

        /* Cabecera al final: el trigger valida que no queden items vigentes. */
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

/* ============================================================================
   8. PREVISUALIZACION DE EXTRACTO: REGISTRAR
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Extracto_Preview_Registrar
    @IdUsuario INT,
    @IdCuentaFinanciera INT,
    @NombreArchivo VARCHAR(200),
    @HashArchivo CHAR(64),
    @HashFilas CHAR(64),
    @FilasJson NVARCHAR(MAX),
    @FilasTotal INT,
    @FilasValidas INT,
    @FilasError INT,
    @Duplicadas INT,
    @TokenHash CHAR(64),
    @VigenciaMinutos INT = 30,
    @IdPreview BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Rc INT, @Recurso NVARCHAR(255),
            @Fecha DATETIME2(0);

    BEGIN TRY
        IF @TokenHash IS NULL OR LEN(LTRIM(RTRIM(@TokenHash))) <> 64
            THROW 54070, 'El token de previsualizacion es invalido.', 1;
        IF @HashArchivo IS NULL OR LEN(LTRIM(RTRIM(@HashArchivo))) <> 64
            THROW 54071, 'El hash del archivo es invalido.', 1;
        IF @HashFilas IS NULL OR LEN(LTRIM(RTRIM(@HashFilas))) <> 64
            THROW 54072, 'El hash de filas es invalido.', 1;
        IF @FilasJson IS NULL OR ISJSON(@FilasJson) <> 1
            THROW 54073, 'Las filas canonicalizadas de la previsualizacion son invalidas.', 1;
        IF @VigenciaMinutos IS NULL OR @VigenciaMinutos < 1 OR @VigenciaMinutos > 240
            SET @VigenciaMinutos = 30;

        BEGIN TRANSACTION;

        SET @Recurso = CONCAT(N'FIN_PREVIEW:', @IdUsuario, N':', @IdCuentaFinanciera);
        EXEC @Rc = sys.sp_getapplock
            @Resource = @Recurso,
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54160, 'No se pudo adquirir el bloqueo de previsualizacion. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede previsualizar extractos.', 1;

        SELECT @EstadoCuenta = Estado FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @EstadoCuenta IS NULL THROW 54203, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54074, 'La cuenta financiera no esta activa.', 1;

        SET @Fecha = SYSDATETIME();

        UPDATE dbo.ExtractoPrevisualizacion
        SET Estado = 'ANULADA',
            FechaAnulacion = @Fecha,
            MotivoAnulacion = 'Reemplazada por una nueva previsualizacion.'
        WHERE IdUsuario = @IdUsuario
          AND IdCuentaFinanciera = @IdCuentaFinanciera
          AND Estado = 'PENDIENTE';

        INSERT INTO dbo.ExtractoPrevisualizacion
            (TokenHash, IdUsuario, IdCuentaFinanciera, NombreArchivo, HashArchivo, HashFilas,
             FilasJson, FilasTotal, FilasValidas, FilasError, Duplicadas, Estado, FechaCreacion, FechaVencimiento)
        VALUES
            (@TokenHash, @IdUsuario, @IdCuentaFinanciera, @NombreArchivo, @HashArchivo, @HashFilas,
             @FilasJson, ISNULL(@FilasTotal, 0), ISNULL(@FilasValidas, 0), ISNULL(@FilasError, 0),
             ISNULL(@Duplicadas, 0), 'PENDIENTE', @Fecha, DATEADD(minute, @VigenciaMinutos, @Fecha));

        SET @IdPreview = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'PREVISUALIZAR_EXTRACTO', 'ExtractoPrevisualizacion', CAST(@IdPreview AS VARCHAR(100)),
             'PREVISUALIZAR', 'OK',
             CONCAT('Cuenta=', @IdCuentaFinanciera, ';Archivo=', @NombreArchivo,
                    ';Validas=', @FilasValidas, ';Vence=', CONVERT(VARCHAR(30), DATEADD(minute, @VigenciaMinutos, @Fecha), 126)));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   9. IMPORTACION DE EXTRACTO: CONSUMIR PREVIEW SERVER-SIDE
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Extracto_Importar
    @TokenHash CHAR(64),
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdImportacion INT OUTPUT,
    @Insertadas INT OUTPUT,
    @Omitidas INT OUTPUT,
    @FilasValidas INT OUTPUT,
    @FilasError INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Rc INT, @Existente INT,
            @TokenExistente CHAR(64), @IdPreview BIGINT, @EstadoPreview VARCHAR(20),
            @IdUsuarioPreview INT, @Vence DATETIME2(0), @IdCuentaPreview INT,
            @HashArchivo CHAR(64), @HashFilas CHAR(64), @NombreArchivo VARCHAR(200),
            @FilasJson NVARCHAR(MAX), @FilasErrorPreview INT, @FilasValidasPreview INT,
            @CantJson INT, @Fecha DATETIME2(0);

    BEGIN TRY
        IF @TokenHash IS NULL OR LEN(LTRIM(RTRIM(@TokenHash))) <> 64
            THROW 54080, 'El token de previsualizacion es invalido.', 1;
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54081, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54082, 'La clave de idempotencia no puede superar 100 caracteres.', 1;

        SET @Insertadas = 0;
        SET @Omitidas = 0;
        SET @FilasValidas = 0;
        SET @FilasError = 0;

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Existente = IdImportacion, @TokenExistente = TokenHash
        FROM dbo.ExtractoImportacion
        WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            IF @TokenExistente IS NOT NULL AND @TokenExistente <> @TokenHash
                THROW 54161, 'La clave de idempotencia fue usada con otra previsualizacion.', 1;
            SET @IdImportacion = @Existente;
            SET @FilasValidas = ISNULL((SELECT FilasValidas FROM dbo.ExtractoImportacion WHERE IdImportacion = @Existente), 0);
            SET @FilasError = ISNULL((SELECT FilasError FROM dbo.ExtractoImportacion WHERE IdImportacion = @Existente), 0);
            COMMIT TRANSACTION;
            RETURN;
        END;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede importar extractos.', 1;

        SELECT @IdPreview = IdPreview, @EstadoPreview = Estado, @IdUsuarioPreview = IdUsuario,
               @Vence = FechaVencimiento, @IdCuentaPreview = IdCuentaFinanciera,
               @HashArchivo = HashArchivo, @HashFilas = HashFilas, @NombreArchivo = NombreArchivo,
               @FilasJson = FilasJson, @FilasErrorPreview = FilasError, @FilasValidasPreview = FilasValidas
        FROM dbo.ExtractoPrevisualizacion WITH (UPDLOCK, HOLDLOCK)
        WHERE TokenHash = @TokenHash;
        IF @IdPreview IS NULL THROW 54204, 'La previsualizacion no existe o el token es invalido.', 1;
        IF @IdUsuarioPreview <> @IdUsuario THROW 54302, 'La previsualizacion pertenece a otro usuario.', 1;
        IF @EstadoPreview = 'CONSUMIDA' THROW 54162, 'La previsualizacion ya fue importada.', 1;
        IF @EstadoPreview = 'ANULADA' THROW 54163, 'La previsualizacion fue anulada o reemplazada.', 1;
        IF @EstadoPreview <> 'PENDIENTE' THROW 54164, 'La previsualizacion no esta disponible.', 1;
        IF @Vence <= SYSDATETIME() THROW 54165, 'La previsualizacion vencio. Genere una nueva.', 1;

        SELECT @EstadoCuenta = Estado FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaPreview;
        IF @EstadoCuenta IS NULL THROW 54203, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54083, 'La cuenta financiera no esta activa.', 1;

        IF EXISTS (
            SELECT 1 FROM dbo.ExtractoImportacion
            WHERE IdCuentaFinanciera = @IdCuentaPreview
              AND HashArchivo = @HashArchivo
              AND Estado = 'IMPORTADO'
        )
            THROW 54166, 'El archivo ya fue importado para esta cuenta.', 1;

        IF @FilasJson IS NULL OR ISJSON(@FilasJson) <> 1
            THROW 54084, 'Las filas canonicalizadas de la previsualizacion son invalidas.', 1;
        SELECT @CantJson = COUNT(*) FROM OPENJSON(@FilasJson);

        SET @Fecha = SYSDATETIME();

        INSERT INTO dbo.ExtractoImportacion
            (IdCuentaFinanciera, NombreArchivo, HashArchivo, FilasTotal, FilasValidas, FilasError,
             FilasOmitidas, Estado, IdUsuario, Observacion, ClaveIdempotencia, TokenHash, HashFilas, IdPreview)
        VALUES
            (@IdCuentaPreview, @NombreArchivo, @HashArchivo, @CantJson, 0, @FilasErrorPreview,
             0, 'IMPORTADO', @IdUsuario, @Observacion, @ClaveIdempotencia, @TokenHash, @HashFilas, @IdPreview);

        SET @IdImportacion = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.ExtractoMovimiento
            (IdImportacion, IdCuentaFinanciera, NroFila, Fecha, Importe, Signo, Tipo,
             Descripcion, Referencia, IdExterno, ClaveUnica, Estado)
        SELECT @IdImportacion, @IdCuentaPreview,
               j.NroFila, j.Fecha, j.Importe, j.Signo, j.Tipo,
               j.Descripcion, j.Referencia, j.IdExterno, j.ClaveUnica, 'PENDIENTE'
        FROM OPENJSON(@FilasJson)
        WITH (
            NroFila INT '$.nroFila',
            Fecha DATE '$.fecha',
            Importe DECIMAL(14,2) '$.importe',
            Signo SMALLINT '$.signo',
            Tipo VARCHAR(30) '$.tipo',
            Descripcion VARCHAR(300) '$.descripcion',
            Referencia VARCHAR(100) '$.referencia',
            IdExterno VARCHAR(120) '$.idExterno',
            ClaveUnica VARCHAR(200) '$.claveUnica'
        ) j
        WHERE j.NroFila IS NOT NULL
          AND j.Fecha IS NOT NULL
          AND j.Importe > 0
          AND j.Signo IN (-1, 1)
          AND j.ClaveUnica IS NOT NULL
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ExtractoMovimiento e
              WHERE e.IdCuentaFinanciera = @IdCuentaPreview
                AND e.ClaveUnica = j.ClaveUnica
                AND e.Estado IN ('PENDIENTE','CONCILIADO','REVISADO')
          );

        SET @Insertadas = @@ROWCOUNT;
        SET @Omitidas = @CantJson - @Insertadas;

        UPDATE dbo.ExtractoImportacion
        SET FilasValidas = @Insertadas,
            FilasOmitidas = @Omitidas
        WHERE IdImportacion = @IdImportacion;

        UPDATE dbo.ExtractoPrevisualizacion
        SET Estado = 'CONSUMIDA',
            IdImportacion = @IdImportacion,
            FechaConsumo = @Fecha
        WHERE IdPreview = @IdPreview AND Estado = 'PENDIENTE';

        SET @FilasValidas = @Insertadas;
        SET @FilasError = @FilasErrorPreview;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'IMPORTAR_EXTRACTO', 'ExtractoImportacion', CAST(@IdImportacion AS VARCHAR(100)),
             'IMPORTAR', 'OK',
             CONCAT('Archivo=', @NombreArchivo, ';Cuenta=', @IdCuentaPreview,
                    ';Preview=', @IdPreview, ';Insertadas=', @Insertadas, ';Omitidas=', @Omitidas,
                    ';Errores=', @FilasErrorPreview),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   10. EXTRACTO: ANULAR IMPORTACION
   ============================================================================ */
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
    /* Requerido para DML sobre tablas con indices filtrados (driver JDBC deja ARITHABORT=0). */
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

/* ============================================================================
   11. PERMISOS MINIMOS SOBRE NUEVOS OBJETOS
   ============================================================================ */
IF NOT EXISTS (
    SELECT 1 FROM sys.database_permissions dp
    JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
    WHERE p.name = N'firme38_app' AND dp.class = 1
      AND dp.major_id = OBJECT_ID(N'dbo.ConciliacionItemEvento') AND dp.permission_name = N'SELECT' AND dp.state = N'G'
)
    GRANT SELECT ON dbo.ConciliacionItemEvento TO firme38_app;

IF NOT EXISTS (
    SELECT 1 FROM sys.database_permissions dp
    JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
    WHERE p.name = N'firme38_app' AND dp.class = 1
      AND dp.major_id = OBJECT_ID(N'dbo.ExtractoPrevisualizacion') AND dp.permission_name = N'SELECT' AND dp.state = N'G'
)
    GRANT SELECT ON dbo.ExtractoPrevisualizacion TO firme38_app;

IF NOT EXISTS (
    SELECT 1 FROM sys.database_permissions dp
    JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
    WHERE p.name = N'firme38_app' AND dp.class = 1
      AND dp.major_id = OBJECT_ID(N'dbo.vw_Fin_Conciliacion_Inconsistencias') AND dp.permission_name = N'SELECT' AND dp.state = N'G'
)
    GRANT SELECT ON dbo.vw_Fin_Conciliacion_Inconsistencias TO firme38_app;

DECLARE @Sp SYSNAME, @Sql NVARCHAR(400);
DECLARE sps CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.procedures
    WHERE schema_id = SCHEMA_ID(N'dbo') AND name IN (
        'SP_Fin_Conciliacion_Crear','SP_Fin_Conciliacion_Confirmar','SP_Fin_Conciliacion_Asociar',
        'SP_Fin_Conciliacion_Desasociar','SP_Fin_Conciliacion_Revisar','SP_Fin_Conciliacion_Anular',
        'SP_Fin_Extracto_Preview_Registrar','SP_Fin_Extracto_Importar','SP_Fin_Extracto_Anular'
    )
    ORDER BY name;
OPEN sps;
FETCH NEXT FROM sps INTO @Sp;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM sys.database_permissions dp
        JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
        WHERE p.name = N'firme38_app' AND dp.class = 1
          AND dp.major_id = OBJECT_ID(N'dbo.' + @Sp) AND dp.permission_name = N'EXECUTE' AND dp.state = N'G'
    )
    BEGIN
        SET @Sql = N'GRANT EXECUTE ON dbo.' + QUOTENAME(@Sp) + N' TO firme38_app;';
        EXEC sp_executesql @Sql;
    END;
    FETCH NEXT FROM sps INTO @Sp;
END;
CLOSE sps;
DEALLOCATE sps;
GO

PRINT 'V10_4_7: flujo seguro, anulacion y previews de conciliacion aplicados en SIAM_TEST.';
GO
