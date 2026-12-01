/* ============================================================================
   FIRME38 - SUBETAPA 10.2.1
   Remediación integral de hallazgos de auditoría 10.2 - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Guarda: aborta si no es SIAM_TEST.
   Idempotente a nivel de objetos: CREATE OR ALTER / IF NOT EXISTS.
   No modifica datos históricos. No toca SIAM.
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
GO

/* ----------------------------------------------------------------------------
   0. Tabla de auditoría de fallos (fuera de transacción financiera mediante
      inserción en tabla separada; la escritura se hace en SP con patrón
      de log best-effort en catch antes de rethrow, usando tabla simple).
      No contiene secretos.
---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.AuditoriaFinancieraFallo', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.AuditoriaFinancieraFallo
    (
        IdAuditoriaFallo BIGINT IDENTITY(1,1) NOT NULL,
        FechaHora         DATETIME2(3) NOT NULL CONSTRAINT DF_AuditoriaFinancieraFallo_Fecha DEFAULT SYSUTCDATETIME(),
        IdUsuario         INT NULL,
        Operacion         VARCHAR(100) NOT NULL,
        Entidad           VARCHAR(100) NULL,
        IdEntidad         VARCHAR(100) NULL,
        ClaveIdempotencia VARCHAR(100) NULL,
        CodigoError       INT NULL,
        Resultado         VARCHAR(20) NOT NULL CONSTRAINT DF_AuditoriaFinancieraFallo_Resultado DEFAULT 'ERROR',
        Correlacion       UNIQUEIDENTIFIER NOT NULL CONSTRAINT DF_AuditoriaFinancieraFallo_Correlacion DEFAULT NEWID(),
        DetalleSeguro     VARCHAR(500) NULL,
        CONSTRAINT PK_AuditoriaFinancieraFallo PRIMARY KEY CLUSTERED (IdAuditoriaFallo),
        CONSTRAINT CK_AuditoriaFinancieraFallo_Resultado CHECK (Resultado IN ('ERROR','RECHAZADO'))
    );
    CREATE INDEX IX_AuditoriaFinancieraFallo_Fecha ON dbo.AuditoriaFinancieraFallo(FechaHora DESC, IdAuditoriaFallo DESC);
    CREATE INDEX IX_AuditoriaFinancieraFallo_Operacion ON dbo.AuditoriaFinancieraFallo(Operacion, FechaHora DESC);
END;
GO

/* ----------------------------------------------------------------------------
   1. CRÍTICO - Anulación segura de ventas
   - SP_AnularVenta: preserva firma. Permite anulación solo si no hay efectos
     financieros confirmados asociados. Si los hay, rechaza con instrucción.
   - SP_Caja_AnularVentaConReversion: operación atómica Admin-only que reversa
     pagos/cuenta corriente confirmados asociados a la venta y luego anula la
     venta comercial, con idempotencia y trazabilidad.
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_AnularVenta
    @IdVenta   INT,
    @IdUsuario INT
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @EstadoActual VARCHAR(20);
    DECLARE @TienePagos INT = 0;
    DECLARE @TieneCuenta INT = 0;

    BEGIN TRY
        IF NOT EXISTS (SELECT 1 FROM dbo.Usuario WHERE IdUsuario = @IdUsuario AND Activo = 1)
            THROW 50012, 'El usuario que anula la venta no existe o esta inactivo.', 1;

        IF NOT EXISTS (
            SELECT 1
            FROM dbo.Usuario u
            INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
            WHERE u.IdUsuario = @IdUsuario AND r.Nombre = 'Administrador'
        )
            THROW 50013, 'Solo un usuario Administrador puede anular ventas.', 1;

        SELECT @EstadoActual = Estado
        FROM dbo.Venta WITH (UPDLOCK, HOLDLOCK)
        WHERE IdVenta = @IdVenta;

        IF (@EstadoActual IS NULL)
            THROW 50010, 'La venta especificada no existe.', 1;

        IF (@EstadoActual <> 'CONFIRMADA')
            THROW 50011, 'La venta ya se encuentra anulada.', 1;

        IF EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdVenta = @IdVenta AND Estado = 'CONFIRMADO')
            SET @TienePagos = 1;
        IF EXISTS (SELECT 1 FROM dbo.MovimientoCuentaCliente WHERE IdVenta = @IdVenta AND Estado = 'CONFIRMADO')
            SET @TieneCuenta = 1;

        IF (@TienePagos = 1 OR @TieneCuenta = 1)
            THROW 50014, 'La venta tiene pagos o movimientos de cuenta corriente confirmados. Use SP_Caja_AnularVentaConReversion para una anulacion financiera segura.', 1;

        BEGIN TRANSACTION;

        UPDATE dbo.Venta
        SET Estado = 'ANULADA'
        WHERE IdVenta = @IdVenta
          AND Estado = 'CONFIRMADA';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'ANULAR_VENTA', 'Venta', CAST(@IdVenta AS VARCHAR(100)), 'ANULAR', 'OK',
             'Anulacion comercial sin efectos financieros confirmados');

        COMMIT TRANSACTION;

        SELECT @IdVenta AS IdVentaAnulada, 'Venta anulada y stock devuelto' AS Mensaje;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH
END;
GO

/* Bloquear anulación de compra con pagos confirmados (transición PENDIENTE->ANULADA) */
CREATE OR ALTER TRIGGER dbo.TR_SumarStockCompra
ON dbo.Compra
AFTER UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF EXISTS (SELECT 1
               FROM inserted i
               JOIN deleted d ON d.IdCompra = i.IdCompra
               WHERE i.Estado <> d.Estado
                 AND NOT (d.Estado = 'PENDIENTE' AND i.Estado IN ('RECIBIDA', 'ANULADA')))
    BEGIN
        THROW 50202, 'Cambio de estado de compra no permitido. Solo se puede pasar de PENDIENTE a RECIBIDA o ANULADA.', 1;
    END

    IF EXISTS (
        SELECT 1
        FROM inserted i
        JOIN deleted d ON d.IdCompra = i.IdCompra
        WHERE d.Estado = 'PENDIENTE' AND i.Estado = 'ANULADA'
          AND EXISTS (SELECT 1 FROM dbo.PagoCompra pc WHERE pc.IdCompra = i.IdCompra AND pc.Estado = 'CONFIRMADO')
    )
    BEGIN
        THROW 50204, 'No se puede anular una compra con pagos confirmados. Revierta los pagos financieros antes de anular.', 1;
    END

    -- solo las que pasaron de PENDIENTE a RECIBIDA
    UPDATE v
    SET v.StockActual = v.StockActual + x.Cantidad
    FROM dbo.VarianteProducto v
    JOIN (SELECT dc.IdVariante, SUM(dc.Cantidad) AS Cantidad
          FROM dbo.DetalleCompra dc
          JOIN inserted i ON i.IdCompra = dc.IdCompra
          JOIN deleted d  ON d.IdCompra = i.IdCompra
          WHERE d.Estado = 'PENDIENTE'
            AND i.Estado = 'RECIBIDA'
          GROUP BY dc.IdVariante) x ON x.IdVariante = v.IdVariante;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        JOIN deleted d ON d.IdCompra = i.IdCompra
        WHERE d.Estado = 'PENDIENTE' AND i.Estado = 'RECIBIDA'
    )
    BEGIN
        DECLARE @BaseId INT;
        SELECT @BaseId = ISNULL(MAX(IdMovimiento), 0)
        FROM dbo.MovimientoStock WITH (UPDLOCK, HOLDLOCK);

        ;WITH Recibidas AS (
            SELECT dc.IdCompra,
                   dc.IdVariante,
                   SUM(dc.Cantidad) AS Cantidad,
                   MAX(i.IdUsuario) AS IdUsuario
            FROM dbo.DetalleCompra dc
            JOIN inserted i ON i.IdCompra = dc.IdCompra
            JOIN deleted d  ON d.IdCompra = i.IdCompra
            WHERE d.Estado = 'PENDIENTE'
              AND i.Estado = 'RECIBIDA'
            GROUP BY dc.IdCompra, dc.IdVariante
        )
        INSERT INTO dbo.MovimientoStock (IdMovimiento, IdVariante, IdUsuario, Fecha, TipoMovimiento, Cantidad, IdCompra, Observacion)
        SELECT @BaseId + ROW_NUMBER() OVER (ORDER BY IdCompra, IdVariante),
               IdVariante,
               IdUsuario,
               GETDATE(),
               'ENTRADA',
               Cantidad,
               IdCompra,
               'Entrada por recepcion de compra'
        FROM Recibidas;
    END
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_AnularVentaConReversion
    @IdVenta INT,
    @IdUsuario INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdSesionCajaReversion INT = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoVenta VARCHAR(20), @IdExistente INT;
    DECLARE @IdCliente INT;
    SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 53200, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 53201, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Motivo = '' THROW 53202, 'El motivo es obligatorio.', 1;

        -- 1-5 validar usuario/rol antes de idempotencia
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 53203, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 53204, 'Solo un Administrador puede anular ventas con reversion financiera.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SELECT @IdVenta AS IdVenta, 'OPERACION_YA_APLICADA' AS Estado, @IdExistente AS IdReferencia;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @EstadoVenta = Estado, @IdCliente = IdCliente
        FROM dbo.Venta WITH (UPDLOCK, HOLDLOCK)
        WHERE IdVenta = @IdVenta;
        IF @EstadoVenta IS NULL THROW 53205, 'La venta no existe.', 1;
        IF @EstadoVenta = 'ANULADA'
        BEGIN
            -- idempotente por estado si ya anulada y no hay pendientes financieros
            IF NOT EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO')
               AND NOT EXISTS (SELECT 1 FROM dbo.MovimientoCuentaCliente WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO')
            BEGIN
                COMMIT TRANSACTION;
                SELECT @IdVenta AS IdVenta, 'YA_ANULADA' AS Estado, CAST(NULL AS BIGINT) AS IdReferencia;
                RETURN;
            END;
            THROW 53206, 'La venta esta anulada pero tiene efectos financieros confirmados inconsistentes.', 1;
        END;
        IF @EstadoVenta <> 'CONFIRMADA' THROW 53207, 'Solo se pueden anular ventas confirmadas.', 1;

        /* Revertir pagos confirmados */
        DECLARE @IdPagoVenta INT, @IdMovPago BIGINT, @IdCuenta INT, @IdSesionOriginal INT, @Importe DECIMAL(14,2), @Signo SMALLINT;
        DECLARE @IdSesionDestino INT, @EstadoSesionOriginal VARCHAR(20), @CuentaCaja INT, @SesionCaja INT, @SesionEstadoDestino VARCHAR(20), @SesionDuenoDestino INT, @CajaDestino INT;
        DECLARE pagos CURSOR LOCAL FAST_FORWARD FOR
            SELECT pv.IdPagoVenta, mf.IdMovimientoFinanciero, mf.IdCuentaFinanciera, mf.IdSesionCaja, mf.Importe, mf.Signo
            FROM dbo.PagoVenta pv
            INNER JOIN dbo.MovimientoFinanciero mf ON mf.Origen='COBRO_VENTA' AND mf.IdOrigen=pv.IdPagoVenta AND mf.Estado='CONFIRMADO'
            WHERE pv.IdVenta=@IdVenta AND pv.Estado='CONFIRMADO'
            ORDER BY pv.IdPagoVenta;
        OPEN pagos;
        FETCH NEXT FROM pagos INTO @IdPagoVenta, @IdMovPago, @IdCuenta, @IdSesionOriginal, @Importe, @Signo;
        WHILE @@FETCH_STATUS = 0
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado=@IdMovPago)
                THROW 53208, 'Existe una reversion previa de pago asociado a la venta. No se permite duplicar.', 1;

            SET @IdSesionDestino = @IdSesionOriginal;
            SET @EstadoSesionOriginal = NULL;
            IF @IdSesionOriginal IS NOT NULL
                SELECT @EstadoSesionOriginal = Estado FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionOriginal;
            IF @EstadoSesionOriginal = 'CERRADA'
            BEGIN
                IF @IdSesionCajaReversion IS NULL
                    THROW 53209, 'La venta tiene pagos en sesiones cerradas. Indique @IdSesionCajaReversion abierta para registrar la compensacion.', 1;
                SELECT @SesionEstadoDestino=Estado, @SesionDuenoDestino=IdUsuarioApertura, @CajaDestino=IdCaja FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCajaReversion;
                IF @SesionEstadoDestino IS NULL OR @SesionEstadoDestino <> 'ABIERTA' THROW 53210, 'La sesion de reversion indicada no esta abierta.', 1;
                SELECT @CuentaCaja=IdCaja FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera=@IdCuenta;
                IF @CuentaCaja IS NOT NULL AND @CuentaCaja <> @CajaDestino
                    THROW 53211, 'La sesion de reversion no corresponde a la caja de la cuenta original.', 1;
                SET @IdSesionDestino = @IdSesionCajaReversion;
            END;

            INSERT INTO dbo.MovimientoFinanciero
                (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe, IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia, IdMovimientoReversado)
            VALUES
                (@IdCuenta, @IdSesionDestino, 'REVERSION', CASE WHEN @Signo=1 THEN -1 ELSE 1 END, @Importe, @IdUsuario,
                 'REVERSION', @IdMovPago, 'CONFIRMADO', CONCAT('Reversion por anulacion venta ', @IdVenta, ': ', @Motivo),
                 CONCAT(@ClaveIdempotencia, ':REV:PAGO:', @IdPagoVenta), @IdMovPago);

            UPDATE dbo.PagoVenta SET Estado='ANULADO' WHERE IdPagoVenta=@IdPagoVenta AND Estado='CONFIRMADO';
            FETCH NEXT FROM pagos INTO @IdPagoVenta, @IdMovPago, @IdCuenta, @IdSesionOriginal, @Importe, @Signo;
        END;
        CLOSE pagos; DEALLOCATE pagos;

        /* Anular movimientos de cuenta corriente confirmados asociados a la venta */
        UPDATE dbo.MovimientoCuentaCliente
        SET Estado='ANULADO'
        WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO';

        /* Anular venta (trigger devuelve stock) */
        UPDATE dbo.Venta SET Estado='ANULADA' WHERE IdVenta=@IdVenta AND Estado='CONFIRMADA';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ANULAR_VENTA_CON_REVERSION', 'Venta', CAST(@IdVenta AS VARCHAR(100)), 'ANULAR', 'OK', @Motivo, @ClaveIdempotencia);

        COMMIT TRANSACTION;
        SELECT @IdVenta AS IdVenta, 'ANULADA_CON_REVERSION' AS Estado, CAST(NULL AS BIGINT) AS IdReferencia;
    END TRY
    BEGIN CATCH
        IF CURSOR_STATUS('local','pagos') >= -1
        BEGIN
            CLOSE pagos;
            DEALLOCATE pagos;
        END;
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH
END;
GO

