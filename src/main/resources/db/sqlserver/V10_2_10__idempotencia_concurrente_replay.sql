/* ============================================================================
   V10_2_10 - Idempotencia concurrente: replay del resultado ya aplicado
   ----------------------------------------------------------------------------
   Reserva 2 de 10.2.1. Cuando dos solicitudes concurrentes usan la misma clave,
   la que pierde la carrera recibe el resultado de la operacion original (mismo
   id, HTTP 200) en lugar de un error de negocio. No se debilita nada:
     - auth/rol se valida antes de idempotencia;
     - el replay se resuelve DESPUES del lock de la entidad y DENTRO de la
       transaccion, por lo que ya no hay carrera;
     - misma clave + payload financiero distinto => error de negocio
       (52718 pago compra, 52619 cobro venta, 53012 reversion, 52008 apertura);
     - los indices UNIQUE sobre ClaveIdempotencia se mantienen.
   Base: SIAM_TEST. Idempotente y re-ejecutable.
============================================================================ */
SET NOCOUNT ON;
IF DB_NAME() <> N'SIAM_TEST' THROW 54100, 'V10_2_10 solo puede aplicarse en SIAM_TEST.', 1;
GO
CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarPagoCompra
    @IdCompra INT,
    @IdMedioPago INT,
    @IdCuentaFinanciera INT,
    @IdSesionCaja INT = NULL,
    @Importe DECIMAL(14,2),
    @IdUsuario INT,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdPagoCompra INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @EstadoCompra VARCHAR(20), @Total DECIMAL(14,2), @Pagado DECIMAL(14,2),
            @Pendiente DECIMAL(14,2), @TipoMedio VARCHAR(30), @TipoCuenta VARCHAR(30),
            @EstadoCuenta VARCHAR(20), @IdCaja INT, @IdExistente INT, @Saldo DECIMAL(14,2),
            @SesionEstado VARCHAR(20), @SesionCaja INT, @SesionDueno INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52700, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52701, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52702, 'El importe del pago debe ser mayor a cero.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52703, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52704, 'Solo un Administrador puede registrar pagos de compra.', 1;

        SELECT @IdExistente = IdPagoCompra FROM dbo.PagoCompra WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            -- Replay secuencial: misma clave solo es valida con el mismo payload financiero.
            IF EXISTS (SELECT 1 FROM dbo.PagoCompra WHERE IdPagoCompra=@IdExistente
                       AND (IdCompra<>@IdCompra OR Importe<>@Importe OR IdMedioPago<>@IdMedioPago
                            OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                THROW 52718, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            SET @IdPagoCompra=@IdExistente; RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @EstadoCompra=Estado, @Total=Total FROM dbo.Compra WITH (UPDLOCK,HOLDLOCK) WHERE IdCompra=@IdCompra;
        IF @EstadoCompra IS NULL THROW 52705, 'La compra no existe.', 1;

        -- Replay concurrente: el perdedor de la carrera, ya serializado por el lock
        -- de la compra, devuelve el pago que gano. No duplica efecto financiero.
        SELECT @IdExistente = IdPagoCompra FROM dbo.PagoCompra WITH (UPDLOCK,HOLDLOCK) WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.PagoCompra WHERE IdPagoCompra=@IdExistente
                       AND (IdCompra<>@IdCompra OR Importe<>@Importe OR IdMedioPago<>@IdMedioPago
                            OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                THROW 52718, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            COMMIT TRANSACTION;
            SET @IdPagoCompra=@IdExistente;
            RETURN;
        END;
        IF @EstadoCompra = 'ANULADA' THROW 52706, 'No se puede pagar una compra anulada.', 1;

        SELECT @Pagado = ISNULL(SUM(Importe),0) FROM dbo.PagoCompra WHERE IdCompra=@IdCompra AND Estado='CONFIRMADO';
        SET @Pendiente = @Total - @Pagado;
        IF @Pendiente <= 0 THROW 52707, 'La compra ya se encuentra totalmente pagada.', 1;
        IF @Importe > @Pendiente THROW 52708, 'El importe del pago supera el saldo pendiente de la compra.', 1;

        SELECT @TipoMedio = TipoCuenta FROM dbo.MedioPago WHERE IdMedioPago=@IdMedioPago AND Activo=1;
        IF @TipoMedio IS NULL THROW 52709, 'El medio de pago no existe o esta inactivo.', 1;
        SELECT @TipoCuenta=Tipo, @EstadoCuenta=Estado, @IdCaja=IdCaja FROM dbo.CuentaFinanciera WITH (UPDLOCK,HOLDLOCK) WHERE IdCuentaFinanciera=@IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52710, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52711, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta THROW 52712, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja WHERE IdCaja=@IdCaja AND Estado='ABIERTA';
            IF @IdSesionCaja IS NULL THROW 52713, 'El pago en efectivo requiere una sesion de caja abierta.', 1;
        END;

        IF @IdSesionCaja IS NOT NULL
        BEGIN
            SELECT @SesionEstado=Estado, @SesionCaja=IdCaja, @SesionDueno=IdUsuarioApertura FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA' THROW 52714, 'La sesion de caja no existe o no esta abierta.', 1;
            IF @IdCaja IS NOT NULL AND @SesionCaja <> @IdCaja THROW 52715, 'La sesion no corresponde a la caja de la cuenta.', 1;
            IF @TipoCuenta='EFECTIVO' AND @Rol <> 'Administrador' AND @SesionDueno <> @IdUsuario
                THROW 52717, 'El pago en efectivo debe registrarse sobre la propia sesion.', 1;
        END;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoFinanciero WHERE IdCuentaFinanciera=@IdCuentaFinanciera AND Estado='CONFIRMADO';
        IF @Saldo < @Importe THROW 52716, 'Saldo insuficiente para pagar la compra.', 1;

        INSERT INTO dbo.PagoCompra (IdCompra,IdMedioPago,IdCuentaFinanciera,IdSesionCaja,Importe,IdUsuario,Estado,ClaveIdempotencia,Observacion)
        VALUES (@IdCompra,@IdMedioPago,@IdCuentaFinanciera,@IdSesionCaja,@Importe,@IdUsuario,'CONFIRMADO',@ClaveIdempotencia,@Observacion);
        SET @IdPagoCompra = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia)
        VALUES (@IdCuentaFinanciera,@IdSesionCaja,'PAGO_COMPRA',-1,@Importe,@IdUsuario,'PAGO_COMPRA',@IdPagoCompra,'CONFIRMADO',@Observacion,CONCAT(@ClaveIdempotencia,':MOV'));

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'PAGAR_COMPRA','PagoCompra',CAST(@IdPagoCompra AS VARCHAR(100)),'CREAR','OK',CONCAT('Compra=',@IdCompra,';Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdPagoCompra FROM dbo.PagoCompra WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.PagoCompra WHERE IdPagoCompra=@IdExistente
                           AND (IdCompra<>@IdCompra OR Importe<>@Importe OR IdMedioPago<>@IdMedioPago
                                OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                    THROW 52718, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
                SET @IdPagoCompra=@IdExistente; RETURN;
            END;
        END;
        THROW;
    END CATCH
END;
GO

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
        IF @IdExistente IS NOT NULL
        BEGIN
            -- Replay secuencial: misma clave solo es valida con el mismo payload financiero.
            IF EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdPagoVenta=@IdExistente
                       AND (IdVenta<>@IdVenta OR ImporteAplicado<>@ImporteAplicado
                            OR ImporteRecibido<>@ImporteRecibido OR IdMedioPago<>@IdMedioPago
                            OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                THROW 52619, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            SET @IdPagoVenta=@IdExistente; RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @EstadoVenta=Estado, @Total=Total FROM dbo.Venta WITH (UPDLOCK,HOLDLOCK) WHERE IdVenta=@IdVenta;
        IF @EstadoVenta IS NULL THROW 52606, 'La venta no existe.', 1;

        -- Replay concurrente: serializado por el lock de la venta.
        SELECT @IdExistente = IdPagoVenta FROM dbo.PagoVenta WITH (UPDLOCK,HOLDLOCK) WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdPagoVenta=@IdExistente
                       AND (IdVenta<>@IdVenta OR ImporteAplicado<>@ImporteAplicado
                            OR ImporteRecibido<>@ImporteRecibido OR IdMedioPago<>@IdMedioPago
                            OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                THROW 52619, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            COMMIT TRANSACTION;
            SET @IdPagoVenta=@IdExistente;
            RETURN;
        END;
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
            IF @IdExistente IS NOT NULL
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.PagoVenta WHERE IdPagoVenta=@IdExistente
                           AND (IdVenta<>@IdVenta OR ImporteAplicado<>@ImporteAplicado
                                OR ImporteRecibido<>@ImporteRecibido OR IdMedioPago<>@IdMedioPago
                                OR IdCuentaFinanciera<>@IdCuentaFinanciera))
                    THROW 52619, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
                SET @IdPagoVenta=@IdExistente; RETURN;
            END
        END;
        THROW;
    END CATCH
END;
GO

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
            -- no revelar detalles a contexto no autorizado; ya validamos admin.
            -- La misma clave solo puede identificar la reversion del mismo movimiento.
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=@Existente
                       AND (TipoMovimiento<>'REVERSION' OR ISNULL(IdMovimientoReversado,-1)<>@IdMovimientoFinanciero))
                THROW 53012, 'La clave de idempotencia ya fue usada para reversar otro movimiento.', 1;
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

        -- Replay concurrente: serializado por el lock del movimiento original.
        SELECT @Existente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WITH (UPDLOCK,HOLDLOCK)
        WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=@Existente
                       AND (TipoMovimiento<>'REVERSION' OR ISNULL(IdMovimientoReversado,-1)<>@IdMovimientoFinanciero))
                THROW 53012, 'La clave de idempotencia ya fue usada para reversar otro movimiento.', 1;
            ROLLBACK TRANSACTION;
            SET @IdMovimientoReversion = @Existente;
            RETURN;
        END;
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
            IF @Existente IS NOT NULL
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=@Existente
                           AND (TipoMovimiento<>'REVERSION' OR ISNULL(IdMovimientoReversado,-1)<>@IdMovimientoFinanciero))
                    THROW 53012, 'La clave de idempotencia ya fue usada para reversar otro movimiento.', 1;
                SET @IdMovimientoReversion = @Existente; RETURN;
            END;
        END;
        THROW;
    END CATCH
END;
GO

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
            -- Replay secuencial: misma clave solo es valida con la misma apertura.
            IF EXISTS (SELECT 1 FROM dbo.SesionCaja WHERE IdSesionCaja=@IdExistente
                       AND (IdCaja<>@IdCaja OR IdUsuarioApertura<>@IdUsuario OR ImporteInicial<>@ImporteInicial))
                THROW 52008, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            SET @IdSesionCaja = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;
        IF NOT EXISTS (SELECT 1 FROM dbo.Caja WHERE IdCaja = @IdCaja AND Estado = 'ACTIVA')
            THROW 52005, 'La caja no existe o no esta activa.', 1;
        SELECT @IdCuenta = IdCuentaFinanciera FROM dbo.CuentaFinanciera WITH (UPDLOCK,HOLDLOCK) WHERE IdCaja=@IdCaja AND Tipo='EFECTIVO' AND Estado='ACTIVA';
        IF @IdCuenta IS NULL THROW 52007, 'La caja no tiene una cuenta financiera de efectivo activa.', 1;

        -- Replay concurrente: serializado por el lock de la cuenta de efectivo.
        SELECT @IdExistente = IdSesionCaja FROM dbo.SesionCaja WITH (UPDLOCK,HOLDLOCK) WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.SesionCaja WHERE IdSesionCaja=@IdExistente
                       AND (IdCaja<>@IdCaja OR IdUsuarioApertura<>@IdUsuario OR ImporteInicial<>@ImporteInicial))
                THROW 52008, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
            COMMIT TRANSACTION;
            SET @IdSesionCaja = @IdExistente;
            RETURN;
        END;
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
            IF @IdExistente IS NOT NULL
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.SesionCaja WHERE IdSesionCaja=@IdExistente
                           AND (IdCaja<>@IdCaja OR IdUsuarioApertura<>@IdUsuario OR ImporteInicial<>@ImporteInicial))
                    THROW 52008, 'La clave de idempotencia ya fue usada con un payload distinto.', 1;
                SET @IdSesionCaja=@IdExistente; RETURN;
            END
        END;
        THROW;
    END CATCH
END;
GO

GRANT EXECUTE ON OBJECT::dbo.SP_Caja_RegistrarPagoCompra TO [firme38_app];
GRANT EXECUTE ON OBJECT::dbo.SP_Caja_RegistrarPagoVenta TO [firme38_app];
GRANT EXECUTE ON OBJECT::dbo.SP_Caja_ReversarMovimiento TO [firme38_app];
GRANT EXECUTE ON OBJECT::dbo.SP_Caja_AbrirSesion TO [firme38_app];
GO

PRINT 'V10_2_10: idempotencia concurrente con replay aplicada en SIAM_TEST.';
GO