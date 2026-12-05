/* ============================================================================
   FIRME38 - ETAPA 10.4.3
   Cuentas por pagar a proveedores - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Crea:
   - dbo.ObligacionProveedor  (deuda con proveedor, opcionalmente ligada a Compra)
   - dbo.PagoObligacion       (pagos parciales/totales de la obligacion)
   Procedimientos:
   - SP_Fin_Obligacion_Crear
   - SP_Fin_Obligacion_Pagar
   - SP_Fin_Obligacion_Anular
   ----------------------------------------------------------------------------
   Integracion:
   - Si la obligacion esta ligada a una Compra, el pago delega en
     dbo.SP_Caja_RegistrarPagoCompra para no duplicar el movimiento financiero.
   - Si es una obligacion independiente, crea un unico MovimientoFinanciero
     con Origen='PAGO_OBLIGACION'.
   - Los saldos se calculan siempre desde los pagos confirmados; nunca por
     UPDATE manual de saldos.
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
   0. Ampliar el origen permitido en MovimientoFinanciero.
   Es un cambio de metadatos: no altera filas historicas.
   ---------------------------------------------------------------------------- */
IF EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_MovimientoFinanciero_Origen')
BEGIN
    ALTER TABLE dbo.MovimientoFinanciero DROP CONSTRAINT CK_MovimientoFinanciero_Origen;
    ALTER TABLE dbo.MovimientoFinanciero ADD CONSTRAINT CK_MovimientoFinanciero_Origen CHECK
        (Origen IN ('APERTURA','CIERRE','COBRO_VENTA','PAGO_COMPRA','GASTO',
                    'RETIRO','TRASPASO','TRANSFERENCIA','AJUSTE','REVERSION',
                    'MANUAL','LIQUIDACION','PAGO_OBLIGACION'));
END;
GO