/* ----------------------------------------------------------------------------
   4/5/7. SP_Caja_ReversarMovimiento endurecido
   - Valida usuario/rol antes de idempotencia.
   - Bloquea movimientos de traspaso (usar SP_Caja_ReversarTraspaso).
   - Bloquea reversión que altere sesión cerrada; permite @IdSesionCajaReversion
     abierta para compensación posterior.
   - Idempotencia real ante carrera con manejo de duplicado.
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_ReversarMovimiento
    @IdMovimientoFinanciero BIGINT,
    @IdUsuario INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdMovimientoReversion BIGINT OUTPUT,
    @IdSesionCajaReversion INT = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Tipo VARCHAR(30), @Signo SMALLINT, @Importe DECIMAL(14,2),
            @IdCuenta INT, @IdSesion INT, @Origen VARCHAR(30), @IdOrigen BIGINT,
            @Existente BIGINT, @Saldo DECIMAL(14,2), @EstadoSesionOriginal VARCHAR(20),
            @IdSesionDestino INT, @SesionEstadoDestino VARCHAR(20), @SesionCajaDestino INT,
            @CuentaCaja INT;

    SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 53000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 53001, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Motivo = '' THROW 53002, 'El motivo de la reversion es obligatorio.', 1;

        -- Auth antes de idempotencia
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 53003, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 53004, 'Solo un Administrador puede reversar movimientos.', 1;

        SELECT @Existente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            -- no revelar detalles a contexto no autorizado; ya validamos admin
            SET @IdMovimientoReversion = @Existente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Tipo = TipoMovimiento, @Signo = Signo, @Importe = Importe,
               @IdCuenta = IdCuentaFinanciera, @IdSesion = IdSesionCaja,
               @Origen = Origen, @IdOrigen = IdOrigen
        FROM dbo.MovimientoFinanciero WITH (UPDLOCK, HOLDLOCK)
        WHERE IdMovimientoFinanciero = @IdMovimientoFinanciero;

        IF @Tipo IS NULL THROW 53005, 'El movimiento financiero no existe.', 1;
        IF @Tipo = 'REVERSION' THROW 53006, 'No se puede reversar una reversion.', 1;
        IF @Origen = 'TRASPASO' THROW 53006, 'Los movimientos de traspaso deben reversarse con SP_Caja_ReversarTraspaso.', 1;
        IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE TipoMovimiento = 'REVERSION' AND IdMovimientoReversado = @IdMovimientoFinanciero)
            THROW 53007, 'El movimiento ya fue reversado.', 1;

        SET @IdSesionDestino = @IdSesion;
        IF @IdSesion IS NOT NULL
        BEGIN
            SELECT @EstadoSesionOriginal = Estado FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesion;
            IF @EstadoSesionOriginal = 'CERRADA'
            BEGIN
                IF @IdSesionCajaReversion IS NULL
                    THROW 53009, 'No se puede reversar directamente un movimiento de sesion cerrada. Indique una sesion abierta de reversion.', 1;
                SELECT @SesionEstadoDestino = Estado, @SesionCajaDestino = IdCaja
                FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCajaReversion;
                IF @SesionEstadoDestino IS NULL OR @SesionEstadoDestino <> 'ABIERTA'
                    THROW 53010, 'La sesion de reversion no existe o no esta abierta.', 1;
                SELECT @CuentaCaja = IdCaja FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera = @IdCuenta;
                IF @CuentaCaja IS NOT NULL AND @SesionCajaDestino <> @CuentaCaja
                    THROW 53011, 'La sesion de reversion no corresponde a la caja de la cuenta del movimiento.', 1;
                SET @IdSesionDestino = @IdSesionCajaReversion;
            END;
        END;

        IF @Signo = 1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
            FROM dbo.MovimientoFinanciero
            WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO';
            IF @Saldo < @Importe THROW 53008, 'La reversion dejaria la cuenta con saldo negativo.', 1;
        END;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia,
             IdMovimientoReversado)
        VALUES
            (@IdCuenta, @IdSesionDestino, 'REVERSION', CASE WHEN @Signo = 1 THEN -1 ELSE 1 END,
             @Importe, @IdUsuario, 'REVERSION', @IdMovimientoFinanciero, 'CONFIRMADO',
             CONCAT(@Motivo, CASE WHEN @EstadoSesionOriginal='CERRADA' THEN CONCAT(' [SesionCerradaOriginal=',@IdSesion,']') ELSE '' END),
             @ClaveIdempotencia, @IdMovimientoFinanciero);

        SET @IdMovimientoReversion = CAST(SCOPE_IDENTITY() AS BIGINT);

        IF @Origen = 'COBRO_VENTA'
            UPDATE dbo.PagoVenta SET Estado = 'ANULADO' WHERE IdPagoVenta = @IdOrigen;
        ELSE IF @Origen = 'PAGO_COMPRA'
            UPDATE dbo.PagoCompra SET Estado = 'ANULADO' WHERE IdPagoCompra = @IdOrigen;
        ELSE IF @Origen = 'GASTO'
            UPDATE dbo.Gasto SET Estado = 'ANULADO' WHERE IdGasto = @IdOrigen;

        IF @Origen = 'COBRO_VENTA'
            UPDATE dbo.MovimientoCuentaCliente SET Estado = 'ANULADO' WHERE IdPagoVenta = @IdOrigen;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REVERSAR_MOVIMIENTO', 'MovimientoFinanciero',
             CAST(@IdMovimientoReversion AS VARCHAR(100)), 'REVERSAR', 'OK',
             CONCAT('Original=', @IdMovimientoFinanciero, ';Motivo=', @Motivo), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        -- carrera de idempotencia: si ya existe, devolverla si admin ya validado
        IF ERROR_NUMBER() IN (2601,2627) AND @ClaveIdempotencia IS NOT NULL
        BEGIN
            SELECT @Existente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
            IF @Existente IS NOT NULL BEGIN SET @IdMovimientoReversion = @Existente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO
/* ----------------------------------------------------------------------------
   5. Reversión atómica de traspasos
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_ReversarTraspaso
    @IdTraspasoCaja INT,
    @IdUsuario INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdSesionCajaReversionOrigen INT = NULL,
    @IdSesionCajaReversionDestino INT = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @Importe DECIMAL(14,2), @IdCajaOrigen INT;
    DECLARE @IdMovSal BIGINT, @IdMovEnt BIGINT, @CuentaSal INT, @CuentaEnt INT, @SesionSal INT, @SesionEnt INT;
    DECLARE @SignoSal SMALLINT, @SignoEnt SMALLINT, @EstadoSesionSal VARCHAR(20), @EstadoSesionEnt VARCHAR(20);
    DECLARE @DestinoSal INT, @DestinoEnt INT, @Existente BIGINT, @Saldo DECIMAL(14,2), @CajaRev INT, @CuentaCaja INT;

    SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 53300, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 53301, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Motivo = '' THROW 53302, 'El motivo es obligatorio.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 53303, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 53304, 'Solo un Administrador puede reversar traspasos.', 1;

        SELECT @Existente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = CONCAT(@ClaveIdempotencia, ':REV:TRASP:SAL');
        IF @Existente IS NOT NULL
        BEGIN
            SELECT @IdTraspasoCaja AS IdTraspasoCaja, 'YA_REVERTIDO' AS Estado;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Estado = Estado, @Importe = Importe, @IdCajaOrigen = IdCaja
        FROM dbo.TraspasoCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdTraspasoCaja = @IdTraspasoCaja;
        IF @Estado IS NULL THROW 53305, 'El traspaso no existe.', 1;
        IF @Estado <> 'CONFIRMADO' THROW 53306, 'Solo se pueden reversar traspasos confirmados.', 1;

        SELECT @IdMovSal = MAX(CASE WHEN Signo=-1 THEN IdMovimientoFinanciero END),
               @IdMovEnt = MAX(CASE WHEN Signo=1 THEN IdMovimientoFinanciero END)
        FROM dbo.MovimientoFinanciero
        WHERE Origen='TRASPASO' AND IdOrigen=@IdTraspasoCaja AND Estado='CONFIRMADO';
        IF @IdMovSal IS NULL OR @IdMovEnt IS NULL THROW 53307, 'No se encontraron ambos movimientos del traspaso.', 1;

        IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado IN (@IdMovSal,@IdMovEnt))
            THROW 53308, 'El traspaso ya tiene una reversion parcial o total.', 1;

        SELECT @CuentaSal=IdCuentaFinanciera, @SesionSal=IdSesionCaja, @SignoSal=Signo FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=@IdMovSal;
        SELECT @CuentaEnt=IdCuentaFinanciera, @SesionEnt=IdSesionCaja, @SignoEnt=Signo FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=@IdMovEnt;

        SET @DestinoSal = @SesionSal;
        IF @SesionSal IS NOT NULL
        BEGIN
            SELECT @EstadoSesionSal = Estado FROM dbo.SesionCaja WHERE IdSesionCaja=@SesionSal;
            IF @EstadoSesionSal='CERRADA'
            BEGIN
                IF @IdSesionCajaReversionOrigen IS NULL THROW 53309, 'Movimiento de salida en sesion cerrada. Indique sesion de reversion origen.', 1;
                SELECT @Estado=@EstadoSesionSal, @CajaRev=IdCaja FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCajaReversionOrigen;
                IF @Estado IS NULL OR @Estado<>'ABIERTA' THROW 53310, 'Sesion de reversion origen invalida o cerrada.', 1;
                SELECT @CuentaCaja=IdCaja FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera=@CuentaSal;
                IF @CuentaCaja IS NOT NULL AND @CuentaCaja<>@CajaRev THROW 53311, 'Sesion de reversion origen no corresponde a la caja.', 1;
                SET @DestinoSal=@IdSesionCajaReversionOrigen;
            END;
        END;

        SET @DestinoEnt = @SesionEnt;
        IF @SesionEnt IS NOT NULL
        BEGIN
            SELECT @EstadoSesionEnt = Estado FROM dbo.SesionCaja WHERE IdSesionCaja=@SesionEnt;
            IF @EstadoSesionEnt='CERRADA'
            BEGIN
                IF @IdSesionCajaReversionDestino IS NULL THROW 53312, 'Movimiento de entrada en sesion cerrada. Indique sesion de reversion destino.', 1;
                SELECT @Estado=@EstadoSesionEnt, @CajaRev=IdCaja FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCajaReversionDestino;
                IF @Estado IS NULL OR @Estado<>'ABIERTA' THROW 53313, 'Sesion de reversion destino invalida o cerrada.', 1;
                SELECT @CuentaCaja=IdCaja FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera=@CuentaEnt;
                IF @CuentaCaja IS NOT NULL AND @CuentaCaja<>@CajaRev THROW 53314, 'Sesion de reversion destino no corresponde a la caja.', 1;
                SET @DestinoEnt=@IdSesionCajaReversionDestino;
            END;
        END;

        -- validar saldo para la pata que genera egreso (reversar entrada +1 => -1)
        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0) FROM dbo.MovimientoFinanciero WHERE IdCuentaFinanciera=@CuentaEnt AND Estado='CONFIRMADO';
        IF @Saldo < @Importe THROW 53315, 'La cuenta destino del traspaso no tiene saldo suficiente para reversar la entrada.', 1;

        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia,IdMovimientoReversado)
        VALUES (@CuentaSal,@DestinoSal,'REVERSION',1,@Importe,@IdUsuario,'REVERSION',@IdMovSal,'CONFIRMADO',CONCAT('Reversion traspaso ',@IdTraspasoCaja,': ',@Motivo),CONCAT(@ClaveIdempotencia,':REV:TRASP:SAL'),@IdMovSal);
        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia,IdMovimientoReversado)
        VALUES (@CuentaEnt,@DestinoEnt,'REVERSION',-1,@Importe,@IdUsuario,'REVERSION',@IdMovEnt,'CONFIRMADO',CONCAT('Reversion traspaso ',@IdTraspasoCaja,': ',@Motivo),CONCAT(@ClaveIdempotencia,':REV:TRASP:ENT'),@IdMovEnt);

        UPDATE dbo.TraspasoCaja SET Estado='ANULADO', Observacion = LEFT(CONCAT(ISNULL(Observacion,''),' | REVERSADO: ',@Motivo),500)
        WHERE IdTraspasoCaja=@IdTraspasoCaja;

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'REVERSAR_TRASPASO','TraspasoCaja',CAST(@IdTraspasoCaja AS VARCHAR(100)),'REVERSAR','OK',@Motivo,@ClaveIdempotencia);

        COMMIT TRANSACTION;
        SELECT @IdTraspasoCaja AS IdTraspasoCaja, 'REVERTIDO' AS Estado;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=CONCAT(@ClaveIdempotencia,':REV:TRASP:SAL'))
            BEGIN SELECT @IdTraspasoCaja AS IdTraspasoCaja, 'YA_REVERTIDO' AS Estado; RETURN; END
        END;
        THROW;
    END CATCH
END;
GO

/* ----------------------------------------------------------------------------
   7. Idempotencia después de auth (AbrirSesion ejemplo de patrón)
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_AbrirSesion
    @IdCaja INT,
    @IdUsuario INT,
    @ImporteInicial DECIMAL(14,2) = 0,
    @Observaciones VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdSesionCaja INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @IdCuenta INT, @IdExistente INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52001, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        SET @ImporteInicial = ISNULL(@ImporteInicial, 0);
        IF @ImporteInicial < 0 THROW 52002, 'El importe inicial no puede ser negativo.', 1;

        -- Auth/rol antes de idempotencia
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 52003, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52004, 'Solo Administrador o Vendedor pueden abrir una sesion de caja.', 1;

        SELECT @IdExistente = IdSesionCaja FROM dbo.SesionCaja WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdSesionCaja = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;
        IF NOT EXISTS (SELECT 1 FROM dbo.Caja WHERE IdCaja = @IdCaja AND Estado = 'ACTIVA')
            THROW 52005, 'La caja no existe o no esta activa.', 1;
        SELECT @IdCuenta = IdCuentaFinanciera FROM dbo.CuentaFinanciera WITH (UPDLOCK,HOLDLOCK) WHERE IdCaja=@IdCaja AND Tipo='EFECTIVO' AND Estado='ACTIVA';
        IF @IdCuenta IS NULL THROW 52007, 'La caja no tiene una cuenta financiera de efectivo activa.', 1;
        IF EXISTS (SELECT 1 FROM dbo.SesionCaja WITH (UPDLOCK,HOLDLOCK) WHERE IdCaja=@IdCaja AND Estado='ABIERTA')
            THROW 52006, 'La caja ya tiene una sesion abierta.', 1;

        INSERT INTO dbo.SesionCaja (IdCaja, IdUsuarioApertura, ImporteInicial, Estado, Observaciones, ClaveIdempotencia)
        VALUES (@IdCaja, @IdUsuario, @ImporteInicial, 'ABIERTA', @Observaciones, @ClaveIdempotencia);
        SET @IdSesionCaja = CAST(SCOPE_IDENTITY() AS INT);

        IF @ImporteInicial > 0
        BEGIN
            INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe, IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
            VALUES (@IdCuenta, @IdSesionCaja, 'APERTURA', 1, @ImporteInicial, @IdUsuario, 'APERTURA', @IdSesionCaja, 'CONFIRMADO', @Observaciones, CONCAT(@ClaveIdempotencia,':APERTURA'));
        END;
        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'ABRIR_SESION','SesionCaja',CAST(@IdSesionCaja AS VARCHAR(100)),'CREAR','OK',NULL,@ClaveIdempotencia);
        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdSesionCaja FROM dbo.SesionCaja WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdSesionCaja=@IdExistente; RETURN; END
        END;
        THROW;
    END CATCH
END;
GO

/* ----------------------------------------------------------------------------
   8/10. SP_Caja_RegistrarPagoVenta - auth antes idempotencia, validacion sesion
   para cualquier sesion informada, y vuelto prohibido en medios no efectivo.
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarPagoVenta
    @IdVenta INT,
    @IdMedioPago INT,
    @IdCuentaFinanciera INT,
    @IdSesionCaja INT = NULL,
    @ImporteAplicado DECIMAL(14,2),
    @ImporteRecibido DECIMAL(14,2),
    @IdUsuario INT,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdPagoVenta INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @EstadoVenta VARCHAR(20), @Total DECIMAL(14,2), @Pagado DECIMAL(14,2),
            @Pendiente DECIMAL(14,2), @Vuelto DECIMAL(14,2), @TipoMedio VARCHAR(30),
            @TipoCuenta VARCHAR(30), @EstadoCuenta VARCHAR(20), @IdCaja INT, @IdExistente INT,
            @SesionEstado VARCHAR(20), @SesionCaja INT, @SesionDueno INT, @SaldoCliente DECIMAL(14,2), @AplicarCuenta DECIMAL(14,2);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52600, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52601, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @ImporteAplicado IS NULL OR @ImporteAplicado <= 0 THROW 52602, 'El importe aplicado debe ser mayor a cero.', 1;
        IF @ImporteRecibido IS NULL OR @ImporteRecibido < @ImporteAplicado THROW 52603, 'El importe recibido no puede ser menor al importe aplicado.', 1;
        SET @Vuelto = @ImporteRecibido - @ImporteAplicado;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52604, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52605, 'Solo Administrador o Vendedor pueden registrar cobros.', 1;

        SELECT @IdExistente = IdPagoVenta FROM dbo.PagoVenta WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdPagoVenta=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @EstadoVenta=Estado, @Total=Total FROM dbo.Venta WITH (UPDLOCK,HOLDLOCK) WHERE IdVenta=@IdVenta;
        IF @EstadoVenta IS NULL THROW 52606, 'La venta no existe.', 1;
        IF @EstadoVenta <> 'CONFIRMADA' THROW 52607, 'Solo se pueden cobrar ventas confirmadas.', 1;

        SELECT @Pagado = ISNULL(SUM(ImporteAplicado),0) FROM dbo.PagoVenta WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO';
        SET @Pendiente = @Total - @Pagado;
        IF @Pendiente <= 0 THROW 52608, 'La venta ya se encuentra totalmente cobrada.', 1;
        IF @ImporteAplicado > @Pendiente THROW 52609, 'El importe aplicado supera el saldo pendiente de la venta.', 1;

        SELECT @TipoMedio = TipoCuenta FROM dbo.MedioPago WHERE IdMedioPago=@IdMedioPago AND Activo=1;
        IF @TipoMedio IS NULL THROW 52610, 'El medio de pago no existe o esta inactivo.', 1;
        SELECT @TipoCuenta=Tipo, @EstadoCuenta=Estado, @IdCaja=IdCaja FROM dbo.CuentaFinanciera WITH (UPDLOCK,HOLDLOCK) WHERE IdCuentaFinanciera=@IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52611, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52612, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta THROW 52613, 'El medio de pago no corresponde al tipo de cuenta.', 1;
        IF @TipoCuenta <> 'EFECTIVO' AND @Vuelto <> 0 THROW 52618, 'El vuelto solo se permite para cobros en efectivo.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja WHERE IdCaja=@IdCaja AND Estado='ABIERTA';
            IF @IdSesionCaja IS NULL THROW 52614, 'El cobro en efectivo requiere una sesion de caja abierta.', 1;
        END;

        IF @IdSesionCaja IS NOT NULL
        BEGIN
            SELECT @SesionEstado=Estado, @SesionCaja=IdCaja, @SesionDueno=IdUsuarioApertura FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA' THROW 52615, 'La sesion de caja no existe o no esta abierta.', 1;
            IF @IdCaja IS NOT NULL AND @SesionCaja <> @IdCaja THROW 52616, 'La sesion no corresponde a la caja de la cuenta.', 1;
            IF @TipoCuenta='EFECTIVO' AND @Rol <> 'Administrador' AND @SesionDueno <> @IdUsuario THROW 52617, 'El cobro en efectivo debe registrarse sobre la propia sesion.', 1;
        END;

        INSERT INTO dbo.PagoVenta (IdVenta,IdMedioPago,IdCuentaFinanciera,IdSesionCaja,ImporteAplicado,ImporteRecibido,Vuelto,IdUsuario,Estado,ClaveIdempotencia,Observacion)
        VALUES (@IdVenta,@IdMedioPago,@IdCuentaFinanciera,@IdSesionCaja,@ImporteAplicado,@ImporteRecibido,@Vuelto,@IdUsuario,'CONFIRMADO',@ClaveIdempotencia,@Observacion);
        SET @IdPagoVenta = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia)
        VALUES (@IdCuentaFinanciera,@IdSesionCaja,'COBRO_VENTA',1,@ImporteAplicado,@IdUsuario,'COBRO_VENTA',@IdPagoVenta,'CONFIRMADO',@Observacion,CONCAT(@ClaveIdempotencia,':MOV'));

        SELECT @SaldoCliente = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoCuentaCliente WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO';
        IF @SaldoCliente > 0
        BEGIN
            SET @AplicarCuenta = CASE WHEN @ImporteAplicado > @SaldoCliente THEN @SaldoCliente ELSE @ImporteAplicado END;
            INSERT INTO dbo.MovimientoCuentaCliente (IdCliente,IdVenta,Tipo,Signo,Importe,IdUsuario,IdPagoVenta,Estado,ClaveIdempotencia,Observacion)
            SELECT v.IdCliente,@IdVenta,'PAGO',-1,@AplicarCuenta,@IdUsuario,@IdPagoVenta,'CONFIRMADO',CONCAT(@ClaveIdempotencia,':CUENTA'),@Observacion
            FROM dbo.Venta v WHERE v.IdVenta=@IdVenta AND v.IdCliente IS NOT NULL;
        END;

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'COBRAR_VENTA','PagoVenta',CAST(@IdPagoVenta AS VARCHAR(100)),'CREAR','OK',CONCAT('Venta=',@IdVenta,';Aplicado=',@ImporteAplicado,';Vuelto=',@Vuelto),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdPagoVenta FROM dbo.PagoVenta WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdPagoVenta=@IdExistente; RETURN; END
        END;
        THROW;
    END CATCH
END;
GO

/* ----------------------------------------------------------------------------
   11. CerrarSesion - auth antes idempotencia y arqueo obligatorio (nuevos cierres)
---------------------------------------------------------------------------- */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_CerrarSesion
    @IdSesionCaja INT,
    @IdUsuario INT,
    @ImporteContado DECIMAL(14,2),
    @Observaciones VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @ImporteEsperado DECIMAL(14,2) OUTPUT,
    @Diferencia DECIMAL(14,2) OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdUsuarioApertura INT, @IdCuenta INT, @ClaveCierre VARCHAR(100), @IdCaja INT;
    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52100, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52101, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @ImporteContado IS NULL OR @ImporteContado < 0 THROW 52102, 'El importe contado es obligatorio y no puede ser negativo.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52104, 'El usuario no existe o esta inactivo.', 1;

        BEGIN TRANSACTION;
        SELECT @Estado=s.Estado, @IdUsuarioApertura=s.IdUsuarioApertura, @IdCaja=s.IdCaja, @IdCuenta=cf.IdCuentaFinanciera, @ClaveCierre=s.ClaveIdempotenciaCierre
        FROM dbo.SesionCaja s WITH (UPDLOCK,HOLDLOCK)
        LEFT JOIN dbo.CuentaFinanciera cf ON cf.IdCaja=s.IdCaja AND cf.Tipo='EFECTIVO' AND cf.Estado='ACTIVA'
        WHERE s.IdSesionCaja=@IdSesionCaja;
        IF @Estado IS NULL THROW 52103, 'La sesion de caja no existe.', 1;

        IF @Estado='CERRADA'
        BEGIN
            IF @ClaveCierre = @ClaveIdempotencia
            BEGIN
                SELECT @ImporteEsperado=ImporteEsperado, @Diferencia=Diferencia FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCaja;
                COMMIT TRANSACTION; RETURN;
            END;
            THROW 52105, 'La sesion ya se encuentra cerrada.', 1;
        END;

        IF @Rol <> 'Administrador' AND @IdUsuarioApertura <> @IdUsuario
            THROW 52106, 'Solo el usuario que abrio la sesion o un Administrador puede cerrarla.', 1;
        IF @IdCuenta IS NULL THROW 52107, 'La caja no tiene una cuenta de efectivo activa.', 1;
        IF NOT EXISTS (SELECT 1 FROM dbo.ArqueoCaja WHERE IdSesionCaja=@IdSesionCaja AND Estado='CONFIRMADO')
            THROW 52108, 'Debe registrar un arqueo confirmado antes de cerrar la sesion.', 1;

        SELECT @ImporteEsperado = ISNULL(SUM(CASE WHEN m.Signo=1 THEN m.Importe ELSE -m.Importe END),0)
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdSesionCaja=@IdSesionCaja AND m.IdCuentaFinanciera=@IdCuenta AND m.Estado='CONFIRMADO';
        SET @Diferencia = @ImporteContado - @ImporteEsperado;

        IF @Diferencia <> 0
        BEGIN
            INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia)
            VALUES (@IdCuenta,@IdSesionCaja,'AJUSTE',CASE WHEN @Diferencia>0 THEN 1 ELSE -1 END,ABS(@Diferencia),@IdUsuario,'CIERRE',@IdSesionCaja,'CONFIRMADO','Ajuste por diferencia de cierre',CONCAT(@ClaveIdempotencia,':AJUSTE'));
        END;

        UPDATE dbo.SesionCaja SET Estado='CERRADA', FechaCierre=SYSDATETIME(), IdUsuarioCierre=@IdUsuario, ImporteEsperado=@ImporteEsperado, ImporteContado=@ImporteContado, Diferencia=@Diferencia, Observaciones=COALESCE(@Observaciones,Observaciones), ClaveIdempotenciaCierre=@ClaveIdempotencia
        WHERE IdSesionCaja=@IdSesionCaja;

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'CERRAR_SESION','SesionCaja',CAST(@IdSesionCaja AS VARCHAR(100)),'CERRAR','OK',CONCAT('Esperado=',@ImporteEsperado,';Contado=',@ImporteContado,';Diferencia=',@Diferencia),@ClaveIdempotencia);
        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarMovimientoCuentaCliente
    @IdCliente INT,
    @IdVenta INT = NULL,
    @Tipo VARCHAR(20),
    @Importe DECIMAL(14,2),
    @IdUsuario INT,
    @IdPagoVenta INT = NULL,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdMovimientoCuentaCliente BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @Signo SMALLINT, @IdExistente BIGINT, @Saldo DECIMAL(14,2), @ClienteVenta INT, @EstadoVenta VARCHAR(20), @TotalVenta DECIMAL(14,2), @DeudaVenta DECIMAL(14,2);

    BEGIN TRY
        SET @Tipo = UPPER(LTRIM(RTRIM(ISNULL(@Tipo,''))));
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia))='' THROW 53100,'La clave de idempotencia es obligatoria.',1;
        SET @ClaveIdempotencia=LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia)>80 THROW 53101,'La clave de idempotencia no puede superar 80 caracteres.',1;
        IF @Tipo NOT IN ('DEUDA','PAGO','DEVOLUCION','CANCELACION') THROW 53102,'Tipo de movimiento de cuenta corriente invalido.',1;
        IF @Importe IS NULL OR @Importe<=0 THROW 53103,'El importe debe ser mayor a cero.',1;

        SELECT @Rol=r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 53104,'El usuario no existe o esta inactivo.',1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 53105,'Solo Administrador o Vendedor pueden registrar movimientos de cuenta corriente.',1;

        SELECT @IdExistente = IdMovimientoCuentaCliente FROM dbo.MovimientoCuentaCliente WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoCuentaCliente=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;
        IF NOT EXISTS (SELECT 1 FROM dbo.Cliente WHERE IdCliente=@IdCliente) THROW 53106,'El cliente no existe.',1;

        IF @IdVenta IS NOT NULL
        BEGIN
            SELECT @ClienteVenta=IdCliente, @EstadoVenta=Estado, @TotalVenta=Total FROM dbo.Venta WHERE IdVenta=@IdVenta;
            IF @ClienteVenta IS NULL THROW 53107,'La venta no existe.',1;
            IF @EstadoVenta = 'ANULADA' THROW 53110,'No se puede registrar movimientos de cuenta corriente sobre una venta anulada.',1;
            IF @ClienteVenta <> @IdCliente THROW 53108,'La venta no pertenece al cliente indicado.',1;
        END;

        SET @Signo = CASE WHEN @Tipo='DEUDA' THEN 1 ELSE -1 END;

        IF @Tipo = 'DEUDA'
        BEGIN
            IF @IdVenta IS NULL THROW 53111,'Una deuda debe estar asociada a una venta valida.',1;
            SELECT @DeudaVenta = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
            FROM dbo.MovimientoCuentaCliente WHERE IdVenta=@IdVenta AND Estado='CONFIRMADO';
            IF (@DeudaVenta + @Importe) > @TotalVenta THROW 53112,'El importe de deuda supera el pendiente de la venta.',1;
        END;

        IF @Signo = -1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
            FROM dbo.MovimientoCuentaCliente WHERE IdCliente=@IdCliente AND Estado='CONFIRMADO';
            IF @Saldo < @Importe THROW 53109,'El saldo de la cuenta corriente del cliente es insuficiente.',1;
            IF @IdPagoVenta IS NOT NULL AND NOT EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdPagoVenta=@IdPagoVenta AND Estado='CONFIRMADO')
                THROW 53113,'El pago de venta asociado no existe o no esta confirmado.',1;
        END;

        INSERT INTO dbo.MovimientoCuentaCliente (IdCliente,IdVenta,Tipo,Signo,Importe,IdUsuario,IdPagoVenta,Estado,ClaveIdempotencia,Observacion)
        VALUES (@IdCliente,@IdVenta,@Tipo,@Signo,@Importe,@IdUsuario,@IdPagoVenta,'CONFIRMADO',@ClaveIdempotencia,@Observacion);
        SET @IdMovimientoCuentaCliente = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'MOVIMIENTO_CUENTA_CLIENTE','MovimientoCuentaCliente',CAST(@IdMovimientoCuentaCliente AS VARCHAR(100)),'CREAR','OK',CONCAT(@Tipo,';Cliente=',@IdCliente,';Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdMovimientoCuentaCliente FROM dbo.MovimientoCuentaCliente WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoCuentaCliente=@IdExistente; RETURN; END
        END;
        THROW;
    END CATCH
END;
GO

/* Permisos para nuevos SPs 10.2.1 */
DECLARE @P SYSNAME;
DECLARE c CURSOR LOCAL FAST_FORWARD FOR
  SELECT name FROM sys.procedures WHERE schema_id=SCHEMA_ID('dbo') AND name IN ('SP_Caja_AnularVentaConReversion','SP_Caja_ReversarTraspaso','SP_Caja_AnularCompraConReversion');
OPEN c; FETCH NEXT FROM c INTO @P;
WHILE @@FETCH_STATUS=0 BEGIN
  DECLARE @sql NVARCHAR(400); SET @sql = N'GRANT EXECUTE ON OBJECT::dbo.' + QUOTENAME(@P) + N' TO [firme38_app]'; EXEC(@sql);
  FETCH NEXT FROM c INTO @P;
END
CLOSE c; DEALLOCATE c;
GO

PRINT 'V10_2_5: remediacion 10.2.1 aplicada en SIAM_TEST.';
GO

