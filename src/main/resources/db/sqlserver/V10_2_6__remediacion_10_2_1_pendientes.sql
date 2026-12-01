/* ============================================================================
   FIRME38 - SUBETAPA 10.2.1
   V10_2_6 - Remediación pendiente (complementa V10_2_5) - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   - Auth/rol/usuario activo antes de idempotencia en SPs financieros restantes
   - Validación uniforme de IdSesionCaja cuando se informa
   - Manejo de colisión de idempotencia 2601/2627
   - Confirmar/Rechazar traspaso: idempotencia simétrica y auth antes
   - PagoCompra: sin vuelto en medios no efectivo, validación sesión informada
   - Reglas de sesión cerrada: no nuevos movimientos
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: V10_2_6 solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

/* Helper pattern: validar sesion informada */
-- (inline en cada SP para evitar dependencia de objetos nuevos)

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarMovimiento
    @IdCuentaFinanciera INT,
    @IdSesionCaja INT = NULL,
    @TipoMovimiento VARCHAR(30),
    @Signo SMALLINT,
    @Importe DECIMAL(14,2),
    @IdUsuario INT,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdMovimientoFinanciero BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @TipoCuenta VARCHAR(30), @EstadoCuenta VARCHAR(20), @IdCaja INT,
            @Saldo DECIMAL(14,2), @IdExistente BIGINT, @SesionEstado VARCHAR(20), @SesionCaja INT, @SesionDueno INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52300, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52301, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        SET @TipoMovimiento = UPPER(LTRIM(RTRIM(ISNULL(@TipoMovimiento, ''))));
        IF @TipoMovimiento NOT IN ('INGRESO','EGRESO','AJUSTE') THROW 52302, 'Tipo de movimiento manual invalido.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52303, 'El importe debe ser mayor a cero.', 1;
        IF @Signo NOT IN (-1, 1) THROW 52304, 'El signo debe ser 1 o -1.', 1;
        IF (@TipoMovimiento = 'INGRESO' AND @Signo <> 1) OR (@TipoMovimiento = 'EGRESO' AND @Signo <> -1)
            THROW 52305, 'El signo no corresponde al tipo de movimiento.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52306, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52307, 'Solo un Administrador puede registrar movimientos manuales.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoFinanciero = @IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @TipoCuenta=Tipo, @EstadoCuenta=Estado, @IdCaja=IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK) WHERE IdCuentaFinanciera=@IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52308, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52309, 'La cuenta financiera no esta activa.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja WHERE IdCaja=@IdCaja AND Estado='ABIERTA';
            IF @IdSesionCaja IS NULL THROW 52310, 'La cuenta de efectivo requiere una sesion de caja abierta.', 1;
        END;

        IF @IdSesionCaja IS NOT NULL
        BEGIN
            SELECT @SesionEstado=Estado, @SesionCaja=IdCaja, @SesionDueno=IdUsuarioApertura FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA' THROW 52311, 'La sesion de caja no existe o no esta abierta.', 1;
            IF @IdCaja IS NOT NULL AND @SesionCaja <> @IdCaja THROW 52312, 'La sesion de caja no corresponde a la cuenta/caja.', 1;
        END;

        IF @Signo = -1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
            FROM dbo.MovimientoFinanciero WHERE IdCuentaFinanciera=@IdCuentaFinanciera AND Estado='CONFIRMADO';
            IF @Saldo < @Importe THROW 52313, 'Saldo insuficiente en la cuenta financiera.', 1;
        END;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe, IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @IdSesionCaja, @TipoMovimiento, @Signo, @Importe, @IdUsuario, 'MANUAL', NULL, 'CONFIRMADO', @Observacion, @ClaveIdempotencia);
        SET @IdMovimientoFinanciero = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'MOVIMIENTO_MANUAL','MovimientoFinanciero',CAST(@IdMovimientoFinanciero AS VARCHAR(100)),'CREAR','OK',CONCAT(@TipoMovimiento,';Signo=',@Signo,';Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoFinanciero=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarRetiro
    @IdSesionCaja INT,
    @Importe DECIMAL(14,2),
    @IdUsuario INT,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdMovimientoFinanciero BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCaja INT, @IdCuenta INT, @Saldo DECIMAL(14,2), @IdExistente BIGINT, @Dueno INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52400, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52401, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52402, 'El importe del retiro debe ser mayor a cero.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52403, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52404, 'Solo un Administrador puede registrar retiros.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoFinanciero=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @Estado=s.Estado, @IdCaja=s.IdCaja, @Dueno=s.IdUsuarioApertura, @IdCuenta=cf.IdCuentaFinanciera
        FROM dbo.SesionCaja s WITH (UPDLOCK, HOLDLOCK)
        INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCaja=s.IdCaja AND cf.Tipo='EFECTIVO' AND cf.Estado='ACTIVA'
        WHERE s.IdSesionCaja=@IdSesionCaja;
        IF @Estado IS NULL THROW 52405, 'La sesion de caja no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52406, 'La sesion de caja no esta abierta.', 1;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoFinanciero WHERE IdSesionCaja=@IdSesionCaja AND IdCuentaFinanciera=@IdCuenta AND Estado='CONFIRMADO';
        IF @Saldo < @Importe THROW 52407, 'Saldo insuficiente en la sesion para el retiro.', 1;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe, IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES (@IdCuenta, @IdSesionCaja, 'RETIRO', -1, @Importe, @IdUsuario, 'RETIRO', NULL, 'CONFIRMADO', @Observacion, @ClaveIdempotencia);
        SET @IdMovimientoFinanciero = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'REGISTRAR_RETIRO','MovimientoFinanciero',CAST(@IdMovimientoFinanciero AS VARCHAR(100)),'CREAR','OK',CONCAT('Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdMovimientoFinanciero=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarGasto
    @IdCategoriaGasto INT,
    @Concepto VARCHAR(200),
    @Importe DECIMAL(14,2),
    @IdMedioPago INT,
    @IdCuentaFinanciera INT,
    @IdSesionCaja INT = NULL,
    @IdUsuario INT,
    @Comprobante VARCHAR(100) = NULL,
    @Observaciones VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdGasto INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @TipoCuenta VARCHAR(30), @EstadoCuenta VARCHAR(20), @IdCaja INT,
            @TipoMedio VARCHAR(30), @IdExistente INT, @Saldo DECIMAL(14,2),
            @SesionEstado VARCHAR(20), @SesionCaja INT, @SesionDueno INT;
    SET @Concepto = LTRIM(RTRIM(ISNULL(@Concepto, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52500, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52501, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Concepto = '' THROW 52502, 'El concepto del gasto es obligatorio.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52503, 'El importe del gasto debe ser mayor a cero.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52504, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52505, 'Solo Administrador o Vendedor pueden registrar gastos.', 1;

        SELECT @IdExistente = IdGasto FROM dbo.Gasto WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdGasto = @IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE IdCategoriaGasto=@IdCategoriaGasto AND Activo=1)
            THROW 52506, 'La categoria de gasto no existe o esta inactiva.', 1;
        SELECT @TipoMedio = TipoCuenta FROM dbo.MedioPago WHERE IdMedioPago=@IdMedioPago AND Activo=1;
        IF @TipoMedio IS NULL THROW 52507, 'El medio de pago no existe o esta inactivo.', 1;
        SELECT @TipoCuenta=Tipo, @EstadoCuenta=Estado, @IdCaja=IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK,HOLDLOCK) WHERE IdCuentaFinanciera=@IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52508, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52509, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta THROW 52510, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja WHERE IdCaja=@IdCaja AND Estado='ABIERTA';
            IF @IdSesionCaja IS NULL THROW 52511, 'La cuenta de efectivo requiere una sesion de caja abierta.', 1;
        END;

        IF @IdSesionCaja IS NOT NULL
        BEGIN
            SELECT @SesionEstado=Estado, @SesionCaja=IdCaja, @SesionDueno=IdUsuarioApertura FROM dbo.SesionCaja WHERE IdSesionCaja=@IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA' THROW 52512, 'La sesion de caja no esta abierta.', 1;
            IF @IdCaja IS NOT NULL AND @SesionCaja <> @IdCaja THROW 52513, 'La sesion no corresponde a la caja de la cuenta.', 1;
            IF @TipoCuenta='EFECTIVO' AND @Rol <> 'Administrador' AND @SesionDueno <> @IdUsuario
                THROW 52514, 'El gasto en efectivo debe registrarse sobre la propia sesion.', 1;
        END;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoFinanciero WHERE IdCuentaFinanciera=@IdCuentaFinanciera AND Estado='CONFIRMADO';
        IF @Saldo < @Importe THROW 52515, 'Saldo insuficiente para registrar el gasto.', 1;

        INSERT INTO dbo.Gasto (IdCategoriaGasto,Concepto,Importe,IdMedioPago,IdCuentaFinanciera,IdSesionCaja,IdUsuario,Comprobante,Observaciones,Estado,ClaveIdempotencia)
        VALUES (@IdCategoriaGasto,@Concepto,@Importe,@IdMedioPago,@IdCuentaFinanciera,@IdSesionCaja,@IdUsuario,@Comprobante,@Observaciones,'CONFIRMADO',@ClaveIdempotencia);
        SET @IdGasto = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia)
        VALUES (@IdCuentaFinanciera,@IdSesionCaja,'GASTO',-1,@Importe,@IdUsuario,'GASTO',@IdGasto,'CONFIRMADO',@Concepto,CONCAT(@ClaveIdempotencia,':MOV'));

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'REGISTRAR_GASTO','Gasto',CAST(@IdGasto AS VARCHAR(100)),'CREAR','OK',CONCAT(@Concepto,';Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdGasto FROM dbo.Gasto WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdGasto=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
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
        IF @IdExistente IS NOT NULL BEGIN SET @IdPagoCompra=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @EstadoCompra=Estado, @Total=Total FROM dbo.Compra WITH (UPDLOCK,HOLDLOCK) WHERE IdCompra=@IdCompra;
        IF @EstadoCompra IS NULL THROW 52705, 'La compra no existe.', 1;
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
            IF @IdExistente IS NOT NULL BEGIN SET @IdPagoCompra=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarArqueo
    @IdSesionCaja INT,
    @IdUsuario INT,
    @EfectivoContado DECIMAL(14,2),
    @Observacion VARCHAR(500) = NULL,
    @DetallesJson NVARCHAR(MAX) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdArqueo INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCaja INT, @IdCuenta INT,
            @Esperado DECIMAL(14,2), @Diferencia DECIMAL(14,2), @IdExistente INT,
            @TotalDetalle DECIMAL(14,2), @Dueno INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52800, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52801, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @EfectivoContado IS NULL OR @EfectivoContado < 0 THROW 52802, 'El efectivo contado es obligatorio y no puede ser negativo.', 1;

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52803, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52804, 'Solo Administrador o Vendedor pueden registrar arqueos.', 1;

        SELECT @IdExistente = IdArqueo FROM dbo.ArqueoCaja WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdArqueo=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @Estado=s.Estado, @IdCaja=s.IdCaja, @Dueno=s.IdUsuarioApertura
        FROM dbo.SesionCaja s WITH (UPDLOCK,HOLDLOCK) WHERE s.IdSesionCaja=@IdSesionCaja;
        IF @Estado IS NULL THROW 52805, 'La sesion de caja no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52806, 'La sesion de caja no esta abierta.', 1;
        IF @Rol <> 'Administrador' AND @Dueno <> @IdUsuario THROW 52807, 'El arqueo debe registrarse sobre la propia sesion.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE IdCaja=@IdCaja AND Tipo='EFECTIVO' AND Estado='ACTIVA';
        IF @IdCuenta IS NULL THROW 52808, 'La caja no tiene cuenta de efectivo activa.', 1;

        SELECT @Esperado = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoFinanciero
        WHERE IdSesionCaja=@IdSesionCaja AND IdCuentaFinanciera=@IdCuenta AND Estado='CONFIRMADO';
        SET @Diferencia = @EfectivoContado - @Esperado;

        INSERT INTO dbo.ArqueoCaja (IdSesionCaja,IdUsuario,EfectivoEsperado,EfectivoContado,Diferencia,Observacion,Estado,ClaveIdempotencia)
        VALUES (@IdSesionCaja,@IdUsuario,@Esperado,@EfectivoContado,@Diferencia,@Observacion,'CONFIRMADO',@ClaveIdempotencia);
        SET @IdArqueo = CAST(SCOPE_IDENTITY() AS INT);

        IF @DetallesJson IS NOT NULL AND LTRIM(RTRIM(@DetallesJson)) <> ''
        BEGIN
            IF ISJSON(@DetallesJson) = 0 THROW 52809, 'El detalle del arqueo no es un JSON valido.', 1;
            INSERT INTO dbo.ArqueoDetalle (IdArqueo, NroLinea, Denominacion, Cantidad, Tipo)
            SELECT @IdArqueo, ROW_NUMBER() OVER (ORDER BY (SELECT NULL)), j.denominacion, j.cantidad, j.tipo
            FROM OPENJSON(@DetallesJson) WITH (denominacion DECIMAL(12,2) '$.denominacion', cantidad INT '$.cantidad', tipo VARCHAR(10) '$.tipo') j;
            SELECT @TotalDetalle = ISNULL(SUM(Subtotal),0) FROM dbo.ArqueoDetalle WHERE IdArqueo=@IdArqueo;
            IF @TotalDetalle <> @EfectivoContado THROW 52810, 'La suma del detalle no coincide con el efectivo contado.', 1;
        END;

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'REGISTRAR_ARQUEO','ArqueoCaja',CAST(@IdArqueo AS VARCHAR(100)),'CREAR','OK',CONCAT('Esperado=',@Esperado,';Contado=',@EfectivoContado,';Diferencia=',@Diferencia),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdArqueo FROM dbo.ArqueoCaja WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdArqueo=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RegistrarTraspaso
    @IdCaja INT,
    @IdSesionOrigen INT,
    @IdUsuarioSaliente INT,
    @IdUsuarioEntrante INT,
    @Importe DECIMAL(14,2),
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdTraspasoCaja INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @RolSaliente VARCHAR(50), @RolEntrante VARCHAR(50), @Estado VARCHAR(20),
            @CajaSesion INT, @Dueno INT, @IdExistente INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52900, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80 THROW 52901, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52902, 'El importe del traspaso debe ser mayor a cero.', 1;
        IF @IdUsuarioSaliente = @IdUsuarioEntrante THROW 52903, 'El usuario saliente y el entrante deben ser distintos.', 1;

        -- Auth antes de idempotencia: el usuario saliente debe ser el operador autenticado/activo
        SELECT @RolSaliente = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuarioSaliente AND u.Activo=1;
        IF @RolSaliente IS NULL THROW 52904, 'El usuario saliente no existe o esta inactivo.', 1;
        IF @RolSaliente NOT IN ('Administrador','Vendedor') THROW 52906, 'El usuario saliente debe ser Administrador o Vendedor.', 1;

        SELECT @IdExistente = IdTraspasoCaja FROM dbo.TraspasoCaja WHERE ClaveIdempotencia=@ClaveIdempotencia;
        IF @IdExistente IS NOT NULL BEGIN SET @IdTraspasoCaja=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;

        SELECT @RolEntrante = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuarioEntrante AND u.Activo=1;
        IF @RolEntrante IS NULL THROW 52905, 'El usuario entrante no existe o esta inactivo.', 1;
        IF @RolEntrante NOT IN ('Administrador','Vendedor') THROW 52906, 'Ambos usuarios deben ser Administrador o Vendedor.', 1;

        SELECT @Estado=s.Estado, @CajaSesion=s.IdCaja, @Dueno=s.IdUsuarioApertura
        FROM dbo.SesionCaja s WITH (UPDLOCK,HOLDLOCK) WHERE s.IdSesionCaja=@IdSesionOrigen;
        IF @Estado IS NULL THROW 52907, 'La sesion de origen no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52908, 'La sesion de origen no esta abierta.', 1;
        IF @CajaSesion <> @IdCaja THROW 52909, 'La sesion de origen no corresponde a la caja indicada.', 1;
        IF @Dueno <> @IdUsuarioSaliente THROW 52910, 'El usuario saliente debe ser el titular de la sesion de origen.', 1;

        INSERT INTO dbo.TraspasoCaja (IdCaja,IdSesionOrigen,IdSesionDestino,IdUsuarioSaliente,IdUsuarioEntrante,Importe,Estado,ConfirmacionSaliente,ConfirmacionEntrante,FechaConfirmacionSaliente,FechaConfirmacionEntrante,Observacion,ClaveIdempotencia)
        VALUES (@IdCaja,@IdSesionOrigen,NULL,@IdUsuarioSaliente,@IdUsuarioEntrante,@Importe,'PENDIENTE',1,0,SYSDATETIME(),NULL,@Observacion,@ClaveIdempotencia);
        SET @IdTraspasoCaja = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuarioSaliente,'CREAR_TRASPASO','TraspasoCaja',CAST(@IdTraspasoCaja AS VARCHAR(100)),'CREAR','OK',CONCAT('Entrante=',@IdUsuarioEntrante,';Importe=',@Importe),@ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdTraspasoCaja FROM dbo.TraspasoCaja WHERE ClaveIdempotencia=@ClaveIdempotencia;
            IF @IdExistente IS NOT NULL BEGIN SET @IdTraspasoCaja=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_ConfirmarTraspaso
    @IdTraspasoCaja INT,
    @IdUsuario INT,
    @IdSesionDestino INT,
    @ClaveIdempotencia VARCHAR(100) = NULL,
    @IdMovimientoSalida BIGINT OUTPUT,
    @IdMovimientoEntrada BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Estado VARCHAR(20), @IdUsuarioEntrante INT, @IdSesionOrigen INT, @IdCajaOrigen INT,
            @Importe DECIMAL(14,2), @Clave VARCHAR(100), @CajaDestino INT, @DuenoDestino INT,
            @EstadoDestino VARCHAR(20), @CuentaOrigen INT, @CuentaDestino INT,
            @SaldoOrigen DECIMAL(14,2), @Grupo UNIQUEIDENTIFIER, @Rol VARCHAR(50), @ClaveConf VARCHAR(100);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52920, 'La clave de idempotencia de confirmacion es obligatoria.', 1;
        SET @ClaveConf = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveConf) > 80 THROW 52921, 'La clave de idempotencia no puede superar 80 caracteres.', 1;

        -- Auth antes de idempotencia
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52922, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52923, 'El usuario no tiene rol autorizado para confirmar traspasos.', 1;

        BEGIN TRANSACTION;

        SELECT @Estado=Estado, @IdUsuarioEntrante=IdUsuarioEntrante, @IdSesionOrigen=IdSesionOrigen,
               @IdCajaOrigen=IdCaja, @Importe=Importe, @Clave=ClaveIdempotencia
        FROM dbo.TraspasoCaja WITH (UPDLOCK,HOLDLOCK) WHERE IdTraspasoCaja=@IdTraspasoCaja;
        IF @Estado IS NULL THROW 52924, 'El traspaso no existe.', 1;
        IF @IdUsuario <> @IdUsuarioEntrante AND @Rol <> 'Administrador' THROW 52925, 'Solo el usuario entrante o un Administrador autorizado puede confirmar el traspaso.', 1;

        IF @Estado = 'CONFIRMADO'
        BEGIN
            SELECT @IdMovimientoSalida = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='TRASPASO' AND IdOrigen=@IdTraspasoCaja AND Signo=-1;
            SELECT @IdMovimientoEntrada = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='TRASPASO' AND IdOrigen=@IdTraspasoCaja AND Signo=1;
            COMMIT TRANSACTION;
            RETURN;
        END;

        IF @Estado <> 'PENDIENTE' THROW 52926, 'El traspaso no esta pendiente de confirmacion.', 1;

        SELECT @EstadoDestino=s.Estado, @CajaDestino=s.IdCaja, @DuenoDestino=s.IdUsuarioApertura
        FROM dbo.SesionCaja s WITH (UPDLOCK,HOLDLOCK) WHERE s.IdSesionCaja=@IdSesionDestino;
        IF @EstadoDestino IS NULL THROW 52927, 'La sesion de destino no existe.', 1;
        IF @EstadoDestino <> 'ABIERTA' THROW 52928, 'La sesion de destino no esta abierta.', 1;
        IF @DuenoDestino <> @IdUsuarioEntrante AND @Rol <> 'Administrador'
            THROW 52929, 'La sesion de destino debe pertenecer al usuario entrante.', 1;
        IF @CajaDestino = @IdCajaOrigen THROW 52930, 'El traspaso debe realizarse entre cajas distintas.', 1;

        SELECT @CuentaOrigen = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE IdCaja=@IdCajaOrigen AND Tipo='EFECTIVO' AND Estado='ACTIVA';
        SELECT @CuentaDestino = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE IdCaja=@CajaDestino AND Tipo='EFECTIVO' AND Estado='ACTIVA';
        IF @CuentaOrigen IS NULL THROW 52931, 'La caja de origen no tiene cuenta de efectivo activa.', 1;
        IF @CuentaDestino IS NULL THROW 52932, 'La caja de destino no tiene cuenta de efectivo activa.', 1;

        SELECT @SaldoOrigen = ISNULL(SUM(CASE WHEN Signo=1 THEN Importe ELSE -Importe END),0)
        FROM dbo.MovimientoFinanciero WHERE IdCuentaFinanciera=@CuentaOrigen AND Estado='CONFIRMADO';
        IF @SaldoOrigen < @Importe THROW 52933, 'Saldo insuficiente en la caja de origen.', 1;

        SET @Grupo = NEWID();
        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia,GrupoOperacion)
        VALUES (@CuentaOrigen,@IdSesionOrigen,'TRASPASO',-1,@Importe,@IdUsuario,'TRASPASO',@IdTraspasoCaja,'CONFIRMADO','Salida por traspaso',CONCAT(@Clave,':SAL'),@Grupo);
        SET @IdMovimientoSalida = CAST(SCOPE_IDENTITY() AS BIGINT);
        INSERT INTO dbo.MovimientoFinanciero (IdCuentaFinanciera,IdSesionCaja,TipoMovimiento,Signo,Importe,IdUsuario,Origen,IdOrigen,Estado,Observacion,ClaveIdempotencia,GrupoOperacion)
        VALUES (@CuentaDestino,@IdSesionDestino,'TRASPASO',1,@Importe,@IdUsuario,'TRASPASO',@IdTraspasoCaja,'CONFIRMADO','Entrada por traspaso',CONCAT(@Clave,':ENT'),@Grupo);
        SET @IdMovimientoEntrada = CAST(SCOPE_IDENTITY() AS BIGINT);

        UPDATE dbo.TraspasoCaja
        SET Estado='CONFIRMADO', IdSesionDestino=@IdSesionDestino, ConfirmacionEntrante=1, FechaConfirmacionEntrante=SYSDATETIME()
        WHERE IdTraspasoCaja=@IdTraspasoCaja AND Estado='PENDIENTE';

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'CONFIRMAR_TRASPASO','TraspasoCaja',CAST(@IdTraspasoCaja AS VARCHAR(100)),'CONFIRMAR','OK',CONCAT('SesionDestino=',@IdSesionDestino),@ClaveConf);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.TraspasoCaja WHERE IdTraspasoCaja=@IdTraspasoCaja AND Estado='CONFIRMADO')
            BEGIN
                SELECT @IdMovimientoSalida = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='TRASPASO' AND IdOrigen=@IdTraspasoCaja AND Signo=-1;
                SELECT @IdMovimientoEntrada = IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='TRASPASO' AND IdOrigen=@IdTraspasoCaja AND Signo=1;
                RETURN;
            END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RechazarTraspaso
    @IdTraspasoCaja INT,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Estado VARCHAR(20), @IdUsuarioEntrante INT, @Rol VARCHAR(50), @ClaveRech VARCHAR(100);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = '' THROW 52940, 'La clave de idempotencia de rechazo es obligatoria.', 1;
        SET @ClaveRech = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveRech) > 80 THROW 52941, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo,'')));

        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 52942, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor') THROW 52943, 'El usuario no tiene rol autorizado para rechazar traspasos.', 1;

        BEGIN TRANSACTION;

        SELECT @Estado=Estado, @IdUsuarioEntrante=IdUsuarioEntrante
        FROM dbo.TraspasoCaja WITH (UPDLOCK,HOLDLOCK) WHERE IdTraspasoCaja=@IdTraspasoCaja;
        IF @Estado IS NULL THROW 52944, 'El traspaso no existe.', 1;
        IF @IdUsuario <> @IdUsuarioEntrante AND @Rol <> 'Administrador' THROW 52945, 'Solo el usuario entrante o un Administrador autorizado puede rechazar el traspaso.', 1;

        IF @Estado IN ('RECHAZADO','ANULADO')
        BEGIN
            COMMIT TRANSACTION;
            RETURN;
        END;
        IF @Estado <> 'PENDIENTE' THROW 52946, 'El traspaso no esta pendiente.', 1;

        UPDATE dbo.TraspasoCaja
        SET Estado='RECHAZADO', Observacion = LEFT(CONCAT(ISNULL(Observacion,''), CASE WHEN @Motivo='' THEN '' ELSE CONCAT(' | RECHAZO: ',@Motivo) END),500)
        WHERE IdTraspasoCaja=@IdTraspasoCaja AND Estado='PENDIENTE';

        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle,ClaveIdempotencia)
        VALUES (@IdUsuario,'RECHAZAR_TRASPASO','TraspasoCaja',CAST(@IdTraspasoCaja AS VARCHAR(100)),'RECHAZAR','OK',@Motivo,@ClaveRech);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            IF EXISTS (SELECT 1 FROM dbo.TraspasoCaja WHERE IdTraspasoCaja=@IdTraspasoCaja AND Estado IN ('RECHAZADO','ANULADO')) RETURN;
        END;
        THROW;
    END CATCH
