/* ============================================================================
   FIRME38 - SUBETAPA 10.2
   Procedimientos financieros de Caja y Balance - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Todos los procedimientos usan EXECUTE AS OWNER porque el usuario de la
   aplicacion (firme38_app) tiene denegado el DML directo. La aplicacion solo
   recibe EXECUTE sobre estos objetos y SELECT sobre las tablas nuevas.
   ----------------------------------------------------------------------------
   Reglas implementadas:
   - Una sesion abierta por caja fisica.
   - Cierre solo de la propia sesion (Administrador puede supervisar).
   - Retiros, movimientos manuales, pagos de compra y reversas: solo Admin.
   - Cobros de venta, gastos, arqueos y traspasos: Admin o Vendedor.
   - Cobros no superan el pendiente; pagos de compra no superan el pendiente.
   - Pagar una compra no registra otro gasto de mercaderia.
   - Movimientos confirmados inmutables; correccion por reversion.
   - Idempotencia obligatoria en toda operacion financiera.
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

/* ============================================================================
   1. CREACION DE CAJA Y CUENTAS (Administrador)
   ============================================================================ */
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

    DECLARE @Rol VARCHAR(50);
    SET @Nombre = LTRIM(RTRIM(ISNULL(@Nombre, '')));

    BEGIN TRY
        IF @Nombre = '' THROW 52200, 'El nombre de la caja es obligatorio.', 1;
        IF LEN(@Nombre) > 50 THROW 52201, 'El nombre de la caja no puede superar 50 caracteres.', 1;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52202, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52203, 'Solo un Administrador puede crear cajas.', 1;

        SELECT @IdCaja = IdCaja FROM dbo.Caja WHERE Nombre = @Nombre;
        IF @IdCaja IS NOT NULL
        BEGIN
            COMMIT TRANSACTION;
            RETURN;
        END;

        INSERT INTO dbo.Caja (Nombre, Descripcion, Estado, UsuarioCreacion)
        VALUES (@Nombre, @Descripcion, 'ACTIVA', @IdUsuario);

        SET @IdCaja = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.CuentaFinanciera
            (Nombre, Tipo, IdCaja, Entidad, Moneda, Estado, UsuarioCreacion, Observaciones)
        VALUES
            (CONCAT(@Nombre, ' - Efectivo'), 'EFECTIVO', @IdCaja, NULL, 'ARS', 'ACTIVA', @IdUsuario,
             'Cuenta de efectivo creada junto con la caja.');

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'CREAR_CAJA', 'Caja', CAST(@IdCaja AS VARCHAR(100)), 'CREAR', 'OK', @Nombre);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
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

    DECLARE @Rol VARCHAR(50);
    SET @Nombre = LTRIM(RTRIM(ISNULL(@Nombre, '')));
    SET @Tipo = UPPER(LTRIM(RTRIM(ISNULL(@Tipo, ''))));

    BEGIN TRY
        IF @Nombre = '' THROW 52210, 'El nombre de la cuenta es obligatorio.', 1;
        IF @Tipo NOT IN ('BANCO','BILLETERA','TARJETA_PENDIENTE','TARJETA_ACREDITADA')
            THROW 52211, 'Tipo de cuenta invalido para alta manual.', 1;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52212, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52213, 'Solo un Administrador puede crear cuentas financieras.', 1;

        SELECT @IdCuentaFinanciera = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera WHERE Nombre = @Nombre;

        IF @IdCuentaFinanciera IS NOT NULL
        BEGIN
            COMMIT TRANSACTION;
            RETURN;
        END;

        INSERT INTO dbo.CuentaFinanciera
            (Nombre, Tipo, IdCaja, Entidad, Moneda, Estado, UsuarioCreacion, Observaciones)
        VALUES
            (@Nombre, @Tipo, NULL, @Entidad, 'ARS', 'ACTIVA', @IdUsuario, NULL);

        SET @IdCuentaFinanciera = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'CREAR_CUENTA_FINANCIERA', 'CuentaFinanciera',
             CAST(@IdCuentaFinanciera AS VARCHAR(100)), 'CREAR', 'OK', CONCAT(@Tipo, ':', @Nombre));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   2. APERTURA Y CIERRE DE SESION
   ============================================================================ */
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

    DECLARE @Rol VARCHAR(50), @IdCuenta INT, @IdExistente INT, @Lock INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52001, 'La clave de idempotencia no puede superar 80 caracteres.', 1;

        SET @ImporteInicial = ISNULL(@ImporteInicial, 0);
        IF @ImporteInicial < 0
            THROW 52002, 'El importe inicial no puede ser negativo.', 1;

        SELECT @IdExistente = IdSesionCaja
        FROM dbo.SesionCaja
        WHERE ClaveIdempotencia = @ClaveIdempotencia;

        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdSesionCaja = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52003, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 52004, 'Solo Administrador o Vendedor pueden abrir una sesion de caja.', 1;

        IF NOT EXISTS (SELECT 1 FROM dbo.Caja WHERE IdCaja = @IdCaja AND Estado = 'ACTIVA')
            THROW 52005, 'La caja no existe o no esta activa.', 1;

        SELECT @Lock = IdCaja FROM dbo.Caja WITH (UPDLOCK, HOLDLOCK) WHERE IdCaja = @IdCaja;

        IF EXISTS (SELECT 1 FROM dbo.SesionCaja WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA')
            THROW 52006, 'La caja ya tiene una sesion abierta.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera
        WHERE IdCaja = @IdCaja AND Tipo = 'EFECTIVO' AND Estado = 'ACTIVA';

        IF @IdCuenta IS NULL
            THROW 52007, 'La caja no tiene una cuenta financiera de efectivo activa.', 1;

        INSERT INTO dbo.SesionCaja
            (IdCaja, IdUsuarioApertura, ImporteInicial, Estado, Observaciones, ClaveIdempotencia)
        VALUES
            (@IdCaja, @IdUsuario, @ImporteInicial, 'ABIERTA', @Observaciones, @ClaveIdempotencia);

        SET @IdSesionCaja = CAST(SCOPE_IDENTITY() AS INT);

        IF @ImporteInicial > 0
        BEGIN
            INSERT INTO dbo.MovimientoFinanciero
                (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
                 IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
            VALUES
                (@IdCuenta, @IdSesionCaja, 'APERTURA', 1, @ImporteInicial,
                 @IdUsuario, 'APERTURA', @IdSesionCaja, 'CONFIRMADO', @Observaciones,
                 CONCAT(@ClaveIdempotencia, ':APERTURA'));
        END;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ABRIR_SESION', 'SesionCaja', CAST(@IdSesionCaja AS VARCHAR(100)),
             'CREAR', 'OK', NULL, @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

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

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdUsuarioApertura INT, @IdCuenta INT,
            @ClaveCierre VARCHAR(100), @IdCaja INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52100, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52101, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @ImporteContado IS NULL OR @ImporteContado < 0
            THROW 52102, 'El importe contado es obligatorio y no puede ser negativo.', 1;

        BEGIN TRANSACTION;

        SELECT @Estado = s.Estado, @IdUsuarioApertura = s.IdUsuarioApertura, @IdCaja = s.IdCaja,
               @IdCuenta = cf.IdCuentaFinanciera, @ClaveCierre = s.ClaveIdempotenciaCierre
        FROM dbo.SesionCaja s WITH (UPDLOCK, HOLDLOCK)
        LEFT JOIN dbo.CuentaFinanciera cf
               ON cf.IdCaja = s.IdCaja AND cf.Tipo = 'EFECTIVO' AND cf.Estado = 'ACTIVA'
        WHERE s.IdSesionCaja = @IdSesionCaja;

        IF @Estado IS NULL THROW 52103, 'La sesion de caja no existe.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52104, 'El usuario no existe o esta inactivo.', 1;

        IF @Estado = 'CERRADA'
        BEGIN
            IF @ClaveCierre = @ClaveIdempotencia
            BEGIN
                SELECT @ImporteEsperado = ImporteEsperado, @Diferencia = Diferencia
                FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
                COMMIT TRANSACTION;
                RETURN;
            END;
            THROW 52105, 'La sesion ya se encuentra cerrada.', 1;
        END;

        IF @Rol <> 'Administrador' AND @IdUsuarioApertura <> @IdUsuario
            THROW 52106, 'Solo el usuario que abrio la sesion o un Administrador puede cerrarla.', 1;

        IF @IdCuenta IS NULL
            THROW 52107, 'La caja no tiene una cuenta de efectivo activa.', 1;

        SELECT @ImporteEsperado = ISNULL(SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE -m.Importe END), 0)
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdSesionCaja = @IdSesionCaja
          AND m.IdCuentaFinanciera = @IdCuenta
          AND m.Estado = 'CONFIRMADO';

        SET @Diferencia = @ImporteContado - @ImporteEsperado;

        IF @Diferencia <> 0
        BEGIN
            INSERT INTO dbo.MovimientoFinanciero
                (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
                 IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
            VALUES
                (@IdCuenta, @IdSesionCaja, 'AJUSTE',
                 CASE WHEN @Diferencia > 0 THEN 1 ELSE -1 END,
                 ABS(@Diferencia), @IdUsuario, 'CIERRE', @IdSesionCaja, 'CONFIRMADO',
                 'Ajuste por diferencia de cierre', CONCAT(@ClaveIdempotencia, ':AJUSTE'));
        END;

        UPDATE dbo.SesionCaja
        SET Estado = 'CERRADA',
            FechaCierre = SYSDATETIME(),
            IdUsuarioCierre = @IdUsuario,
            ImporteEsperado = @ImporteEsperado,
            ImporteContado = @ImporteContado,
            Diferencia = @Diferencia,
            Observaciones = COALESCE(@Observaciones, Observaciones),
            ClaveIdempotenciaCierre = @ClaveIdempotencia
        WHERE IdSesionCaja = @IdSesionCaja;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CERRAR_SESION', 'SesionCaja', CAST(@IdSesionCaja AS VARCHAR(100)),
             'CERRAR', 'OK', CONCAT('Esperado=', @ImporteEsperado, ';Contado=', @ImporteContado,
                                     ';Diferencia=', @Diferencia), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   3. MOVIMIENTOS MANUALES, RETIROS Y GASTOS
   ============================================================================ */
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
            @Saldo DECIMAL(14,2), @IdExistente BIGINT, @SesionEstado VARCHAR(20), @SesionCaja INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52300, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52301, 'La clave de idempotencia no puede superar 80 caracteres.', 1;

        SET @TipoMovimiento = UPPER(LTRIM(RTRIM(ISNULL(@TipoMovimiento, ''))));
        IF @TipoMovimiento NOT IN ('INGRESO','EGRESO','AJUSTE')
            THROW 52302, 'Tipo de movimiento manual invalido.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 52303, 'El importe debe ser mayor a cero.', 1;
        IF @Signo NOT IN (-1, 1)
            THROW 52304, 'El signo debe ser 1 o -1.', 1;
        IF (@TipoMovimiento = 'INGRESO' AND @Signo <> 1)
            OR (@TipoMovimiento = 'EGRESO' AND @Signo <> -1)
            THROW 52305, 'El signo no corresponde al tipo de movimiento.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero
        FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdMovimientoFinanciero = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52306, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 52307, 'Solo un Administrador puede registrar movimientos manuales.', 1;

        SELECT @TipoCuenta = Tipo, @EstadoCuenta = Estado, @IdCaja = IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;

        IF @TipoCuenta IS NULL THROW 52308, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52309, 'La cuenta financiera no esta activa.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja
                FROM dbo.SesionCaja WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA';
            IF @IdSesionCaja IS NULL
                THROW 52310, 'La cuenta de efectivo requiere una sesion de caja abierta.', 1;

            SELECT @SesionEstado = Estado, @SesionCaja = IdCaja
            FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA'
                THROW 52311, 'La sesion de caja no existe o no esta abierta.', 1;
            IF @SesionCaja <> @IdCaja
                THROW 52312, 'La sesion de caja no corresponde a la cuenta de efectivo.', 1;
        END;

        IF @Signo = -1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
            FROM dbo.MovimientoFinanciero
            WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO';
            IF @Saldo < @Importe
                THROW 52313, 'Saldo insuficiente en la cuenta financiera.', 1;
        END;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @IdSesionCaja, @TipoMovimiento, @Signo, @Importe,
             @IdUsuario, 'MANUAL', NULL, 'CONFIRMADO', @Observacion, @ClaveIdempotencia);

        SET @IdMovimientoFinanciero = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'MOVIMIENTO_MANUAL', 'MovimientoFinanciero',
             CAST(@IdMovimientoFinanciero AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT(@TipoMovimiento, ';Signo=', @Signo, ';Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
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

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCaja INT, @IdCuenta INT,
            @Saldo DECIMAL(14,2), @IdExistente BIGINT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52400, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52401, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 52402, 'El importe del retiro debe ser mayor a cero.', 1;

        SELECT @IdExistente = IdMovimientoFinanciero
        FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdMovimientoFinanciero = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52403, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52404, 'Solo un Administrador puede registrar retiros.', 1;

        SELECT @Estado = Estado, @IdCaja = IdCaja
        FROM dbo.SesionCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdSesionCaja = @IdSesionCaja;

        IF @Estado IS NULL THROW 52405, 'La sesion de caja no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52406, 'La sesion de caja no esta abierta.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera
        WHERE IdCaja = @IdCaja AND Tipo = 'EFECTIVO' AND Estado = 'ACTIVA';
        IF @IdCuenta IS NULL THROW 52407, 'La caja no tiene cuenta de efectivo activa.', 1;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO';

        IF @Saldo < @Importe THROW 52408, 'Saldo insuficiente para el retiro.', 1;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuenta, @IdSesionCaja, 'RETIRO', -1, @Importe,
             @IdUsuario, 'RETIRO', NULL, 'CONFIRMADO', @Observacion, @ClaveIdempotencia);

        SET @IdMovimientoFinanciero = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REGISTRAR_RETIRO', 'MovimientoFinanciero',
             CAST(@IdMovimientoFinanciero AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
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
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52500, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52501, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Concepto = '' THROW 52502, 'El concepto del gasto es obligatorio.', 1;
        IF @Importe IS NULL OR @Importe <= 0 THROW 52503, 'El importe del gasto debe ser mayor a cero.', 1;

        SELECT @IdExistente = IdGasto FROM dbo.Gasto WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdGasto = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52504, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 52505, 'Solo Administrador o Vendedor pueden registrar gastos.', 1;

        IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE IdCategoriaGasto = @IdCategoriaGasto AND Activo = 1)
            THROW 52506, 'La categoria de gasto no existe o esta inactiva.', 1;

        SELECT @TipoMedio = TipoCuenta
        FROM dbo.MedioPago WHERE IdMedioPago = @IdMedioPago AND Activo = 1;
        IF @TipoMedio IS NULL THROW 52507, 'El medio de pago no existe o esta inactivo.', 1;

        SELECT @TipoCuenta = Tipo, @EstadoCuenta = Estado, @IdCaja = IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52508, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52509, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta
            THROW 52510, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja
                WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA';
            IF @IdSesionCaja IS NULL
                THROW 52511, 'La cuenta de efectivo requiere una sesion de caja abierta.', 1;

            SELECT @SesionEstado = Estado, @SesionCaja = IdCaja, @SesionDueno = IdUsuarioApertura
            FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA'
                THROW 52512, 'La sesion de caja no esta abierta.', 1;
            IF @SesionCaja <> @IdCaja
                THROW 52513, 'La sesion no corresponde a la caja de la cuenta.', 1;
            IF @Rol <> 'Administrador' AND @SesionDueno <> @IdUsuario
                THROW 52514, 'El gasto en efectivo debe registrarse sobre la propia sesion.', 1;
        END;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO';
        IF @Saldo < @Importe THROW 52515, 'Saldo insuficiente para registrar el gasto.', 1;

        INSERT INTO dbo.Gasto
            (IdCategoriaGasto, Concepto, Importe, IdMedioPago, IdCuentaFinanciera, IdSesionCaja,
             IdUsuario, Comprobante, Observaciones, Estado, ClaveIdempotencia)
        VALUES
            (@IdCategoriaGasto, @Concepto, @Importe, @IdMedioPago, @IdCuentaFinanciera, @IdSesionCaja,
             @IdUsuario, @Comprobante, @Observaciones, 'CONFIRMADO', @ClaveIdempotencia);

        SET @IdGasto = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @IdSesionCaja, 'GASTO', -1, @Importe,
             @IdUsuario, 'GASTO', @IdGasto, 'CONFIRMADO', @Concepto,
             CONCAT(@ClaveIdempotencia, ':MOV'));

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REGISTRAR_GASTO', 'Gasto', CAST(@IdGasto AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT(@Concepto, ';Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   4. COBROS DE VENTA Y PAGOS DE COMPRA
   ============================================================================ */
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
            @SesionEstado VARCHAR(20), @SesionCaja INT, @SesionDueno INT, @SaldoCuenta DECIMAL(14,2),
            @SaldoCliente DECIMAL(14,2), @AplicarCuenta DECIMAL(14,2);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52600, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52601, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @ImporteAplicado IS NULL OR @ImporteAplicado <= 0
            THROW 52602, 'El importe aplicado debe ser mayor a cero.', 1;
        IF @ImporteRecibido IS NULL OR @ImporteRecibido < @ImporteAplicado
            THROW 52603, 'El importe recibido no puede ser menor al importe aplicado.', 1;

        SET @Vuelto = @ImporteRecibido - @ImporteAplicado;

        SELECT @IdExistente = IdPagoVenta FROM dbo.PagoVenta WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdPagoVenta = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52604, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 52605, 'Solo Administrador o Vendedor pueden registrar cobros.', 1;

        SELECT @EstadoVenta = Estado, @Total = Total
        FROM dbo.Venta WITH (UPDLOCK, HOLDLOCK)
        WHERE IdVenta = @IdVenta;

        IF @EstadoVenta IS NULL THROW 52606, 'La venta no existe.', 1;
        IF @EstadoVenta <> 'CONFIRMADA'
            THROW 52607, 'Solo se pueden cobrar ventas confirmadas.', 1;

        SELECT @Pagado = ISNULL(SUM(ImporteAplicado), 0)
        FROM dbo.PagoVenta
        WHERE IdVenta = @IdVenta AND Estado = 'CONFIRMADO';

        SET @Pendiente = @Total - @Pagado;
        IF @Pendiente <= 0 THROW 52608, 'La venta ya se encuentra totalmente cobrada.', 1;
        IF @ImporteAplicado > @Pendiente
            THROW 52609, 'El importe aplicado supera el saldo pendiente de la venta.', 1;

        SELECT @TipoMedio = TipoCuenta
        FROM dbo.MedioPago WHERE IdMedioPago = @IdMedioPago AND Activo = 1;
        IF @TipoMedio IS NULL THROW 52610, 'El medio de pago no existe o esta inactivo.', 1;

        SELECT @TipoCuenta = Tipo, @EstadoCuenta = Estado, @IdCaja = IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52611, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52612, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta
            THROW 52613, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja
                WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA';
            IF @IdSesionCaja IS NULL
                THROW 52614, 'El cobro en efectivo requiere una sesion de caja abierta.', 1;

            SELECT @SesionEstado = Estado, @SesionCaja = IdCaja, @SesionDueno = IdUsuarioApertura
            FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA'
                THROW 52615, 'La sesion de caja no esta abierta.', 1;
            IF @SesionCaja <> @IdCaja
                THROW 52616, 'La sesion no corresponde a la caja de la cuenta.', 1;
            IF @Rol <> 'Administrador' AND @SesionDueno <> @IdUsuario
                THROW 52617, 'El cobro en efectivo debe registrarse sobre la propia sesion.', 1;
        END;

        SELECT @SaldoCuenta = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO';

        INSERT INTO dbo.PagoVenta
            (IdVenta, IdMedioPago, IdCuentaFinanciera, IdSesionCaja, ImporteAplicado,
             ImporteRecibido, Vuelto, IdUsuario, Estado, ClaveIdempotencia, Observacion)
        VALUES
            (@IdVenta, @IdMedioPago, @IdCuentaFinanciera, @IdSesionCaja, @ImporteAplicado,
             @ImporteRecibido, @Vuelto, @IdUsuario, 'CONFIRMADO', @ClaveIdempotencia, @Observacion);

        SET @IdPagoVenta = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @IdSesionCaja, 'COBRO_VENTA', 1, @ImporteAplicado,
             @IdUsuario, 'COBRO_VENTA', @IdPagoVenta, 'CONFIRMADO', @Observacion,
             CONCAT(@ClaveIdempotencia, ':MOV'));

        -- Si la venta tenia deuda registrada en cuenta corriente, imputar el cobro.
        SELECT @SaldoCliente = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoCuentaCliente
        WHERE IdVenta = @IdVenta AND Estado = 'CONFIRMADO';

        IF @SaldoCliente > 0
        BEGIN
            SET @AplicarCuenta = CASE WHEN @ImporteAplicado > @SaldoCliente THEN @SaldoCliente ELSE @ImporteAplicado END;
            INSERT INTO dbo.MovimientoCuentaCliente
                (IdCliente, IdVenta, Tipo, Signo, Importe, IdUsuario, IdPagoVenta,
                 Estado, ClaveIdempotencia, Observacion)
            SELECT v.IdCliente, @IdVenta, 'PAGO', -1, @AplicarCuenta, @IdUsuario, @IdPagoVenta,
                   'CONFIRMADO', CONCAT(@ClaveIdempotencia, ':CUENTA'), @Observacion
            FROM dbo.Venta v WHERE v.IdVenta = @IdVenta AND v.IdCliente IS NOT NULL;
        END;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'COBRAR_VENTA', 'PagoVenta', CAST(@IdPagoVenta AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Venta=', @IdVenta, ';Aplicado=', @ImporteAplicado, ';Vuelto=', @Vuelto),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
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
            @SesionEstado VARCHAR(20), @SesionCaja INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52700, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52701, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 52702, 'El importe del pago debe ser mayor a cero.', 1;

        SELECT @IdExistente = IdPagoCompra FROM dbo.PagoCompra WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdPagoCompra = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52703, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 52704, 'Solo un Administrador puede registrar pagos de compra.', 1;

        SELECT @EstadoCompra = Estado, @Total = Total
        FROM dbo.Compra WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCompra = @IdCompra;

        IF @EstadoCompra IS NULL THROW 52705, 'La compra no existe.', 1;
        IF @EstadoCompra = 'ANULADA' THROW 52706, 'No se puede pagar una compra anulada.', 1;

        SELECT @Pagado = ISNULL(SUM(Importe), 0)
        FROM dbo.PagoCompra
        WHERE IdCompra = @IdCompra AND Estado = 'CONFIRMADO';

        SET @Pendiente = @Total - @Pagado;
        IF @Pendiente <= 0 THROW 52707, 'La compra ya se encuentra totalmente pagada.', 1;
        IF @Importe > @Pendiente
            THROW 52708, 'El importe del pago supera el saldo pendiente de la compra.', 1;

        SELECT @TipoMedio = TipoCuenta
        FROM dbo.MedioPago WHERE IdMedioPago = @IdMedioPago AND Activo = 1;
        IF @TipoMedio IS NULL THROW 52709, 'El medio de pago no existe o esta inactivo.', 1;

        SELECT @TipoCuenta = Tipo, @EstadoCuenta = Estado, @IdCaja = IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 52710, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 52711, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta
            THROW 52712, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja
                WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA';
            IF @IdSesionCaja IS NULL
                THROW 52713, 'El pago en efectivo requiere una sesion de caja abierta.', 1;

            SELECT @SesionEstado = Estado, @SesionCaja = IdCaja
            FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA'
                THROW 52714, 'La sesion de caja no esta abierta.', 1;
            IF @SesionCaja <> @IdCaja
                THROW 52715, 'La sesion no corresponde a la caja de la cuenta.', 1;
        END;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO';
        IF @Saldo < @Importe THROW 52716, 'Saldo insuficiente para pagar la compra.', 1;

        INSERT INTO dbo.PagoCompra
            (IdCompra, IdMedioPago, IdCuentaFinanciera, IdSesionCaja, Importe,
             IdUsuario, Estado, ClaveIdempotencia, Observacion)
        VALUES
            (@IdCompra, @IdMedioPago, @IdCuentaFinanciera, @IdSesionCaja, @Importe,
             @IdUsuario, 'CONFIRMADO', @ClaveIdempotencia, @Observacion);

        SET @IdPagoCompra = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @IdSesionCaja, 'PAGO_COMPRA', -1, @Importe,
             @IdUsuario, 'PAGO_COMPRA', @IdPagoCompra, 'CONFIRMADO', @Observacion,
             CONCAT(@ClaveIdempotencia, ':MOV'));

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'PAGAR_COMPRA', 'PagoCompra', CAST(@IdPagoCompra AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Compra=', @IdCompra, ';Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   5. ARQUEO DE CAJA
   ============================================================================ */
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
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52800, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52801, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @EfectivoContado IS NULL OR @EfectivoContado < 0
            THROW 52802, 'El efectivo contado es obligatorio y no puede ser negativo.', 1;

        SELECT @IdExistente = IdArqueo FROM dbo.ArqueoCaja WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdArqueo = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 52803, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 52804, 'Solo Administrador o Vendedor pueden registrar arqueos.', 1;

        SELECT @Estado = Estado, @IdCaja = IdCaja, @Dueno = IdUsuarioApertura
        FROM dbo.SesionCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdSesionCaja = @IdSesionCaja;

        IF @Estado IS NULL THROW 52805, 'La sesion de caja no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52806, 'La sesion de caja no esta abierta.', 1;
        IF @Rol <> 'Administrador' AND @Dueno <> @IdUsuario
            THROW 52807, 'El arqueo debe registrarse sobre la propia sesion.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera
        WHERE IdCaja = @IdCaja AND Tipo = 'EFECTIVO' AND Estado = 'ACTIVA';
        IF @IdCuenta IS NULL THROW 52808, 'La caja no tiene cuenta de efectivo activa.', 1;

        SELECT @Esperado = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdSesionCaja = @IdSesionCaja
          AND IdCuentaFinanciera = @IdCuenta
          AND Estado = 'CONFIRMADO';

        SET @Diferencia = @EfectivoContado - @Esperado;

        INSERT INTO dbo.ArqueoCaja
            (IdSesionCaja, IdUsuario, EfectivoEsperado, EfectivoContado, Diferencia,
             Observacion, Estado, ClaveIdempotencia)
        VALUES
            (@IdSesionCaja, @IdUsuario, @Esperado, @EfectivoContado, @Diferencia,
             @Observacion, 'CONFIRMADO', @ClaveIdempotencia);

        SET @IdArqueo = CAST(SCOPE_IDENTITY() AS INT);

        IF @DetallesJson IS NOT NULL AND LTRIM(RTRIM(@DetallesJson)) <> ''
        BEGIN
            IF ISJSON(@DetallesJson) = 0
                THROW 52809, 'El detalle del arqueo no es un JSON valido.', 1;

            INSERT INTO dbo.ArqueoDetalle (IdArqueo, NroLinea, Denominacion, Cantidad, Tipo)
            SELECT @IdArqueo,
                   ROW_NUMBER() OVER (ORDER BY (SELECT NULL)),
                   j.denominacion, j.cantidad, j.tipo
            FROM OPENJSON(@DetallesJson)
                 WITH (
                     denominacion DECIMAL(12,2) '$.denominacion',
                     cantidad INT '$.cantidad',
                     tipo VARCHAR(10) '$.tipo'
                 ) j;

            SELECT @TotalDetalle = ISNULL(SUM(Subtotal), 0)
            FROM dbo.ArqueoDetalle WHERE IdArqueo = @IdArqueo;

            IF @TotalDetalle <> @EfectivoContado
                THROW 52810, 'La suma del detalle no coincide con el efectivo contado.', 1;
        END;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REGISTRAR_ARQUEO', 'ArqueoCaja', CAST(@IdArqueo AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Esperado=', @Esperado, ';Contado=', @EfectivoContado, ';Diferencia=', @Diferencia),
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
   6. TRASPASO ENTRE CAJAS (no es ingreso ni gasto)
   ============================================================================ */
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
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 52900, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 52901, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 52902, 'El importe del traspaso debe ser mayor a cero.', 1;
        IF @IdUsuarioSaliente = @IdUsuarioEntrante
            THROW 52903, 'El usuario saliente y el entrante deben ser distintos.', 1;

        SELECT @IdExistente = IdTraspasoCaja FROM dbo.TraspasoCaja WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdTraspasoCaja = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @RolSaliente = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuarioSaliente AND u.Activo = 1;

        SELECT @RolEntrante = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuarioEntrante AND u.Activo = 1;

        IF @RolSaliente IS NULL THROW 52904, 'El usuario saliente no existe o esta inactivo.', 1;
        IF @RolEntrante IS NULL THROW 52905, 'El usuario entrante no existe o esta inactivo.', 1;
        IF @RolSaliente NOT IN ('Administrador','Vendedor')
            OR @RolEntrante NOT IN ('Administrador','Vendedor')
            THROW 52906, 'Ambos usuarios deben ser Administrador o Vendedor.', 1;

        SELECT @Estado = Estado, @CajaSesion = IdCaja, @Dueno = IdUsuarioApertura
        FROM dbo.SesionCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdSesionCaja = @IdSesionOrigen;

        IF @Estado IS NULL THROW 52907, 'La sesion de origen no existe.', 1;
        IF @Estado <> 'ABIERTA' THROW 52908, 'La sesion de origen no esta abierta.', 1;
        IF @CajaSesion <> @IdCaja
            THROW 52909, 'La sesion de origen no corresponde a la caja indicada.', 1;
        IF @Dueno <> @IdUsuarioSaliente
            THROW 52910, 'El usuario saliente debe ser el titular de la sesion de origen.', 1;

        INSERT INTO dbo.TraspasoCaja
            (IdCaja, IdSesionOrigen, IdSesionDestino, IdUsuarioSaliente, IdUsuarioEntrante,
             Importe, Estado, ConfirmacionSaliente, ConfirmacionEntrante,
             FechaConfirmacionSaliente, FechaConfirmacionEntrante, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCaja, @IdSesionOrigen, NULL, @IdUsuarioSaliente, @IdUsuarioEntrante,
             @Importe, 'PENDIENTE', 1, 0,
             SYSDATETIME(), NULL, @Observacion, @ClaveIdempotencia);

        SET @IdTraspasoCaja = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuarioSaliente, 'CREAR_TRASPASO', 'TraspasoCaja',
             CAST(@IdTraspasoCaja AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Entrante=', @IdUsuarioEntrante, ';Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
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
            @SaldoOrigen DECIMAL(14,2), @Grupo UNIQUEIDENTIFIER;

    BEGIN TRY
        BEGIN TRANSACTION;

        SELECT @Estado = Estado, @IdUsuarioEntrante = IdUsuarioEntrante, @IdSesionOrigen = IdSesionOrigen,
               @IdCajaOrigen = IdCaja, @Importe = Importe, @Clave = ClaveIdempotencia
        FROM dbo.TraspasoCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdTraspasoCaja = @IdTraspasoCaja;

        IF @Estado IS NULL THROW 52920, 'El traspaso no existe.', 1;

        IF @Estado = 'CONFIRMADO'
        BEGIN
            SELECT @IdMovimientoSalida = IdMovimientoFinanciero
            FROM dbo.MovimientoFinanciero
            WHERE Origen = 'TRASPASO' AND IdOrigen = @IdTraspasoCaja AND Signo = -1;
            SELECT @IdMovimientoEntrada = IdMovimientoFinanciero
            FROM dbo.MovimientoFinanciero
            WHERE Origen = 'TRASPASO' AND IdOrigen = @IdTraspasoCaja AND Signo = 1;
            COMMIT TRANSACTION;
            RETURN;
        END;

        IF @Estado <> 'PENDIENTE' THROW 52921, 'El traspaso no esta pendiente de confirmacion.', 1;
        IF @IdUsuario <> @IdUsuarioEntrante
            THROW 52922, 'Solo el usuario entrante puede confirmar el traspaso.', 1;

        SELECT @EstadoDestino = Estado, @CajaDestino = IdCaja, @DuenoDestino = IdUsuarioApertura
        FROM dbo.SesionCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdSesionCaja = @IdSesionDestino;

        IF @EstadoDestino IS NULL THROW 52923, 'La sesion de destino no existe.', 1;
        IF @EstadoDestino <> 'ABIERTA' THROW 52924, 'La sesion de destino no esta abierta.', 1;
        IF @DuenoDestino <> @IdUsuario
            THROW 52925, 'La sesion de destino no pertenece al usuario entrante.', 1;
        IF @CajaDestino = @IdCajaOrigen
            THROW 52926, 'El traspaso debe realizarse entre cajas distintas.', 1;

        SELECT @CuentaOrigen = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera
        WHERE IdCaja = @IdCajaOrigen AND Tipo = 'EFECTIVO' AND Estado = 'ACTIVA';
        SELECT @CuentaDestino = IdCuentaFinanciera
        FROM dbo.CuentaFinanciera
        WHERE IdCaja = @CajaDestino AND Tipo = 'EFECTIVO' AND Estado = 'ACTIVA';

        IF @CuentaOrigen IS NULL THROW 52927, 'La caja de origen no tiene cuenta de efectivo activa.', 1;
        IF @CuentaDestino IS NULL THROW 52928, 'La caja de destino no tiene cuenta de efectivo activa.', 1;

        SELECT @SaldoOrigen = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @CuentaOrigen AND Estado = 'CONFIRMADO';

        IF @SaldoOrigen < @Importe THROW 52929, 'Saldo insuficiente en la caja de origen.', 1;

        SET @Grupo = NEWID();

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia, GrupoOperacion)
        VALUES
            (@CuentaOrigen, @IdSesionOrigen, 'TRASPASO', -1, @Importe,
             @IdUsuario, 'TRASPASO', @IdTraspasoCaja, 'CONFIRMADO', 'Salida por traspaso',
             CONCAT(@Clave, ':SAL'), @Grupo);
        SET @IdMovimientoSalida = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia, GrupoOperacion)
        VALUES
            (@CuentaDestino, @IdSesionDestino, 'TRASPASO', 1, @Importe,
             @IdUsuario, 'TRASPASO', @IdTraspasoCaja, 'CONFIRMADO', 'Entrada por traspaso',
             CONCAT(@Clave, ':ENT'), @Grupo);
        SET @IdMovimientoEntrada = CAST(SCOPE_IDENTITY() AS BIGINT);

        UPDATE dbo.TraspasoCaja
        SET Estado = 'CONFIRMADO',
            IdSesionDestino = @IdSesionDestino,
            ConfirmacionEntrante = 1,
            FechaConfirmacionEntrante = SYSDATETIME()
        WHERE IdTraspasoCaja = @IdTraspasoCaja;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CONFIRMAR_TRASPASO', 'TraspasoCaja',
             CAST(@IdTraspasoCaja AS VARCHAR(100)), 'CONFIRMAR', 'OK',
             CONCAT('SesionDestino=', @IdSesionDestino), CONCAT(@Clave, ':CONF'));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Caja_RechazarTraspaso
    @IdTraspasoCaja INT,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Estado VARCHAR(20), @IdUsuarioEntrante INT;

    BEGIN TRY
        BEGIN TRANSACTION;

        SELECT @Estado = Estado, @IdUsuarioEntrante = IdUsuarioEntrante
        FROM dbo.TraspasoCaja WITH (UPDLOCK, HOLDLOCK)
        WHERE IdTraspasoCaja = @IdTraspasoCaja;

        IF @Estado IS NULL THROW 52930, 'El traspaso no existe.', 1;
        IF @Estado = 'RECHAZADO' OR @Estado = 'ANULADO'
        BEGIN
            COMMIT TRANSACTION;
            RETURN;
        END;
        IF @Estado <> 'PENDIENTE' THROW 52931, 'El traspaso no esta pendiente.', 1;
        IF @IdUsuario <> @IdUsuarioEntrante
            THROW 52932, 'Solo el usuario entrante puede rechazar el traspaso.', 1;

        UPDATE dbo.TraspasoCaja
        SET Estado = 'RECHAZADO',
            Observacion = COALESCE(@Motivo, Observacion)
        WHERE IdTraspasoCaja = @IdTraspasoCaja;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'RECHAZAR_TRASPASO', 'TraspasoCaja',
             CAST(@IdTraspasoCaja AS VARCHAR(100)), 'RECHAZAR', 'OK', @Motivo);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   7. REVERSION DE MOVIMIENTOS (solo Administrador)
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Caja_ReversarMovimiento
    @IdMovimientoFinanciero BIGINT,
    @IdUsuario INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdMovimientoReversion BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Tipo VARCHAR(30), @Signo SMALLINT, @Importe DECIMAL(14,2),
            @IdCuenta INT, @IdSesion INT, @Origen VARCHAR(30), @IdOrigen BIGINT,
            @Existente BIGINT, @Saldo DECIMAL(14,2);
    SET @Motivo = LTRIM(RTRIM(ISNULL(@Motivo, '')));

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 53000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 53001, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Motivo = '' THROW 53002, 'El motivo de la reversion es obligatorio.', 1;

        SELECT @Existente = IdMovimientoFinanciero
        FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdMovimientoReversion = @Existente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 53003, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 53004, 'Solo un Administrador puede reversar movimientos.', 1;

        SELECT @Tipo = TipoMovimiento, @Signo = Signo, @Importe = Importe,
               @IdCuenta = IdCuentaFinanciera, @IdSesion = IdSesionCaja,
               @Origen = Origen, @IdOrigen = IdOrigen
        FROM dbo.MovimientoFinanciero WITH (UPDLOCK, HOLDLOCK)
        WHERE IdMovimientoFinanciero = @IdMovimientoFinanciero;

        IF @Tipo IS NULL THROW 53005, 'El movimiento financiero no existe.', 1;
        IF @Tipo = 'REVERSION' THROW 53006, 'No se puede reversar una reversion.', 1;
        IF EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero
                   WHERE TipoMovimiento = 'REVERSION' AND IdMovimientoReversado = @IdMovimientoFinanciero)
            THROW 53007, 'El movimiento ya fue reversado.', 1;

        IF @Signo = 1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
            FROM dbo.MovimientoFinanciero
            WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO';
            IF @Saldo < @Importe
                THROW 53008, 'La reversion dejaria la cuenta con saldo negativo.', 1;
        END;

        INSERT INTO dbo.MovimientoFinanciero
            (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
             IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia,
             IdMovimientoReversado)
        VALUES
            (@IdCuenta, @IdSesion, 'REVERSION', CASE WHEN @Signo = 1 THEN -1 ELSE 1 END,
             @Importe, @IdUsuario, 'REVERSION', @IdMovimientoFinanciero, 'CONFIRMADO',
             @Motivo, @ClaveIdempotencia, @IdMovimientoFinanciero);

        SET @IdMovimientoReversion = CAST(SCOPE_IDENTITY() AS BIGINT);

        IF @Origen = 'PAGO_VENTA'
            UPDATE dbo.PagoVenta SET Estado = 'ANULADO' WHERE IdPagoVenta = @IdOrigen;
        ELSE IF @Origen = 'PAGO_COMPRA'
            UPDATE dbo.PagoCompra SET Estado = 'ANULADO' WHERE IdPagoCompra = @IdOrigen;
        ELSE IF @Origen = 'GASTO'
            UPDATE dbo.Gasto SET Estado = 'ANULADO' WHERE IdGasto = @IdOrigen;

        IF @Origen = 'PAGO_VENTA'
            UPDATE dbo.MovimientoCuentaCliente SET Estado = 'ANULADO'
            WHERE IdPagoVenta = @IdOrigen;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'REVERSAR_MOVIMIENTO', 'MovimientoFinanciero',
             CAST(@IdMovimientoReversion AS VARCHAR(100)), 'REVERSAR', 'OK',
             CONCAT('Original=', @IdMovimientoFinanciero, ';Motivo=', @Motivo), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   8. CUENTA CORRIENTE DE CLIENTES (infraestructura de fiado)
   ============================================================================ */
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

    DECLARE @Rol VARCHAR(50), @Signo SMALLINT, @IdExistente BIGINT, @Saldo DECIMAL(14,2),
            @ClienteVenta INT;

    BEGIN TRY
        SET @Tipo = UPPER(LTRIM(RTRIM(ISNULL(@Tipo, ''))));

        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 53100, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 53101, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @Tipo NOT IN ('DEUDA','PAGO','DEVOLUCION','CANCELACION')
            THROW 53102, 'Tipo de movimiento de cuenta corriente invalido.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 53103, 'El importe debe ser mayor a cero.', 1;

        SELECT @IdExistente = IdMovimientoCuentaCliente
        FROM dbo.MovimientoCuentaCliente WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @IdExistente IS NOT NULL
        BEGIN
            SET @IdMovimientoCuentaCliente = @IdExistente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 53104, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 53105, 'Solo Administrador o Vendedor pueden registrar movimientos de cuenta corriente.', 1;

        IF NOT EXISTS (SELECT 1 FROM dbo.Cliente WHERE IdCliente = @IdCliente)
            THROW 53106, 'El cliente no existe.', 1;

        IF @IdVenta IS NOT NULL
        BEGIN
            SELECT @ClienteVenta = IdCliente FROM dbo.Venta WHERE IdVenta = @IdVenta;
            IF @ClienteVenta IS NULL THROW 53107, 'La venta no existe.', 1;
            IF @ClienteVenta <> @IdCliente
                THROW 53108, 'La venta no pertenece al cliente indicado.', 1;
        END;

        SET @Signo = CASE WHEN @Tipo = 'DEUDA' THEN 1 ELSE -1 END;

        IF @Signo = -1
        BEGIN
            SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
            FROM dbo.MovimientoCuentaCliente
            WHERE IdCliente = @IdCliente AND Estado = 'CONFIRMADO';
            IF @Saldo < @Importe
                THROW 53109, 'El saldo de la cuenta corriente del cliente es insuficiente.', 1;
        END;

        INSERT INTO dbo.MovimientoCuentaCliente
            (IdCliente, IdVenta, Tipo, Signo, Importe, IdUsuario, IdPagoVenta,
             Estado, ClaveIdempotencia, Observacion)
        VALUES
            (@IdCliente, @IdVenta, @Tipo, @Signo, @Importe, @IdUsuario, @IdPagoVenta,
             'CONFIRMADO', @ClaveIdempotencia, @Observacion);

        SET @IdMovimientoCuentaCliente = CAST(SCOPE_IDENTITY() AS BIGINT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'MOVIMIENTO_CUENTA_CLIENTE', 'MovimientoCuentaCliente',
             CAST(@IdMovimientoCuentaCliente AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT(@Tipo, ';Cliente=', @IdCliente, ';Importe=', @Importe), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

PRINT 'V10_2_2: procedimientos financieros creados/verificados en SIAM_TEST.';
GO
