/* ============================================================================
   FIRME38 - SUBETAPA 10.2.1
   V10_2_7 - Anulación segura de compras con reversión financiera - SOLO SIAM_TEST
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: V10_2_7 solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_AnularCompraConReversion
    @IdCompra INT,
    @IdUsuario INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdSesionCajaReversion INT = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoCompra VARCHAR(20), @IdExistente BIGINT;
    SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 53400, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 53401, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Motivo = '' THROW 53402, 'El motivo es obligatorio.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 53403, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 53404, 'Solo un Administrador puede anular compras con reversion financiera.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SELECT @IdCompra AS IdCompra, 'OPERACION_YA_APLICADA' AS Estado, @IdExistente AS IdReferencia;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @EstadoCompra = Estado FROM dbo.Compra WITH (UPDLOCK,HOLDLOCK) WHERE IdCompra=@IdCompra;
        IF @EstadoCompra IS NULL THROW 53405, 'La compra no existe.', 1;

        IF @EstadoCompra = 'ANULADA'
        BEGIN
            IF NOT EXISTS (SELECT 1 FROM dbo.PagoCompra WHERE IdCompra=@IdCompra AND Estado='CONFIRMADO')
            BEGIN
                COMMIT TRANSACTION;
                SELECT @IdCompra AS IdCompra, 'YA_ANULADA' AS Estado, CAST(NULL AS BIGINT) AS IdReferencia;
                RETURN;
            END;
            THROW 53406, 'La compra esta anulada pero tiene pagos confirmados inconsistentes.', 1;
        END;

        IF @EstadoCompra = 'RECIBIDA'
            THROW 53407, 'No se puede anular una compra RECIBIDA por este flujo. Requiere proceso compensatorio de stock y finanzas separado, no implementado por seguridad.', 1;

        IF @EstadoCompra <> 'PENDIENTE'
            THROW 53408, 'Solo se pueden anular compras PENDIENTE (o aplicar flujo compensatorio autorizado para RECIBIDA).', 1;

        /* Revertir pagos confirmados de compra */
        DECLARE @IdPagoCompra INT, @IdMovPago BIGINT, @IdCuenta INT, @IdSesionOriginal INT, @Importe DECIMAL(14,2), @Signo SMALLINT;
        DECLARE @IdSesionDestino INT, @EstadoSesionOriginal VARCHAR(20), @CuentaCaja INT, @SesionEstadoDestino VARCHAR(20), @CajaDestino INT;

        DECLARE pagos CURSOR LOCAL FAST_FORWARD FOR
            SELECT pc.IdPagoCompra, mf.IdMovimientoFinanciero, mf.IdCuentaFinanciera, mf.IdSesionCaja, mf.Importe, mf.Signo
            FROM dbo.PagoCompra pc
            INNER JOIN dbo.MovimientoFinanciero mf ON mf.Origen='PAGO_COMPRA' AND mf.IdOrigen=pc.IdPagoCompra AND mf.Estado='CONFIRMADO'
            WHERE pc.IdCompra=@IdCompra AND pc.Estado='CONFIRMADO'
            ORDER BY pc.IdPagoCompra;
        OPEN pagos;
        FETCH NEXT FROM pagos INTO @IdPagoCompra, @IdMovPago, @IdCuenta, @IdSesionOriginal, @Importe, @Signo;
        WHILE @@FETCH_STATUS = 0
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado=@IdMovPago)
                THROW 53409, 'Existe una reversion previa de pago asociado a la compra. No se permite duplicar.', 1;

            SET @IdSesionDestino = @IdSesionOriginal;
            SET @EstadoSesionOriginal = NULL;
            IF @IdSesionOriginal IS NOT NULL
                SELECT @EstadoSesionOriginal = Estado FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionOriginal;
            IF @EstadoSesionOriginal = 'CERRADA'
            BEGIN
                IF @IdSesionCajaReversion IS NULL
                    THROW 53410, 'La compra tiene pagos en sesiones cerradas. Indique @IdSesionCajaReversion abierta para registrar la compensacion.', 1;
                SELECT @SesionEstadoDestino=Estado, @CajaDestino=IdCaja FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCajaReversion;
                IF @SesionEstadoDestino IS NULL OR @SesionEstadoDestino <> 'ABIERTA' THROW 53411, 'La sesion de reversion indicada no esta abierta.', 1;
                SELECT @CuentaCaja=IdCaja FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera=@IdCuenta;
                IF @CuentaCaja IS NOT NULL AND @CuentaCaja <> @CajaDestino
                    THROW 53412, 'La sesion de reversion no corresponde a la caja de la cuenta original.', 1;
                SET @IdSesionDestino = @IdSesionCajaReversion;
            END;

            INSERT INTO dbo.MovimientoFinanciero
                (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe, IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia, IdMovimientoReversado)
            VALUES
                (@IdCuenta, @IdSesionDestino, 'REVERSION', CASE WHEN @Signo=1 THEN -1 ELSE 1 END, @Importe, @IdUsuario,
                 'REVERSION', @IdMovPago, 'CONFIRMADO', CONCAT('Reversion por anulacion compra ', @IdCompra, ': ', @Motivo),
                 CONCAT(@ClaveIdempotencia, ':REV:PAGOCOMPRA:', @IdPagoCompra), @IdMovPago);

            UPDATE dbo.PagoCompra SET Estado='ANULADO' WHERE IdPagoCompra=@IdPagoCompra AND Estado='CONFIRMADO';
            FETCH NEXT FROM pagos INTO @IdPagoCompra, @IdMovPago, @IdCuenta, @IdSesionOriginal, @Importe, @Signo;
        END;
        CLOSE pagos; DEALLOCATE pagos;

        /* Anular compra PENDIENTE (trigger permite PENDIENTE->ANULADA; ya no hay pagos confirmados) */
        UPDATE dbo.Compra SET Estado='ANULADA' WHERE IdCompra=@IdCompra AND Estado='PENDIENTE';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ANULAR_COMPRA_CON_REVERSION', 'Compra', CAST(@IdCompra AS VARCHAR(100)), 'ANULAR', 'OK', @Motivo, @ClaveIdempotencia);

        COMMIT TRANSACTION;
        SELECT @IdCompra AS IdCompra, 'ANULADA_CON_REVERSION' AS Estado, CAST(NULL AS BIGINT) AS IdReferencia;
    END TRY
    BEGIN CATCH
        IF CURSOR_STATUS('local','pagos') >= -1
        BEGIN
            CLOSE pagos;
            DEALLOCATE pagos;
        END;
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627) AND @ClaveIdempotencia IS NOT NULL
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=@ClaveIdempotencia)
            BEGIN
                SELECT @IdCompra AS IdCompra, 'OPERACION_YA_APLICADA' AS Estado, CAST(NULL AS BIGINT) AS IdReferencia;
                RETURN;
            END;
        END;
        THROW;
    END CATCH
END;
GO

GRANT EXECUTE ON OBJECT::dbo.SP_Caja_AnularCompraConReversion TO [firme38_app];
GO

PRINT 'V10_2_7: anulacion segura de compra con reversion aplicada en SIAM_TEST.';
GO
