/* ============================================================================
   FIRME38 - ETAPA 10.3 (correccion de defecto detectado en 10.2)
   V10_2_12 - Alta de caja y cuenta financiera - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Defecto detectado durante la verificacion de la Etapa 10.3:
   - dbo.Caja.UsuarioCreacion es NOT NULL (FK a Usuario) y
     dbo.CuentaFinanciera.UsuarioCreacion es NOT NULL (FK a Usuario), pero
     SP_Caja_CrearCaja / SP_Caja_CrearCuentaFinanciera no informaban la columna.
     Resultado: toda alta fallaba con "Cannot insert the value NULL into
     column 'UsuarioCreacion'".
   - El diseno 10.2 documenta que SP_Caja_CrearCaja crea la caja junto con su
     cuenta de efectivo; la implementacion no lo hacia.

   Correccion aplicada aqui (sin cambios de datos, sin cambios de permisos):
   - SP_Caja_CrearCaja: informa UsuarioCreacion y crea la cuenta EFECTIVO
     asociada a la caja dentro de la misma transaccion (idempotente).
   - SP_Caja_CrearCuentaFinanciera: informa UsuarioCreacion y rechaza el tipo
     EFECTIVO con un mensaje claro (la cuenta de efectivo nace con la caja y
     la tabla exige IdCaja para ese tipo).

   No se ejecuta automaticamente (Flyway deshabilitado). Aplicar de forma
   controlada con autenticacion privilegiada sobre SIAM_TEST.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: V10_2_12 solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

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
    DECLARE @Rol VARCHAR(50), @IdExistente INT, @IdCuenta INT, @NombreCuenta VARCHAR(80);
    SET @Nombre = LTRIM(RTRIM(ISNULL(@Nombre,'')));
    BEGIN TRY
        IF @Nombre = '' THROW 54000, 'El nombre de la caja es obligatorio.', 1;
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 54001, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54002, 'Solo un Administrador puede crear cajas.', 1;

        SELECT @IdExistente = IdCaja FROM dbo.Caja WHERE Nombre=@Nombre;
        IF @IdExistente IS NOT NULL BEGIN SET @IdCaja=@IdExistente; RETURN; END;

        SET @NombreCuenta = LEFT(CONCAT(@Nombre, ' - Efectivo'), 80);

        BEGIN TRANSACTION;
        INSERT INTO dbo.Caja (Nombre, Descripcion, Estado, UsuarioCreacion)
        VALUES (@Nombre, @Descripcion, 'ACTIVA', @IdUsuario);
        SET @IdCaja = CAST(SCOPE_IDENTITY() AS INT);
        INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle)
        VALUES (@IdUsuario,'CREAR_CAJA','Caja',CAST(@IdCaja AS VARCHAR(100)),'CREAR','OK',@Nombre);

        IF NOT EXISTS (SELECT 1 FROM dbo.CuentaFinanciera WHERE IdCaja=@IdCaja AND Tipo='EFECTIVO')
        BEGIN
            INSERT INTO dbo.CuentaFinanciera (Nombre,Tipo,IdCaja,Entidad,Moneda,Estado,UsuarioCreacion)
            VALUES (@NombreCuenta,'EFECTIVO',@IdCaja,NULL,'ARS','ACTIVA',@IdUsuario);
            SET @IdCuenta = CAST(SCOPE_IDENTITY() AS INT);
            INSERT INTO dbo.AuditoriaFinanciera (IdUsuario,TipoOperacion,Entidad,IdEntidad,Accion,Resultado,Detalle)
            VALUES (@IdUsuario,'CREAR_CUENTA_FINANCIERA','CuentaFinanciera',CAST(@IdCuenta AS VARCHAR(100)),'CREAR','OK',CONCAT(@NombreCuenta,';EFECTIVO'));
        END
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
        IF @Tipo = 'EFECTIVO' THROW 54014, 'Las cuentas de efectivo se crean automaticamente con la caja.', 1;
        SELECT @Rol = r.Nombre FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol WHERE u.IdUsuario=@IdUsuario AND u.Activo=1;
        IF @Rol IS NULL THROW 54012, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54013, 'Solo un Administrador puede crear cuentas financieras.', 1;

        SELECT @IdExistente = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE Nombre=@Nombre AND Tipo=@Tipo;
        IF @IdExistente IS NOT NULL BEGIN SET @IdCuentaFinanciera=@IdExistente; RETURN; END;

        BEGIN TRANSACTION;
        INSERT INTO dbo.CuentaFinanciera (Nombre,Tipo,Entidad,Moneda,Estado,UsuarioCreacion)
        VALUES (@Nombre,@Tipo,@Entidad,'ARS','ACTIVA',@IdUsuario);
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

PRINT 'V10_2_12 aplicado sobre ' + DB_NAME();
GO
