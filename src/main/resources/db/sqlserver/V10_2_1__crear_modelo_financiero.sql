/* ============================================================================
   FIRME38 - SUBETAPA 10.2
   Modelo financiero de Caja y Balance - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Este script NO se ejecuta automaticamente: Flyway esta deshabilitado en la
   aplicacion. Debe aplicarse de forma controlada con autenticacion privilegiada
   (Windows / dbo) y con la base SIAM_TEST confirmada.
   ----------------------------------------------------------------------------
   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No modifica tablas historicas.
   - No altera StockActual ni triggers existentes.
   - Solo crea objetos nuevos y catalogos base.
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
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET ARITHABORT ON;
SET NUMERIC_ROUNDABORT OFF;
GO

/* ----------------------------------------------------------------------------
   1. CAJA FISICA
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.Caja', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Caja
    (
        IdCaja          INT IDENTITY(1,1) NOT NULL,
        Nombre          VARCHAR(50)  NOT NULL,
        Descripcion     VARCHAR(200) NULL,
        Estado          VARCHAR(20)  NOT NULL
            CONSTRAINT DF_Caja_Estado DEFAULT ('ACTIVA'),
        FechaCreacion   DATETIME2(0) NOT NULL
            CONSTRAINT DF_Caja_FechaCreacion DEFAULT (SYSDATETIME()),
        UsuarioCreacion INT NOT NULL,
        CONSTRAINT PK_Caja PRIMARY KEY (IdCaja),
        CONSTRAINT UQ_Caja_Nombre UNIQUE (Nombre),
        CONSTRAINT CK_Caja_Estado CHECK (Estado IN ('ACTIVA','INACTIVA')),
        CONSTRAINT FK_Caja_Usuario FOREIGN KEY (UsuarioCreacion)
            REFERENCES dbo.Usuario (IdUsuario)
    );
END;
GO

/* ----------------------------------------------------------------------------
   2. CUENTAS FINANCIERAS
   Tipos permitidos:
   EFECTIVO, BANCO, BILLETERA, TARJETA_PENDIENTE, TARJETA_ACREDITADA
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.CuentaFinanciera', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CuentaFinanciera
    (
        IdCuentaFinanciera INT IDENTITY(1,1) NOT NULL,
        Nombre            VARCHAR(80)  NOT NULL,
        Tipo              VARCHAR(30)  NOT NULL,
        IdCaja            INT NULL,
        Entidad           VARCHAR(80)  NULL,
        Moneda            VARCHAR(10)  NOT NULL
            CONSTRAINT DF_CuentaFinanciera_Moneda DEFAULT ('ARS'),
        Estado            VARCHAR(20)  NOT NULL
            CONSTRAINT DF_CuentaFinanciera_Estado DEFAULT ('ACTIVA'),
        FechaCreacion     DATETIME2(0) NOT NULL
            CONSTRAINT DF_CuentaFinanciera_FechaCreacion DEFAULT (SYSDATETIME()),
        UsuarioCreacion   INT NOT NULL,
        Observaciones     VARCHAR(300) NULL,
        CONSTRAINT PK_CuentaFinanciera PRIMARY KEY (IdCuentaFinanciera),
        CONSTRAINT UQ_CuentaFinanciera_Nombre UNIQUE (Nombre),
        CONSTRAINT CK_CuentaFinanciera_Tipo CHECK
            (Tipo IN ('EFECTIVO','BANCO','BILLETERA','TARJETA_PENDIENTE','TARJETA_ACREDITADA')),
        CONSTRAINT CK_CuentaFinanciera_Estado CHECK (Estado IN ('ACTIVA','INACTIVA')),
        CONSTRAINT CK_CuentaFinanciera_Caja CHECK
            ((Tipo = 'EFECTIVO' AND IdCaja IS NOT NULL)
             OR (Tipo <> 'EFECTIVO' AND IdCaja IS NULL)),
        CONSTRAINT FK_CuentaFinanciera_Caja FOREIGN KEY (IdCaja)
            REFERENCES dbo.Caja (IdCaja),
        CONSTRAINT FK_CuentaFinanciera_Usuario FOREIGN KEY (UsuarioCreacion)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    IF NOT EXISTS (SELECT 1 FROM sys.indexes
                   WHERE name = 'UX_CuentaFinanciera_CajaEfectivo'
                     AND object_id = OBJECT_ID(N'dbo.CuentaFinanciera'))
        CREATE UNIQUE INDEX UX_CuentaFinanciera_CajaEfectivo
            ON dbo.CuentaFinanciera (IdCaja)
            WHERE Tipo = 'EFECTIVO';
END;
GO

/* ----------------------------------------------------------------------------
   3. MEDIOS DE PAGO
   No reemplaza Venta.MedioPago: es el catalogo financiero formal.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.MedioPago', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.MedioPago
    (
        IdMedioPago          INT IDENTITY(1,1) NOT NULL,
        Codigo               VARCHAR(20) NOT NULL,
        Nombre               VARCHAR(50) NOT NULL,
        TipoCuenta           VARCHAR(30) NOT NULL,
        RequiereLiquidacion  BIT NOT NULL
            CONSTRAINT DF_MedioPago_RequiereLiquidacion DEFAULT (0),
        Activo               BIT NOT NULL
            CONSTRAINT DF_MedioPago_Activo DEFAULT (1),
        Orden                INT NOT NULL
            CONSTRAINT DF_MedioPago_Orden DEFAULT (0),
        CONSTRAINT PK_MedioPago PRIMARY KEY (IdMedioPago),
        CONSTRAINT UQ_MedioPago_Codigo UNIQUE (Codigo),
        CONSTRAINT CK_MedioPago_TipoCuenta CHECK
            (TipoCuenta IN ('EFECTIVO','BANCO','BILLETERA','TARJETA_PENDIENTE','TARJETA_ACREDITADA','CUALQUIERA'))
    );
END;
GO

/* ----------------------------------------------------------------------------
   4. SESIONES DE CAJA
   Una sola sesion ABIERTA por caja fisica (indice filtrado + bloqueo en SP).
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.SesionCaja', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.SesionCaja
    (
        IdSesionCaja      INT IDENTITY(1,1) NOT NULL,
        IdCaja            INT NOT NULL,
        IdUsuarioApertura INT NOT NULL,
        FechaApertura     DATETIME2(0) NOT NULL
            CONSTRAINT DF_SesionCaja_FechaApertura DEFAULT (SYSDATETIME()),
        ImporteInicial    DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_SesionCaja_ImporteInicial DEFAULT (0),
        Estado            VARCHAR(20) NOT NULL
            CONSTRAINT DF_SesionCaja_Estado DEFAULT ('ABIERTA'),
        FechaCierre       DATETIME2(0) NULL,
        IdUsuarioCierre   INT NULL,
        ImporteEsperado   DECIMAL(14,2) NULL,
        ImporteContado    DECIMAL(14,2) NULL,
        Diferencia        DECIMAL(14,2) NULL,
        Observaciones     VARCHAR(500) NULL,
        ClaveIdempotencia VARCHAR(100) NULL,
        CONSTRAINT PK_SesionCaja PRIMARY KEY (IdSesionCaja),
        CONSTRAINT CK_SesionCaja_ImporteInicial CHECK (ImporteInicial >= 0),
        CONSTRAINT CK_SesionCaja_Estado CHECK (Estado IN ('ABIERTA','CERRADA')),
        CONSTRAINT CK_SesionCaja_Cierre CHECK
        (
            (Estado = 'ABIERTA'
                AND FechaCierre IS NULL
                AND IdUsuarioCierre IS NULL
                AND ImporteEsperado IS NULL
                AND ImporteContado IS NULL
                AND Diferencia IS NULL)
            OR
            (Estado = 'CERRADA'
                AND FechaCierre IS NOT NULL
                AND IdUsuarioCierre IS NOT NULL
                AND ImporteEsperado IS NOT NULL
                AND ImporteContado IS NOT NULL
                AND Diferencia IS NOT NULL
                AND Diferencia = ImporteContado - ImporteEsperado)
        ),
        CONSTRAINT FK_SesionCaja_Caja FOREIGN KEY (IdCaja)
            REFERENCES dbo.Caja (IdCaja),
        CONSTRAINT FK_SesionCaja_UsuarioApertura FOREIGN KEY (IdUsuarioApertura)
            REFERENCES dbo.Usuario (IdUsuario),
        CONSTRAINT FK_SesionCaja_UsuarioCierre FOREIGN KEY (IdUsuarioCierre)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE UNIQUE INDEX UX_SesionCaja_AbiertaPorCaja
        ON dbo.SesionCaja (IdCaja)
        WHERE Estado = 'ABIERTA';

    CREATE UNIQUE INDEX UX_SesionCaja_ClaveIdempotencia
        ON dbo.SesionCaja (ClaveIdempotencia)
        WHERE ClaveIdempotencia IS NOT NULL;

    CREATE INDEX IX_SesionCaja_Caja_Fecha
        ON dbo.SesionCaja (IdCaja, FechaApertura DESC);
END;
GO

/* ----------------------------------------------------------------------------
   5. MOVIMIENTOS FINANCIEROS
   Importe siempre positivo; Signo indica el efecto sobre la cuenta.
   Los movimientos confirmados son inmutables (trigger al final del script).
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.MovimientoFinanciero', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.MovimientoFinanciero
    (
        IdMovimientoFinanciero BIGINT IDENTITY(1,1) NOT NULL,
        IdCuentaFinanciera     INT NOT NULL,
        IdSesionCaja           INT NULL,
        TipoMovimiento         VARCHAR(30) NOT NULL,
        Signo                  SMALLINT NOT NULL,
        Importe                DECIMAL(14,2) NOT NULL,
        FechaMovimiento        DATETIME2(0) NOT NULL
            CONSTRAINT DF_MovimientoFinanciero_Fecha DEFAULT (SYSDATETIME()),
        IdUsuario              INT NOT NULL,
        Origen                 VARCHAR(30) NOT NULL,
        IdOrigen               BIGINT NULL,
        Estado                 VARCHAR(20) NOT NULL
            CONSTRAINT DF_MovimientoFinanciero_Estado DEFAULT ('CONFIRMADO'),
        Observacion            VARCHAR(500) NULL,
        ClaveIdempotencia      VARCHAR(100) NOT NULL,
        GrupoOperacion         UNIQUEIDENTIFIER NULL,
        IdMovimientoReversado  BIGINT NULL,
        FechaCreacion          DATETIME2(0) NOT NULL
            CONSTRAINT DF_MovimientoFinanciero_FechaCreacion DEFAULT (SYSDATETIME()),
        CONSTRAINT PK_MovimientoFinanciero PRIMARY KEY (IdMovimientoFinanciero),
        CONSTRAINT UQ_MovimientoFinanciero_ClaveIdempotencia UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_MovimientoFinanciero_Signo CHECK (Signo IN (-1,1)),
        CONSTRAINT CK_MovimientoFinanciero_Importe CHECK (Importe > 0),
        CONSTRAINT CK_MovimientoFinanciero_Tipo CHECK
            (TipoMovimiento IN ('INGRESO','EGRESO','RETIRO','TRANSFERENCIA','GASTO',
                                'COBRO_VENTA','PAGO_COMPRA','APERTURA','CIERRE',
                                'TRASPASO','REVERSION','AJUSTE','LIQUIDACION')),
        CONSTRAINT CK_MovimientoFinanciero_Origen CHECK
            (Origen IN ('APERTURA','CIERRE','COBRO_VENTA','PAGO_COMPRA','GASTO',
                        'RETIRO','TRASPASO','TRANSFERENCIA','AJUSTE','REVERSION',
                        'MANUAL','LIQUIDACION')),
        CONSTRAINT CK_MovimientoFinanciero_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_MovimientoFinanciero_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_MovimientoFinanciero_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_MovimientoFinanciero_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario),
        CONSTRAINT FK_MovimientoFinanciero_Reversado FOREIGN KEY (IdMovimientoReversado)
            REFERENCES dbo.MovimientoFinanciero (IdMovimientoFinanciero)
    );

    CREATE INDEX IX_MovimientoFinanciero_Cuenta_Fecha
        ON dbo.MovimientoFinanciero (IdCuentaFinanciera, FechaMovimiento DESC);
    CREATE INDEX IX_MovimientoFinanciero_Sesion
        ON dbo.MovimientoFinanciero (IdSesionCaja);
    CREATE INDEX IX_MovimientoFinanciero_Origen
        ON dbo.MovimientoFinanciero (Origen, IdOrigen);
    CREATE INDEX IX_MovimientoFinanciero_Grupo
        ON dbo.MovimientoFinanciero (GrupoOperacion);
    CREATE INDEX IX_MovimientoFinanciero_Reversado
        ON dbo.MovimientoFinanciero (IdMovimientoReversado);
END;
GO

/* ----------------------------------------------------------------------------
   6. PAGOS DE VENTA (COBROS)
   La venta es el hecho comercial; el pago es el dinero efectivamente cobrado.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.PagoVenta', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PagoVenta
    (
        IdPagoVenta        INT IDENTITY(1,1) NOT NULL,
        IdVenta            INT NOT NULL,
        IdMedioPago        INT NOT NULL,
        IdCuentaFinanciera INT NOT NULL,
        IdSesionCaja       INT NULL,
        ImporteAplicado    DECIMAL(14,2) NOT NULL,
        ImporteRecibido    DECIMAL(14,2) NOT NULL,
        Vuelto             DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_PagoVenta_Vuelto DEFAULT (0),
        FechaPago          DATETIME2(0) NOT NULL
            CONSTRAINT DF_PagoVenta_Fecha DEFAULT (SYSDATETIME()),
        IdUsuario          INT NOT NULL,
        Estado             VARCHAR(20) NOT NULL
            CONSTRAINT DF_PagoVenta_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia  VARCHAR(100) NOT NULL,
        Observacion        VARCHAR(500) NULL,
        CONSTRAINT PK_PagoVenta PRIMARY KEY (IdPagoVenta),
        CONSTRAINT UQ_PagoVenta_ClaveIdempotencia UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_PagoVenta_Importe CHECK
            (ImporteAplicado > 0 AND Vuelto >= 0
             AND ImporteRecibido = ImporteAplicado + Vuelto),
        CONSTRAINT CK_PagoVenta_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_PagoVenta_Venta FOREIGN KEY (IdVenta)
            REFERENCES dbo.Venta (IdVenta),
        CONSTRAINT FK_PagoVenta_Medio FOREIGN KEY (IdMedioPago)
            REFERENCES dbo.MedioPago (IdMedioPago),
        CONSTRAINT FK_PagoVenta_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_PagoVenta_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_PagoVenta_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_PagoVenta_Venta ON dbo.PagoVenta (IdVenta, Estado);
    CREATE INDEX IX_PagoVenta_Fecha ON dbo.PagoVenta (FechaPago DESC);
END;
GO

/* ----------------------------------------------------------------------------
   7. PAGOS DE COMPRA
   Recibir mercaderia no implica pagar. Este pago no vuelve a registrar costo.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.PagoCompra', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PagoCompra
    (
        IdPagoCompra       INT IDENTITY(1,1) NOT NULL,
        IdCompra           INT NOT NULL,
        IdMedioPago        INT NOT NULL,
        IdCuentaFinanciera INT NOT NULL,
        IdSesionCaja       INT NULL,
        Importe            DECIMAL(14,2) NOT NULL,
        FechaPago          DATETIME2(0) NOT NULL
            CONSTRAINT DF_PagoCompra_Fecha DEFAULT (SYSDATETIME()),
        IdUsuario          INT NOT NULL,
        Estado             VARCHAR(20) NOT NULL
            CONSTRAINT DF_PagoCompra_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia  VARCHAR(100) NOT NULL,
        Observacion        VARCHAR(500) NULL,
        CONSTRAINT PK_PagoCompra PRIMARY KEY (IdPagoCompra),
        CONSTRAINT UQ_PagoCompra_ClaveIdempotencia UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_PagoCompra_Importe CHECK (Importe > 0),
        CONSTRAINT CK_PagoCompra_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_PagoCompra_Compra FOREIGN KEY (IdCompra)
            REFERENCES dbo.Compra (IdCompra),
        CONSTRAINT FK_PagoCompra_Medio FOREIGN KEY (IdMedioPago)
            REFERENCES dbo.MedioPago (IdMedioPago),
        CONSTRAINT FK_PagoCompra_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_PagoCompra_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_PagoCompra_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_PagoCompra_Compra ON dbo.PagoCompra (IdCompra, Estado);
    CREATE INDEX IX_PagoCompra_Fecha ON dbo.PagoCompra (FechaPago DESC);
END;
GO

/* ----------------------------------------------------------------------------
   8. CATEGORIA DE GASTO
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.CategoriaGasto', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CategoriaGasto
    (
        IdCategoriaGasto INT IDENTITY(1,1) NOT NULL,
        Nombre           VARCHAR(50) NOT NULL,
        Descripcion      VARCHAR(200) NULL,
        Activo           BIT NOT NULL
            CONSTRAINT DF_CategoriaGasto_Activo DEFAULT (1),
        CONSTRAINT PK_CategoriaGasto PRIMARY KEY (IdCategoriaGasto),
        CONSTRAINT UQ_CategoriaGasto_Nombre UNIQUE (Nombre)
    );
END;
GO

/* ----------------------------------------------------------------------------
   9. GASTOS OPERATIVOS
   No son compras de mercaderia, retiros personales ni transferencias.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.Gasto', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Gasto
    (
        IdGasto            INT IDENTITY(1,1) NOT NULL,
        IdCategoriaGasto   INT NOT NULL,
        Concepto           VARCHAR(200) NOT NULL,
        Importe            DECIMAL(14,2) NOT NULL,
        IdMedioPago        INT NOT NULL,
        IdCuentaFinanciera INT NOT NULL,
        IdSesionCaja       INT NULL,
        FechaGasto         DATETIME2(0) NOT NULL
            CONSTRAINT DF_Gasto_Fecha DEFAULT (SYSDATETIME()),
        IdUsuario          INT NOT NULL,
        Comprobante        VARCHAR(100) NULL,
        Observaciones      VARCHAR(500) NULL,
        Estado             VARCHAR(20) NOT NULL
            CONSTRAINT DF_Gasto_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia  VARCHAR(100) NOT NULL,
        CONSTRAINT PK_Gasto PRIMARY KEY (IdGasto),
        CONSTRAINT UQ_Gasto_ClaveIdempotencia UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_Gasto_Importe CHECK (Importe > 0),
        CONSTRAINT CK_Gasto_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_Gasto_Categoria FOREIGN KEY (IdCategoriaGasto)
            REFERENCES dbo.CategoriaGasto (IdCategoriaGasto),
        CONSTRAINT FK_Gasto_Medio FOREIGN KEY (IdMedioPago)
            REFERENCES dbo.MedioPago (IdMedioPago),
        CONSTRAINT FK_Gasto_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_Gasto_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_Gasto_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_Gasto_Fecha ON dbo.Gasto (FechaGasto DESC);
    CREATE INDEX IX_Gasto_Categoria ON dbo.Gasto (IdCategoriaGasto, Estado);
END;
GO

/* ----------------------------------------------------------------------------
   10. ARQUEO DE CAJA Y DETALLE
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ArqueoCaja', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ArqueoCaja
    (
        IdArqueo          INT IDENTITY(1,1) NOT NULL,
        IdSesionCaja      INT NOT NULL,
        IdUsuario         INT NOT NULL,
        Fecha             DATETIME2(0) NOT NULL
            CONSTRAINT DF_ArqueoCaja_Fecha DEFAULT (SYSDATETIME()),
        EfectivoEsperado  DECIMAL(14,2) NOT NULL,
        EfectivoContado   DECIMAL(14,2) NOT NULL,
        Diferencia        DECIMAL(14,2) NOT NULL,
        Observacion       VARCHAR(500) NULL,
        Estado            VARCHAR(20) NOT NULL
            CONSTRAINT DF_ArqueoCaja_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia VARCHAR(100) NOT NULL,
        CONSTRAINT PK_ArqueoCaja PRIMARY KEY (IdArqueo),
        CONSTRAINT UQ_ArqueoCaja_ClaveIdempotencia UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_ArqueoCaja_Importes CHECK
            (EfectivoEsperado >= 0 AND EfectivoContado >= 0
             AND Diferencia = EfectivoContado - EfectivoEsperado),
        CONSTRAINT CK_ArqueoCaja_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_ArqueoCaja_Sesion FOREIGN KEY (IdSesionCaja)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_ArqueoCaja_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_ArqueoCaja_Sesion ON dbo.ArqueoCaja (IdSesionCaja, Fecha DESC);
END;
GO

IF OBJECT_ID(N'dbo.ArqueoDetalle', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ArqueoDetalle
    (
        IdArqueoDetalle INT IDENTITY(1,1) NOT NULL,
        IdArqueo        INT NOT NULL,
        NroLinea        INT NOT NULL,
        Denominacion    DECIMAL(12,2) NOT NULL,
        Cantidad        INT NOT NULL,
        Tipo            VARCHAR(10) NOT NULL,
        Subtotal        AS (CAST(Denominacion * Cantidad AS DECIMAL(14,2))) PERSISTED,
        CONSTRAINT PK_ArqueoDetalle PRIMARY KEY (IdArqueoDetalle),
        CONSTRAINT UQ_ArqueoDetalle_Linea UNIQUE (IdArqueo, NroLinea),
        CONSTRAINT CK_ArqueoDetalle_Denominacion CHECK (Denominacion > 0),
        CONSTRAINT CK_ArqueoDetalle_Cantidad CHECK (Cantidad >= 0),
        CONSTRAINT CK_ArqueoDetalle_Tipo CHECK (Tipo IN ('BILLETE','MONEDA')),
        CONSTRAINT FK_ArqueoDetalle_Arqueo FOREIGN KEY (IdArqueo)
            REFERENCES dbo.ArqueoCaja (IdArqueo)
    );
END;
GO

/* ----------------------------------------------------------------------------
   11. MOVIMIENTOS DE CUENTA CORRIENTE DE CLIENTES
   Infraestructura para fiados y cobros posteriores sin crear otra venta.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.MovimientoCuentaCliente', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.MovimientoCuentaCliente
    (
        IdMovimientoCuentaCliente BIGINT IDENTITY(1,1) NOT NULL,
        IdCliente                 INT NOT NULL,
        IdVenta                   INT NULL,
        Tipo                      VARCHAR(20) NOT NULL,
        Signo                     SMALLINT NOT NULL,
        Importe                   DECIMAL(14,2) NOT NULL,
        Fecha                     DATETIME2(0) NOT NULL
            CONSTRAINT DF_MovimientoCuentaCliente_Fecha DEFAULT (SYSDATETIME()),
        IdUsuario                 INT NOT NULL,
        IdPagoVenta               INT NULL,
        Estado                    VARCHAR(20) NOT NULL
            CONSTRAINT DF_MovimientoCuentaCliente_Estado DEFAULT ('CONFIRMADO'),
        ClaveIdempotencia         VARCHAR(100) NOT NULL,
        Observacion               VARCHAR(500) NULL,
        CONSTRAINT PK_MovimientoCuentaCliente PRIMARY KEY (IdMovimientoCuentaCliente),
        CONSTRAINT UQ_MovimientoCuentaCliente_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_MovimientoCuentaCliente_Signo CHECK (Signo IN (-1,1)),
        CONSTRAINT CK_MovimientoCuentaCliente_Importe CHECK (Importe > 0),
        CONSTRAINT CK_MovimientoCuentaCliente_TipoSigno CHECK
        (
            (Tipo = 'DEUDA' AND Signo = 1)
            OR (Tipo IN ('PAGO','DEVOLUCION','CANCELACION') AND Signo = -1)
            OR (Tipo = 'AJUSTE')
        ),
        CONSTRAINT CK_MovimientoCuentaCliente_Estado CHECK (Estado IN ('CONFIRMADO','ANULADO')),
        CONSTRAINT FK_MovimientoCuentaCliente_Cliente FOREIGN KEY (IdCliente)
            REFERENCES dbo.Cliente (IdCliente),
        CONSTRAINT FK_MovimientoCuentaCliente_Venta FOREIGN KEY (IdVenta)
            REFERENCES dbo.Venta (IdVenta),
        CONSTRAINT FK_MovimientoCuentaCliente_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario),
        CONSTRAINT FK_MovimientoCuentaCliente_PagoVenta FOREIGN KEY (IdPagoVenta)
            REFERENCES dbo.PagoVenta (IdPagoVenta)
    );

    CREATE INDEX IX_MovimientoCuentaCliente_Cliente
        ON dbo.MovimientoCuentaCliente (IdCliente, Estado);
    CREATE INDEX IX_MovimientoCuentaCliente_Venta
        ON dbo.MovimientoCuentaCliente (IdVenta, Estado);
    CREATE INDEX IX_MovimientoCuentaCliente_Pago
        ON dbo.MovimientoCuentaCliente (IdPagoVenta);
END;
GO

/* ----------------------------------------------------------------------------
   12. LIQUIDACION DE TARJETAS
   Separa cobro bruto, comision, retenciones e importe neto acreditado.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.LiquidacionTarjeta', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.LiquidacionTarjeta
    (
        IdLiquidacionTarjeta       INT IDENTITY(1,1) NOT NULL,
        IdPagoVenta                INT NULL,
        IdCuentaOrigen             INT NOT NULL,
        IdCuentaDestino            INT NOT NULL,
        FechaCobro                 DATETIME2(0) NOT NULL,
        FechaEstimadaAcreditacion  DATE NULL,
        FechaAcreditacion          DATE NULL,
        ImporteBruto               DECIMAL(14,2) NOT NULL,
        Comision                   DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_LiquidacionTarjeta_Comision DEFAULT (0),
        Retenciones                DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_LiquidacionTarjeta_Retenciones DEFAULT (0),
        ImporteNeto                AS (CAST(ImporteBruto - Comision - Retenciones AS DECIMAL(14,2))) PERSISTED,
        Estado                     VARCHAR(20) NOT NULL
            CONSTRAINT DF_LiquidacionTarjeta_Estado DEFAULT ('PENDIENTE'),
        IdUsuario                  INT NOT NULL,
        ClaveIdempotencia          VARCHAR(100) NOT NULL,
        Observacion                VARCHAR(500) NULL,
        CONSTRAINT PK_LiquidacionTarjeta PRIMARY KEY (IdLiquidacionTarjeta),
        CONSTRAINT UQ_LiquidacionTarjeta_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_LiquidacionTarjeta_Importes CHECK
            (ImporteBruto > 0 AND Comision >= 0 AND Retenciones >= 0
             AND ImporteBruto - Comision - Retenciones > 0),
        CONSTRAINT CK_LiquidacionTarjeta_Cuentas CHECK (IdCuentaOrigen <> IdCuentaDestino),
        CONSTRAINT CK_LiquidacionTarjeta_Estado CHECK (Estado IN ('PENDIENTE','ACREDITADA','ANULADA')),
        CONSTRAINT CK_LiquidacionTarjeta_Fechas CHECK
            ((Estado = 'ACREDITADA' AND FechaAcreditacion IS NOT NULL)
             OR (Estado <> 'ACREDITADA')),
        CONSTRAINT FK_LiquidacionTarjeta_Pago FOREIGN KEY (IdPagoVenta)
            REFERENCES dbo.PagoVenta (IdPagoVenta),
        CONSTRAINT FK_LiquidacionTarjeta_Origen FOREIGN KEY (IdCuentaOrigen)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_LiquidacionTarjeta_Destino FOREIGN KEY (IdCuentaDestino)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_LiquidacionTarjeta_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_LiquidacionTarjeta_Estado
        ON dbo.LiquidacionTarjeta (Estado, FechaCobro DESC);
END;
GO

/* ----------------------------------------------------------------------------
   13. AUDITORIA FINANCIERA
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.AuditoriaFinanciera', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.AuditoriaFinanciera
    (
        IdAuditoria       BIGINT IDENTITY(1,1) NOT NULL,
        IdUsuario         INT NULL,
        Fecha             DATETIME2(0) NOT NULL
            CONSTRAINT DF_AuditoriaFinanciera_Fecha DEFAULT (SYSDATETIME()),
        TipoOperacion     VARCHAR(50) NOT NULL,
        Entidad           VARCHAR(50) NOT NULL,
        IdEntidad         VARCHAR(100) NULL,
        Accion            VARCHAR(50) NOT NULL,
        Motivo            VARCHAR(500) NULL,
        Resultado         VARCHAR(20) NOT NULL,
        Detalle           NVARCHAR(MAX) NULL,
        ClaveIdempotencia VARCHAR(100) NULL,
        CONSTRAINT PK_AuditoriaFinanciera PRIMARY KEY (IdAuditoria),
        CONSTRAINT CK_AuditoriaFinanciera_Resultado CHECK (Resultado IN ('OK','ERROR')),
        CONSTRAINT FK_AuditoriaFinanciera_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_AuditoriaFinanciera_Fecha
        ON dbo.AuditoriaFinanciera (Fecha DESC);
    CREATE INDEX IX_AuditoriaFinanciera_Entidad
        ON dbo.AuditoriaFinanciera (Entidad, IdEntidad);
END;
GO

/* ----------------------------------------------------------------------------
   14. TRASPASO FORMAL DE CAJA
   No es ingreso ni gasto. Requiere confirmacion de saliente y entrante.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.TraspasoCaja', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.TraspasoCaja
    (
        IdTraspasoCaja            INT IDENTITY(1,1) NOT NULL,
        IdCaja                    INT NOT NULL,
        IdSesionOrigen            INT NOT NULL,
        IdSesionDestino           INT NULL,
        IdUsuarioSaliente         INT NOT NULL,
        IdUsuarioEntrante         INT NOT NULL,
        Importe                   DECIMAL(14,2) NOT NULL,
        FechaHora                 DATETIME2(0) NOT NULL
            CONSTRAINT DF_TraspasoCaja_Fecha DEFAULT (SYSDATETIME()),
        Estado                    VARCHAR(20) NOT NULL
            CONSTRAINT DF_TraspasoCaja_Estado DEFAULT ('PENDIENTE'),
        ConfirmacionSaliente      BIT NOT NULL
            CONSTRAINT DF_TraspasoCaja_ConfSaliente DEFAULT (0),
        ConfirmacionEntrante      BIT NOT NULL
            CONSTRAINT DF_TraspasoCaja_ConfEntrante DEFAULT (0),
        FechaConfirmacionSaliente DATETIME2(0) NULL,
        FechaConfirmacionEntrante DATETIME2(0) NULL,
        Observacion               VARCHAR(500) NULL,
        ClaveIdempotencia         VARCHAR(100) NOT NULL,
        CONSTRAINT PK_TraspasoCaja PRIMARY KEY (IdTraspasoCaja),
        CONSTRAINT UQ_TraspasoCaja_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_TraspasoCaja_Importe CHECK (Importe > 0),
        CONSTRAINT CK_TraspasoCaja_Usuarios CHECK (IdUsuarioSaliente <> IdUsuarioEntrante),
        CONSTRAINT CK_TraspasoCaja_Estado CHECK (Estado IN ('PENDIENTE','CONFIRMADO','RECHAZADO','ANULADO')),
        CONSTRAINT CK_TraspasoCaja_ConfSaliente CHECK
            ((ConfirmacionSaliente = 0 AND FechaConfirmacionSaliente IS NULL)
             OR (ConfirmacionSaliente = 1 AND FechaConfirmacionSaliente IS NOT NULL)),
        CONSTRAINT CK_TraspasoCaja_ConfEntrante CHECK
            ((ConfirmacionEntrante = 0 AND FechaConfirmacionEntrante IS NULL)
             OR (ConfirmacionEntrante = 1 AND FechaConfirmacionEntrante IS NOT NULL)),
        CONSTRAINT CK_TraspasoCaja_Confirmado CHECK
        (
            (Estado = 'PENDIENTE' AND ConfirmacionEntrante = 0
                AND FechaConfirmacionEntrante IS NULL AND IdSesionDestino IS NULL)
            OR
            (Estado = 'CONFIRMADO' AND ConfirmacionSaliente = 1 AND ConfirmacionEntrante = 1
                AND FechaConfirmacionSaliente IS NOT NULL AND FechaConfirmacionEntrante IS NOT NULL
                AND IdSesionDestino IS NOT NULL)
            OR Estado IN ('RECHAZADO','ANULADO')
        ),
        CONSTRAINT FK_TraspasoCaja_Caja FOREIGN KEY (IdCaja)
            REFERENCES dbo.Caja (IdCaja),
        CONSTRAINT FK_TraspasoCaja_SesionOrigen FOREIGN KEY (IdSesionOrigen)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_TraspasoCaja_SesionDestino FOREIGN KEY (IdSesionDestino)
            REFERENCES dbo.SesionCaja (IdSesionCaja),
        CONSTRAINT FK_TraspasoCaja_UsuarioSaliente FOREIGN KEY (IdUsuarioSaliente)
            REFERENCES dbo.Usuario (IdUsuario),
        CONSTRAINT FK_TraspasoCaja_UsuarioEntrante FOREIGN KEY (IdUsuarioEntrante)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_TraspasoCaja_SesionOrigen
        ON dbo.TraspasoCaja (IdSesionOrigen, Estado);
    CREATE INDEX IX_TraspasoCaja_Fecha
        ON dbo.TraspasoCaja (FechaHora DESC);
END;
GO

/* ----------------------------------------------------------------------------
   14a. AJUSTES IDEMPOTENTES DE ESQUEMA
   ---------------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.SesionCaja', N'ClaveIdempotenciaCierre') IS NULL
    ALTER TABLE dbo.SesionCaja ADD ClaveIdempotenciaCierre VARCHAR(100) NULL;
GO

/* ----------------------------------------------------------------------------
   14b. INDICES (creacion idempotente; soporta re-ejecucion tras fallo parcial)
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UX_SesionCaja_ClaveCierre' AND object_id = OBJECT_ID(N'dbo.SesionCaja'))
    CREATE UNIQUE INDEX UX_SesionCaja_ClaveCierre ON dbo.SesionCaja (ClaveIdempotenciaCierre) WHERE ClaveIdempotenciaCierre IS NOT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UX_CuentaFinanciera_CajaEfectivo' AND object_id = OBJECT_ID(N'dbo.CuentaFinanciera'))
    CREATE UNIQUE INDEX UX_CuentaFinanciera_CajaEfectivo ON dbo.CuentaFinanciera (IdCaja) WHERE Tipo = 'EFECTIVO';
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UX_SesionCaja_AbiertaPorCaja' AND object_id = OBJECT_ID(N'dbo.SesionCaja'))
    CREATE UNIQUE INDEX UX_SesionCaja_AbiertaPorCaja ON dbo.SesionCaja (IdCaja) WHERE Estado = 'ABIERTA';
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UX_SesionCaja_ClaveIdempotencia' AND object_id = OBJECT_ID(N'dbo.SesionCaja'))
    CREATE UNIQUE INDEX UX_SesionCaja_ClaveIdempotencia ON dbo.SesionCaja (ClaveIdempotencia) WHERE ClaveIdempotencia IS NOT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_SesionCaja_Caja_Fecha' AND object_id = OBJECT_ID(N'dbo.SesionCaja'))
    CREATE INDEX IX_SesionCaja_Caja_Fecha ON dbo.SesionCaja (IdCaja, FechaApertura DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Cuenta_Fecha' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Cuenta_Fecha ON dbo.MovimientoFinanciero (IdCuentaFinanciera, FechaMovimiento DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Sesion' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Sesion ON dbo.MovimientoFinanciero (IdSesionCaja);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Origen' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Origen ON dbo.MovimientoFinanciero (Origen, IdOrigen);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Grupo' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Grupo ON dbo.MovimientoFinanciero (GrupoOperacion);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Reversado' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Reversado ON dbo.MovimientoFinanciero (IdMovimientoReversado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoVenta_Venta' AND object_id = OBJECT_ID(N'dbo.PagoVenta'))
    CREATE INDEX IX_PagoVenta_Venta ON dbo.PagoVenta (IdVenta, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoVenta_Fecha' AND object_id = OBJECT_ID(N'dbo.PagoVenta'))
    CREATE INDEX IX_PagoVenta_Fecha ON dbo.PagoVenta (FechaPago DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoCompra_Compra' AND object_id = OBJECT_ID(N'dbo.PagoCompra'))
    CREATE INDEX IX_PagoCompra_Compra ON dbo.PagoCompra (IdCompra, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoCompra_Fecha' AND object_id = OBJECT_ID(N'dbo.PagoCompra'))
    CREATE INDEX IX_PagoCompra_Fecha ON dbo.PagoCompra (FechaPago DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Gasto_Fecha' AND object_id = OBJECT_ID(N'dbo.Gasto'))
    CREATE INDEX IX_Gasto_Fecha ON dbo.Gasto (FechaGasto DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Gasto_Categoria' AND object_id = OBJECT_ID(N'dbo.Gasto'))
    CREATE INDEX IX_Gasto_Categoria ON dbo.Gasto (IdCategoriaGasto, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_ArqueoCaja_Sesion' AND object_id = OBJECT_ID(N'dbo.ArqueoCaja'))
    CREATE INDEX IX_ArqueoCaja_Sesion ON dbo.ArqueoCaja (IdSesionCaja, Fecha DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoCuentaCliente_Cliente' AND object_id = OBJECT_ID(N'dbo.MovimientoCuentaCliente'))
    CREATE INDEX IX_MovimientoCuentaCliente_Cliente ON dbo.MovimientoCuentaCliente (IdCliente, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoCuentaCliente_Venta' AND object_id = OBJECT_ID(N'dbo.MovimientoCuentaCliente'))
    CREATE INDEX IX_MovimientoCuentaCliente_Venta ON dbo.MovimientoCuentaCliente (IdVenta, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoCuentaCliente_Pago' AND object_id = OBJECT_ID(N'dbo.MovimientoCuentaCliente'))
    CREATE INDEX IX_MovimientoCuentaCliente_Pago ON dbo.MovimientoCuentaCliente (IdPagoVenta);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_LiquidacionTarjeta_Estado' AND object_id = OBJECT_ID(N'dbo.LiquidacionTarjeta'))
    CREATE INDEX IX_LiquidacionTarjeta_Estado ON dbo.LiquidacionTarjeta (Estado, FechaCobro DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_AuditoriaFinanciera_Fecha' AND object_id = OBJECT_ID(N'dbo.AuditoriaFinanciera'))
    CREATE INDEX IX_AuditoriaFinanciera_Fecha ON dbo.AuditoriaFinanciera (Fecha DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_AuditoriaFinanciera_Entidad' AND object_id = OBJECT_ID(N'dbo.AuditoriaFinanciera'))
    CREATE INDEX IX_AuditoriaFinanciera_Entidad ON dbo.AuditoriaFinanciera (Entidad, IdEntidad);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_TraspasoCaja_SesionOrigen' AND object_id = OBJECT_ID(N'dbo.TraspasoCaja'))
    CREATE INDEX IX_TraspasoCaja_SesionOrigen ON dbo.TraspasoCaja (IdSesionOrigen, Estado);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_TraspasoCaja_Fecha' AND object_id = OBJECT_ID(N'dbo.TraspasoCaja'))
    CREATE INDEX IX_TraspasoCaja_Fecha ON dbo.TraspasoCaja (FechaHora DESC);
GO

/* ----------------------------------------------------------------------------
   15. TRIGGERS DE INMUTABILIDAD
   Movimientos financieros, arqueos y auditoria confirmados no se actualizan
   ni eliminan. Las correcciones se hacen con movimientos compensatorios.
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.TR_MovimientoFinanciero_NoUpdateDelete', N'TR') IS NULL
BEGIN
    EXEC(N'
    CREATE TRIGGER dbo.TR_MovimientoFinanciero_NoUpdateDelete
    ON dbo.MovimientoFinanciero
    AFTER UPDATE, DELETE
    AS
    BEGIN
        SET NOCOUNT ON;
        THROW 51200, ''Los movimientos financieros confirmados son inmutables. Use un movimiento de reversion.'', 1;
    END;
    ');
END;
GO

IF OBJECT_ID(N'dbo.TR_ArqueoCaja_NoUpdateDelete', N'TR') IS NULL
BEGIN
    EXEC(N'
    CREATE TRIGGER dbo.TR_ArqueoCaja_NoUpdateDelete
    ON dbo.ArqueoCaja
    AFTER UPDATE, DELETE
    AS
    BEGIN
        SET NOCOUNT ON;
        THROW 51201, ''Los arqueos confirmados son inmutables.'', 1;
    END;
    ');
END;
GO

IF OBJECT_ID(N'dbo.TR_AuditoriaFinanciera_NoUpdateDelete', N'TR') IS NULL
BEGIN
    EXEC(N'
    CREATE TRIGGER dbo.TR_AuditoriaFinanciera_NoUpdateDelete
    ON dbo.AuditoriaFinanciera
    AFTER UPDATE, DELETE
    AS
    BEGIN
        SET NOCOUNT ON;
        THROW 51202, ''La auditoria financiera es inmutable.'', 1;
    END;
    ');
END;
GO

/* ----------------------------------------------------------------------------
   16. CATALOGOS BASE
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'EFECTIVO')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('EFECTIVO', 'Efectivo', 'EFECTIVO', 0, 1, 10);

IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'TRANSFERENCIA')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('TRANSFERENCIA', 'Transferencia bancaria', 'BANCO', 0, 1, 20);

IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'DEBITO')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('DEBITO', 'Tarjeta de debito', 'TARJETA_PENDIENTE', 1, 1, 30);

IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'CREDITO')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('CREDITO', 'Tarjeta de credito', 'TARJETA_PENDIENTE', 1, 1, 40);

IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'MERCADO_PAGO')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('MERCADO_PAGO', 'Mercado Pago', 'BILLETERA', 0, 1, 50);

IF NOT EXISTS (SELECT 1 FROM dbo.MedioPago WHERE Codigo = 'OTRO')
    INSERT INTO dbo.MedioPago (Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden)
    VALUES ('OTRO', 'Otro medio de pago', 'CUALQUIERA', 0, 1, 60);

IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'ALQUILER')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('ALQUILER', 'Alquiler del local');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'SERVICIOS')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('SERVICIOS', 'Luz, agua, internet, telefono');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'TRANSPORTE')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('TRANSPORTE', 'Fletes y traslados');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'COMISIONES')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('COMISIONES', 'Comisiones bancarias y de tarjetas');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'PUBLICIDAD')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('PUBLICIDAD', 'Marketing y publicidad');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'EMBALAJE')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('EMBALAJE', 'Bolsas, cajas y embalaje');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'SUELDOS')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('SUELDOS', 'Sueldos y cargas sociales');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'MANTENIMIENTO')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('MANTENIMIENTO', 'Mantenimiento de instalaciones y equipos');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'IMPUESTOS')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('IMPUESTOS', 'Impuestos y tasas');
IF NOT EXISTS (SELECT 1 FROM dbo.CategoriaGasto WHERE Nombre = 'OTROS')
    INSERT INTO dbo.CategoriaGasto (Nombre, Descripcion) VALUES ('OTROS', 'Otros gastos operativos');
GO

PRINT 'V10_2_1: modelo financiero creado/verificado en SIAM_TEST.';
GO