/* ----------------------------------------------------------------------------
   1. OBLIGACIONES
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ObligacionProveedor', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ObligacionProveedor
    (
        IdObligacion      INT IDENTITY(1,1) NOT NULL,
        IdProveedor       INT NOT NULL,
        IdCompra          INT NULL,
        FechaEmision      DATE NOT NULL,
        FechaVencimiento  DATE NOT NULL,
        ImporteOriginal   DECIMAL(14,2) NOT NULL,
        Descripcion       VARCHAR(300) NULL,
        Referencia        VARCHAR(100) NULL,
        Estado            VARCHAR(20) NOT NULL
            CONSTRAINT DF_ObligacionProveedor_Estado DEFAULT ('PENDIENTE'),
        IdUsuario         INT NOT NULL,
        FechaCreacion     DATETIME2(0) NOT NULL
            CONSTRAINT DF_ObligacionProveedor_Fecha DEFAULT (SYSDATETIME()),
        ClaveIdempotencia VARCHAR(100) NOT NULL,
        ClaveAnulacion    VARCHAR(100) NULL,
        CONSTRAINT PK_ObligacionProveedor PRIMARY KEY (IdObligacion),
        CONSTRAINT UQ_ObligacionProveedor_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_ObligacionProveedor_Importe CHECK (ImporteOriginal > 0),
        CONSTRAINT CK_ObligacionProveedor_Fechas CHECK (FechaEmision <= FechaVencimiento),
        CONSTRAINT CK_ObligacionProveedor_Estado CHECK
            (Estado IN ('PENDIENTE','PARCIAL','PAGADA','VENCIDA','ANULADA')),
        CONSTRAINT FK_ObligacionProveedor_Proveedor FOREIGN KEY (IdProveedor)
            REFERENCES dbo.Proveedor (IdProveedor),
        CONSTRAINT FK_ObligacionProveedor_Compra FOREIGN KEY (IdCompra)
            REFERENCES dbo.Compra (IdCompra),
        CONSTRAINT FK_ObligacionProveedor_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE UNIQUE INDEX UX_ObligacionProveedor_Compra
        ON dbo.ObligacionProveedor (IdCompra)
        WHERE IdCompra IS NOT NULL;
    CREATE UNIQUE INDEX UX_ObligacionProveedor_Anulacion
        ON dbo.ObligacionProveedor (ClaveAnulacion)
        WHERE ClaveAnulacion IS NOT NULL;
    CREATE INDEX IX_ObligacionProveedor_Proveedor
        ON dbo.ObligacionProveedor (IdProveedor, Estado, FechaVencimiento);
    CREATE INDEX IX_ObligacionProveedor_Vencimiento
        ON dbo.ObligacionProveedor (FechaVencimiento, Estado);
END;
GO

/* ----------------------------------------------------------------------------
   2. PAGOS DE OBLIGACIONES
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.PagoObligacion', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PagoObligacion
    (
        IdPagoObligacion     INT IDENTITY(1,1) NOT NULL,
        IdObligacion         INT NOT NULL,
        IdPagoCompra         INT NULL,
        IdMovimientoFinanciero BIGINT NULL,
        IdMedioPago          INT NOT NULL,
        IdCuentaFinanciera   INT NOT NULL,
        IdSesionCaja         INT NULL,
        Importe              DECIMAL(14,2) NOT NULL,
        FechaPago            DATETIME2(0) NOT NULL
            CONSTRAINT DF_PagoObligacion_Fecha DEFAULT (SYSDATETIME()),
        Referencia           VARCHAR(100) NULL,
        Observacion          VARCHAR(500) NULL,
        IdUsuario            INT NOT NULL,
        Estado               VARCHAR(20) NOT NULL
            CONSTRAINT DF_PagoObligacion_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia    VARCHAR(100) NOT NULL,
        CONSTRAINT PK_PagoObligacion PRIMARY KEY (IdPagoObligacion),
        CONSTRAINT UQ_PagoObligacion_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_PagoObligacion_Importe CHECK (Importe > 0),
        CONSTRAINT CK_PagoObligacion_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_PagoObligacion_Obligacion FOREIGN KEY (IdObligacion)
            REFERENCES dbo.ObligacionProveedor (IdObligacion),
        CONSTRAINT FK_PagoObligacion_PagoCompra FOREIGN KEY (IdPagoCompra)
            REFERENCES dbo.PagoCompra (IdPagoCompra),
        CONSTRAINT FK_PagoObligacion_Movimiento FOREIGN KEY (IdMovimientoFinanciero)
            REFERENCES dbo.MovimientoFinanciero (IdMovimientoFinanciero),
        CONSTRAINT FK_PagoObligacion_Medio FOREIGN KEY (IdMedioPago)
            REFERENCES dbo.MedioPago (IdMedioPago),
        CONSTRAINT FK_PagoObligacion_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_PagoObligacion_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_PagoObligacion_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE UNIQUE INDEX UX_PagoObligacion_PagoCompra
        ON dbo.PagoObligacion (IdPagoCompra)
        WHERE IdPagoCompra IS NOT NULL;
    CREATE INDEX IX_PagoObligacion_Obligacion
        ON dbo.PagoObligacion (IdObligacion, Estado);
    CREATE INDEX IX_PagoObligacion_Fecha
        ON dbo.PagoObligacion (FechaPago DESC);
END;
GO

IF EXISTS (SELECT 1 FROM sys.columns
           WHERE object_id = OBJECT_ID(N'dbo.PagoObligacion')
             AND name = N'IdMovimientoFinanciero' AND is_nullable = 0)
    ALTER TABLE dbo.PagoObligacion ALTER COLUMN IdMovimientoFinanciero BIGINT NULL;
GO

/* ============================================================================
   3. PROCEDIMIENTOS
   ============================================================================ */

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Obligacion_Crear
    @IdProveedor INT,
    @IdCompra INT = NULL,
    @FechaEmision DATE,
    @FechaVencimiento DATE,
    @ImporteOriginal DECIMAL(14,2),
    @Descripcion VARCHAR(300) = NULL,
    @Referencia VARCHAR(100) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdObligacion INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Existente INT, @EstadoCompra VARCHAR(20),
            @ProveedorCompra INT, @TotalCompra DECIMAL(14,2), @PagadoCompra DECIMAL(14,2),
            @ProvActivo INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54100, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 90
            THROW 54101, 'La clave de idempotencia no puede superar 90 caracteres.', 1;
        IF @FechaEmision IS NULL OR @FechaVencimiento IS NULL
            THROW 54102, 'Las fechas de emision y vencimiento son obligatorias.', 1;
        IF @FechaEmision > @FechaVencimiento
            THROW 54103, 'La fecha de emision no puede ser posterior al vencimiento.', 1;
        IF @ImporteOriginal IS NULL OR @ImporteOriginal <= 0
            THROW 54104, 'El importe original debe ser mayor a cero.', 1;

        SELECT @Existente = IdObligacion FROM dbo.ObligacionProveedor
        WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdObligacion = @Existente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54105, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','EncargadoStock')
            THROW 54106, 'Solo Administrador o Encargado de Stock pueden registrar obligaciones.', 1;

        SELECT @ProvActivo = Activo FROM dbo.Proveedor WITH (UPDLOCK, HOLDLOCK)
        WHERE IdProveedor = @IdProveedor;
        IF @ProvActivo IS NULL THROW 54107, 'El proveedor no existe.', 1;
        IF @ProvActivo <> 1 THROW 54108, 'El proveedor esta inactivo.', 1;

        IF @IdCompra IS NOT NULL
        BEGIN
            SELECT @EstadoCompra = Estado, @ProveedorCompra = IdProveedor, @TotalCompra = Total
            FROM dbo.Compra WITH (UPDLOCK, HOLDLOCK)
            WHERE IdCompra = @IdCompra;
            IF @EstadoCompra IS NULL THROW 54109, 'La compra no existe.', 1;
            IF @EstadoCompra = 'ANULADA' THROW 54110, 'No se puede crear una obligacion de una compra anulada.', 1;
            IF @ProveedorCompra <> @IdProveedor
                THROW 54111, 'La compra no pertenece al proveedor indicado.', 1;
            IF EXISTS (SELECT 1 FROM dbo.ObligacionProveedor WHERE IdCompra = @IdCompra)
                THROW 54112, 'La compra ya tiene una obligacion asociada.', 1;

            SELECT @PagadoCompra = ISNULL(SUM(Importe), 0)
            FROM dbo.PagoCompra
            WHERE IdCompra = @IdCompra AND Estado = 'CONFIRMADO';
            IF @ImporteOriginal > (@TotalCompra - @PagadoCompra)
                THROW 54113, 'El importe de la obligacion supera el saldo pendiente de la compra.', 1;
        END;

        INSERT INTO dbo.ObligacionProveedor
            (IdProveedor, IdCompra, FechaEmision, FechaVencimiento, ImporteOriginal,
             Descripcion, Referencia, Estado, IdUsuario, ClaveIdempotencia)
        VALUES
            (@IdProveedor, @IdCompra, @FechaEmision, @FechaVencimiento, @ImporteOriginal,
             @Descripcion, @Referencia, 'PENDIENTE', @IdUsuario, @ClaveIdempotencia);

        SET @IdObligacion = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CREAR_OBLIGACION', 'ObligacionProveedor', CAST(@IdObligacion AS VARCHAR(100)),
             'CREAR', 'OK',
             CONCAT('Proveedor=', @IdProveedor, ';Compra=', ISNULL(CAST(@IdCompra AS VARCHAR(20)), 'NULL'),
                    ';Importe=', @ImporteOriginal, ';Vence=', CONVERT(VARCHAR(10), @FechaVencimiento, 23)),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Obligacion_Pagar
    @IdObligacion INT,
    @IdMedioPago INT,
    @IdCuentaFinanciera INT,
    @IdSesionCaja INT = NULL,
    @Importe DECIMAL(14,2),
    @Referencia VARCHAR(100) = NULL,
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdPagoObligacion INT OUTPUT,
    @IdMovimientoFinanciero BIGINT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Existente INT, @IdCompra INT, @ImporteOriginal DECIMAL(14,2),
            @EstadoObligacion VARCHAR(20), @IdProveedor INT, @Pagado DECIMAL(14,2),
            @Pendiente DECIMAL(14,2), @TipoMedio VARCHAR(30), @TipoCuenta VARCHAR(30),
            @EstadoCuenta VARCHAR(20), @IdCaja INT, @Saldo DECIMAL(14,2),
            @SesionEstado VARCHAR(20), @SesionCaja INT, @IdPagoCompra INT,
            @ClaveCompra VARCHAR(100), @NuevoEstado VARCHAR(20);

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54120, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 100
            THROW 54121, 'La clave de idempotencia no puede superar 100 caracteres.', 1;
        IF @Importe IS NULL OR @Importe <= 0
            THROW 54122, 'El importe del pago debe ser mayor a cero.', 1;

        SELECT @Existente = IdPagoObligacion, @IdMovimientoFinanciero = IdMovimientoFinanciero
        FROM dbo.PagoObligacion WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdPagoObligacion = @Existente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54123, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54124, 'Solo un Administrador puede registrar pagos de obligaciones.', 1;

        SELECT @IdCompra = IdCompra, @ImporteOriginal = ImporteOriginal,
               @EstadoObligacion = Estado, @IdProveedor = IdProveedor
        FROM dbo.ObligacionProveedor WITH (UPDLOCK, HOLDLOCK)
        WHERE IdObligacion = @IdObligacion;
        IF @EstadoObligacion IS NULL THROW 54125, 'La obligacion no existe.', 1;
        IF @EstadoObligacion = 'ANULADA' THROW 54126, 'No se puede pagar una obligacion anulada.', 1;
        IF @EstadoObligacion = 'PAGADA' THROW 54127, 'La obligacion ya se encuentra pagada.', 1;

        IF @IdCompra IS NOT NULL
        BEGIN
            SELECT @Pagado = ISNULL(SUM(Importe), 0)
            FROM dbo.PagoCompra
            WHERE IdCompra = @IdCompra AND Estado = 'CONFIRMADO';
        END
        ELSE
        BEGIN
            SELECT @Pagado = ISNULL(SUM(Importe), 0)
            FROM dbo.PagoObligacion
            WHERE IdObligacion = @IdObligacion AND Estado = 'CONFIRMADO';
        END;

        SET @Pendiente = CAST(@ImporteOriginal - @Pagado AS DECIMAL(14,2));
        IF @Pendiente <= 0 THROW 54128, 'La obligacion ya no tiene saldo pendiente.', 1;
        IF @Importe > @Pendiente
            THROW 54129, 'El importe del pago supera el saldo pendiente de la obligacion.', 1;

        SELECT @TipoMedio = TipoCuenta
        FROM dbo.MedioPago WHERE IdMedioPago = @IdMedioPago AND Activo = 1;
        IF @TipoMedio IS NULL THROW 54130, 'El medio de pago no existe o esta inactivo.', 1;

        SELECT @TipoCuenta = Tipo, @EstadoCuenta = Estado, @IdCaja = IdCaja
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @TipoCuenta IS NULL THROW 54131, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54132, 'La cuenta financiera no esta activa.', 1;
        IF @TipoMedio <> 'CUALQUIERA' AND @TipoMedio <> @TipoCuenta
            THROW 54133, 'El medio de pago no corresponde al tipo de cuenta.', 1;

        IF @TipoCuenta = 'EFECTIVO'
        BEGIN
            IF @IdSesionCaja IS NULL
                SELECT @IdSesionCaja = IdSesionCaja FROM dbo.SesionCaja
                WHERE IdCaja = @IdCaja AND Estado = 'ABIERTA';
            IF @IdSesionCaja IS NULL
                THROW 54134, 'El pago en efectivo requiere una sesion de caja abierta.', 1;

            SELECT @SesionEstado = Estado, @SesionCaja = IdCaja
            FROM dbo.SesionCaja WHERE IdSesionCaja = @IdSesionCaja;
            IF @SesionEstado IS NULL OR @SesionEstado <> 'ABIERTA'
                THROW 54135, 'La sesion de caja no esta abierta.', 1;
            IF @SesionCaja <> @IdCaja
                THROW 54136, 'La sesion no corresponde a la caja de la cuenta.', 1;
        END;

        SELECT @Saldo = ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND Estado = 'CONFIRMADO';
        IF @Saldo < @Importe THROW 54137, 'Saldo insuficiente para pagar la obligacion.', 1;

        IF @IdCompra IS NOT NULL
        BEGIN
            SET @ClaveCompra = LEFT(CONCAT(@ClaveIdempotencia, ':PC'), 80);
            EXEC dbo.SP_Caja_RegistrarPagoCompra
                @IdCompra = @IdCompra,
                @IdMedioPago = @IdMedioPago,
                @IdCuentaFinanciera = @IdCuentaFinanciera,
                @IdSesionCaja = @IdSesionCaja,
                @Importe = @Importe,
                @IdUsuario = @IdUsuario,
                @Observacion = @Observacion,
                @ClaveIdempotencia = @ClaveCompra,
                @IdPagoCompra = @IdPagoCompra OUTPUT;

            SELECT @IdMovimientoFinanciero = IdMovimientoFinanciero
            FROM dbo.MovimientoFinanciero
            WHERE Origen = 'PAGO_COMPRA' AND IdOrigen = @IdPagoCompra;
            IF @IdMovimientoFinanciero IS NULL
                THROW 54138, 'No se pudo registrar el movimiento financiero del pago.', 1;

            INSERT INTO dbo.PagoObligacion
                (IdObligacion, IdPagoCompra, IdMovimientoFinanciero, IdMedioPago, IdCuentaFinanciera,
                 IdSesionCaja, Importe, Referencia, Observacion, IdUsuario, Estado, ClaveIdempotencia)
            VALUES
                (@IdObligacion, @IdPagoCompra, @IdMovimientoFinanciero, @IdMedioPago, @IdCuentaFinanciera,
                 @IdSesionCaja, @Importe, @Referencia, @Observacion, @IdUsuario, 'CONFIRMADO', @ClaveIdempotencia);

            SET @IdPagoObligacion = CAST(SCOPE_IDENTITY() AS INT);
        END
        ELSE
        BEGIN
            /* El movimiento confirmado es inmutable: el pago se crea primero y
               luego se inserta el movimiento con el IdOrigen definitivo. */
            INSERT INTO dbo.PagoObligacion
                (IdObligacion, IdPagoCompra, IdMovimientoFinanciero, IdMedioPago, IdCuentaFinanciera,
                 IdSesionCaja, Importe, Referencia, Observacion, IdUsuario, Estado, ClaveIdempotencia)
            VALUES
                (@IdObligacion, NULL, NULL, @IdMedioPago, @IdCuentaFinanciera,
                 @IdSesionCaja, @Importe, @Referencia, @Observacion, @IdUsuario, 'CONFIRMADO', @ClaveIdempotencia);

            SET @IdPagoObligacion = CAST(SCOPE_IDENTITY() AS INT);

            INSERT INTO dbo.MovimientoFinanciero
                (IdCuentaFinanciera, IdSesionCaja, TipoMovimiento, Signo, Importe,
                 IdUsuario, Origen, IdOrigen, Estado, Observacion, ClaveIdempotencia)
            VALUES
                (@IdCuentaFinanciera, @IdSesionCaja, 'EGRESO', -1, @Importe,
                 @IdUsuario, 'PAGO_OBLIGACION', @IdPagoObligacion, 'CONFIRMADO', @Observacion,
                 CONCAT(@ClaveIdempotencia, ':MOV'));

            SET @IdMovimientoFinanciero = SCOPE_IDENTITY();

            UPDATE dbo.PagoObligacion
            SET IdMovimientoFinanciero = @IdMovimientoFinanciero
            WHERE IdPagoObligacion = @IdPagoObligacion;
        END;

        SET @Pagado = @Pagado + @Importe;
        SET @NuevoEstado = CASE WHEN @Pagado >= @ImporteOriginal THEN 'PAGADA' ELSE 'PARCIAL' END;
        UPDATE dbo.ObligacionProveedor SET Estado = @NuevoEstado
        WHERE IdObligacion = @IdObligacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'PAGAR_OBLIGACION', 'PagoObligacion', CAST(@IdPagoObligacion AS VARCHAR(100)),
             'CREAR', 'OK', @Referencia,
             CONCAT('Obligacion=', @IdObligacion, ';Proveedor=', @IdProveedor,
                    ';Compra=', ISNULL(CAST(@IdCompra AS VARCHAR(20)), 'NULL'),
                    ';Importe=', @Importe, ';Movimiento=', @IdMovimientoFinanciero,
                    ';EstadoObligacion=', @NuevoEstado),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Obligacion_Anular
    @IdObligacion INT,
    @Motivo VARCHAR(500),
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCompra INT,
            @Pagado DECIMAL(14,2), @Existente INT;

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54140, 'El motivo de anulacion es obligatorio.', 1;
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54141, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));

        SELECT @Existente = IdObligacion FROM dbo.ObligacionProveedor
        WHERE ClaveAnulacion = @ClaveIdempotencia AND Estado = 'ANULADA';
        IF @Existente IS NOT NULL RETURN;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54142, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54143, 'Solo un Administrador puede anular obligaciones.', 1;

        SELECT @Estado = Estado, @IdCompra = IdCompra
        FROM dbo.ObligacionProveedor WITH (UPDLOCK, HOLDLOCK)
        WHERE IdObligacion = @IdObligacion;
        IF @Estado IS NULL THROW 54144, 'La obligacion no existe.', 1;
        IF @Estado = 'ANULADA' RETURN;
        IF @Estado = 'PAGADA' THROW 54145, 'No se puede anular una obligacion pagada.', 1;

        IF @IdCompra IS NOT NULL
            SELECT @Pagado = ISNULL(SUM(Importe), 0) FROM dbo.PagoCompra
            WHERE IdCompra = @IdCompra AND Estado = 'CONFIRMADO';
        ELSE
            SELECT @Pagado = ISNULL(SUM(Importe), 0) FROM dbo.PagoObligacion
            WHERE IdObligacion = @IdObligacion AND Estado = 'CONFIRMADO';

        IF @Pagado > 0
            THROW 54146, 'No se puede anular una obligacion con pagos confirmados.', 1;

        UPDATE dbo.ObligacionProveedor
        SET Estado = 'ANULADA', ClaveAnulacion = @ClaveIdempotencia
        WHERE IdObligacion = @IdObligacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'ANULAR_OBLIGACION', 'ObligacionProveedor', CAST(@IdObligacion AS VARCHAR(100)),
             'ANULAR', 'OK', @Motivo,
             CONCAT('Obligacion=', @IdObligacion, ';EstadoAnterior=', @Estado),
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
   4. PERMISOS MINIMOS
   ============================================================================ */
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.ObligacionProveedor') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.ObligacionProveedor TO firme38_app;
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.PagoObligacion') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.PagoObligacion TO firme38_app;
GO

DECLARE @Sp SYSNAME, @Sql NVARCHAR(400);
DECLARE sps CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.procedures
    WHERE schema_id = SCHEMA_ID(N'dbo') AND name IN (
        'SP_Fin_Obligacion_Crear','SP_Fin_Obligacion_Pagar','SP_Fin_Obligacion_Anular'
    )
    ORDER BY name;
OPEN sps;
FETCH NEXT FROM sps INTO @Sp;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
                   JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
                   WHERE p.name = N'firme38_app' AND dp.class = 1
                     AND dp.major_id = OBJECT_ID(N'dbo.' + @Sp) AND dp.permission_name = N'EXECUTE' AND dp.state = N'G')
    BEGIN
        SET @Sql = N'GRANT EXECUTE ON dbo.' + QUOTENAME(@Sp) + N' TO firme38_app;';
        EXEC sp_executesql @Sql;
    END;
    FETCH NEXT FROM sps INTO @Sp;
END;
CLOSE sps;
DEALLOCATE sps;
GO

PRINT 'V10_4_3: cuentas por pagar creadas/verificadas en SIAM_TEST.';
GO