END;
GO

/* CrearCaja / CrearCuentaFinanciera: auth antes de idempotencia */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_CrearCaja
    @Nombre VARCHAR(50),
    @Descripcion VARCHAR(200) = NULL,
    @IdUsuario INT,
    @IdCaja INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @IdExistente INT;
    SET @Nombre = LTRIM(RTRIM(ISNULL(@Nombre,'')));
    BEGIN TRY
        IF @Nombre = '' THROW 54000, 'El nombre de la caja es obligatorio.', 1;
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 54001, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54002, 'Solo un Administrador puede crear cajas.', 1;

        SELECT @IdExistente = IdCaja FROM dbo.Caja WHERE Nombre=@Nombre;
        IF @IdExistente IS NOT NULL BEGIN SET @IdCaja=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;
        INSERT INTO dbo.Caja (Nombre, Descripcion, Estado) VALUES (@Nombre, @Descripcion, 'ACTIVA');
        SET @IdCaja = CAST(SCOPE_IDENTITY() AS INT);
        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle)
        VALUES (@IdUsuario,'CREAR_CAJA','Caja',CAST(@IdCaja AS VARCHAR(100)),'CREAR','OK',@Nombre);
        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdCaja FROM dbo.Caja WHERE Nombre=@Nombre;
            IF @IdExistente IS NOT NULL BEGIN SET @IdCaja=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_CrearCuentaFinanciera
    @Nombre VARCHAR(80),
    @Tipo VARCHAR(30),
    @Entidad VARCHAR(80) = NULL,
    @IdUsuario INT,
    @IdCuentaFinanciera INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Rol VARCHAR(50), @IdExistente INT;
    SET @Nombre = LTRIM(RTRIM(ISNULL(@Nombre,'')));
    SET @Tipo = UPPER(LTRIM(RTRIM(ISNULL(@Tipo,''))));
    BEGIN TRY
        IF @Nombre = '' THROW 54010, 'El nombre de la cuenta es obligatorio.', 1;
        IF @Tipo NOT IN ('EFECTIVO','BANCO','BILLETERA','TARJETA_PENDIENTE','TARJETA_ACREDITADA','OTRA') THROW 54011, 'Tipo de cuenta invalido.', 1;
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 54012, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54013, 'Solo un Administrador puede crear cuentas financieras.', 1;

        SELECT @IdExistente = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE Nombre=@Nombre AND Tipo=@Tipo;
        IF @IdExistente IS NOT NULL BEGIN SET @IdCuentaFinanciera=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;
        INSERT INTO dbo.CuentaFinanciera (Nombre,Tipo,Entidad,Moneda,Estado)
        VALUES (@Nombre,@Tipo,@Entidad,'ARS','ACTIVA');
        SET @IdCuentaFinanciera = CAST(SCOPE_IDENTITY() AS INT);
        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle)
        VALUES (@IdUsuario,'CREAR_CUENTA_FINANCIERA','CuentaFinanciera',CAST(@IdCuentaFinanciera AS VARCHAR(100)),'CREAR','OK',CONCAT(@Nombre,';',@Tipo));
        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        IF ERROR_NUMBER() IN (2601,2627)
        BEGIN
            SELECT @IdExistente = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE Nombre=@Nombre AND Tipo=@Tipo;
            IF @IdExistente IS NOT NULL BEGIN SET @IdCuentaFinanciera=@IdExistente; RETURN; END;
        END;
        THROW;
    END CATCH
END;
GO

PRINT 'V10_2_6: remediacion 10.2.1 pendientes aplicada en SIAM_TEST.';
GO
