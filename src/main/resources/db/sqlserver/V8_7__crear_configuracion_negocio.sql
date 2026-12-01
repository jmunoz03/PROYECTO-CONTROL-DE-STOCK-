-- Etapa 8.7 - Configuración general de negocio (SIAM_TEST)
-- Script SQL Server versionado. NO ejecutar en SIAM producción.
-- Crea únicamente la tabla de configuración de negocio de Etapa 8.

IF OBJECT_ID('dbo.ConfiguracionNegocio', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.ConfiguracionNegocio (
        IdConfiguracion INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ConfiguracionNegocio PRIMARY KEY,
        NombreComercial NVARCHAR(150) NOT NULL,
        RazonSocial NVARCHAR(200) NULL,
        CUIT NVARCHAR(20) NULL,
        Direccion NVARCHAR(250) NULL,
        Telefono NVARCHAR(50) NULL,
        EmailComercial NVARCHAR(150) NULL,
        LogoUrl NVARCHAR(500) NULL,
        Moneda NVARCHAR(10) NOT NULL CONSTRAINT DF_ConfiguracionNegocio_Moneda DEFAULT ('ARS'),
        ZonaHoraria NVARCHAR(60) NOT NULL CONSTRAINT DF_ConfiguracionNegocio_ZonaHoraria DEFAULT ('America/Argentina/Buenos_Aires'),
        UmbralStockBajo INT NULL,
        TextoComprobantes NVARCHAR(500) NULL,
        PreferenciasReportes NVARCHAR(1000) NULL,
        FechaCreacion DATETIME2 NOT NULL CONSTRAINT DF_ConfiguracionNegocio_FechaCreacion DEFAULT (SYSDATETIME()),
        FechaModificacion DATETIME2 NOT NULL CONSTRAINT DF_ConfiguracionNegocio_FechaModificacion DEFAULT (SYSDATETIME()),
        UsuarioModificacionId INT NULL,
        CONSTRAINT FK_ConfiguracionNegocio_Usuario FOREIGN KEY (UsuarioModificacionId) REFERENCES dbo.Usuario(IdUsuario),
        CONSTRAINT CK_ConfiguracionNegocio_Umbral CHECK (UmbralStockBajo IS NULL OR UmbralStockBajo >= 0),
        CONSTRAINT CK_ConfiguracionNegocio_Moneda CHECK (LEN(LTRIM(RTRIM(Moneda))) > 0)
    );

    CREATE INDEX IX_ConfiguracionNegocio_FechaModificacion ON dbo.ConfiguracionNegocio(FechaModificacion DESC);
END
