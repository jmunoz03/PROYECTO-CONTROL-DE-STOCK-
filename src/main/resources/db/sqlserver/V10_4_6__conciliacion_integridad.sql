/* ============================================================================
   FIRME38 - ETAPA 10.4.6
   Integridad del modulo de conciliaciones - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Implementa:
   - Vigencia logica de ConciliacionItem (Vigente, FechaBaja, IdUsuarioBaja,
     MotivoBaja) sin eliminar historicos.
   - Datos completos de anulacion en Conciliacion y ExtractoImportacion.
   - Datos de baja en ExtractoMovimiento.
   - Tabla append-only ConciliacionItemEvento.
   - Triggers set-based de auditoria, transiciones y anti-borrado.
   - Vista de diagnostico de inconsistencias.
   ----------------------------------------------------------------------------
   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No modifica MovimientoFinanciero, saldos ni StockActual.
   - No ejecuta DELETE/TRUNCATE/DROP sobre datos historicos.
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
   1. COLUMNAS DE VIGENCIA Y BAJA
   ---------------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.ConciliacionItem', N'Vigente') IS NULL
BEGIN
    ALTER TABLE dbo.ConciliacionItem
        ADD Vigente BIT NOT NULL
            CONSTRAINT DF_ConciliacionItem_Vigente DEFAULT (1) WITH VALUES;
END;
GO

IF COL_LENGTH(N'dbo.ConciliacionItem', N'FechaBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ConciliacionItem ADD FechaBaja DATETIME2(0) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ConciliacionItem', N'IdUsuarioBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ConciliacionItem ADD IdUsuarioBaja INT NULL;
END;
GO

IF COL_LENGTH(N'dbo.ConciliacionItem', N'MotivoBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ConciliacionItem ADD MotivoBaja VARCHAR(500) NULL;
END;
GO

IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_ConciliacionItem_UsuarioBaja')
BEGIN
    ALTER TABLE dbo.ConciliacionItem
        ADD CONSTRAINT FK_ConciliacionItem_UsuarioBaja
            FOREIGN KEY (IdUsuarioBaja) REFERENCES dbo.Usuario (IdUsuario);
END;
GO

IF COL_LENGTH(N'dbo.Conciliacion', N'FechaAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.Conciliacion ADD FechaAnulacion DATETIME2(0) NULL;
END;
GO

IF COL_LENGTH(N'dbo.Conciliacion', N'IdUsuarioAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.Conciliacion ADD IdUsuarioAnulacion INT NULL;
END;
GO

IF COL_LENGTH(N'dbo.Conciliacion', N'MotivoAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.Conciliacion ADD MotivoAnulacion VARCHAR(500) NULL;
END;
GO

IF COL_LENGTH(N'dbo.Conciliacion', N'ClaveAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.Conciliacion ADD ClaveAnulacion VARCHAR(100) NULL;
END;
GO

IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Conciliacion_UsuarioAnulacion')
BEGIN
    ALTER TABLE dbo.Conciliacion
        ADD CONSTRAINT FK_Conciliacion_UsuarioAnulacion
            FOREIGN KEY (IdUsuarioAnulacion) REFERENCES dbo.Usuario (IdUsuario);
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'FechaAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD FechaAnulacion DATETIME2(0) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'IdUsuarioAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD IdUsuarioAnulacion INT NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'MotivoAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD MotivoAnulacion VARCHAR(500) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoImportacion', N'ClaveAnulacion') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoImportacion ADD ClaveAnulacion VARCHAR(100) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoMovimiento', N'FechaBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoMovimiento ADD FechaBaja DATETIME2(0) NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoMovimiento', N'IdUsuarioBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoMovimiento ADD IdUsuarioBaja INT NULL;
END;
GO

IF COL_LENGTH(N'dbo.ExtractoMovimiento', N'MotivoBaja') IS NULL
BEGIN
    ALTER TABLE dbo.ExtractoMovimiento ADD MotivoBaja VARCHAR(500) NULL;
END;
GO

/* Ampliar el catalogo de estados de extractos para la anulacion controlada. */
IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_ExtractoMovimiento_Estado'
      AND OBJECT_DEFINITION(object_id) NOT LIKE N'%ANULADO%'
)
BEGIN
    ALTER TABLE dbo.ExtractoMovimiento DROP CONSTRAINT CK_ExtractoMovimiento_Estado;
END;
GO

IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_ExtractoMovimiento_Estado')
BEGIN
    ALTER TABLE dbo.ExtractoMovimiento
        ADD CONSTRAINT CK_ExtractoMovimiento_Estado
            CHECK (Estado IN ('PENDIENTE','CONCILIADO','REVISADO','ANULADO'));
END;
GO

/* ----------------------------------------------------------------------------
   2. TABLA APPEND-ONLY DE EVENTOS DE ITEM
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ConciliacionItemEvento', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ConciliacionItemEvento
    (
        IdEvento              BIGINT IDENTITY(1,1) NOT NULL,
        IdConciliacionItem    BIGINT NOT NULL,
        IdConciliacion        INT NOT NULL,
        TipoEvento            VARCHAR(30) NOT NULL,
        EstadoAnterior        VARCHAR(20) NULL,
        EstadoNuevo           VARCHAR(20) NULL,
        IdMovimientoFinanciero BIGINT NULL,
        IdExtractoMovimiento  BIGINT NULL,
        IdUsuario             INT NULL,
        Fecha                 DATETIME2(0) NOT NULL
            CONSTRAINT DF_ConciliacionItemEvento_Fecha DEFAULT (SYSDATETIME()),
        Motivo                VARCHAR(500) NULL,
        Detalle               NVARCHAR(1000) NULL,
        ClaveIdempotencia     VARCHAR(100) NULL,
        CONSTRAINT PK_ConciliacionItemEvento PRIMARY KEY (IdEvento),
        CONSTRAINT FK_ConciliacionItemEvento_Item FOREIGN KEY (IdConciliacionItem)
            REFERENCES dbo.ConciliacionItem (IdConciliacionItem),
        CONSTRAINT FK_ConciliacionItemEvento_Conciliacion FOREIGN KEY (IdConciliacion)
            REFERENCES dbo.Conciliacion (IdConciliacion),
        CONSTRAINT FK_ConciliacionItemEvento_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_ConciliacionItemEvento_Item
        ON dbo.ConciliacionItemEvento (IdConciliacionItem, Fecha);
    CREATE INDEX IX_ConciliacionItemEvento_Conciliacion
        ON dbo.ConciliacionItemEvento (IdConciliacion, Fecha);
END;
GO

/* Evento inicial para items historicos (no cambia datos de negocio). */
INSERT INTO dbo.ConciliacionItemEvento
    (IdConciliacionItem, IdConciliacion, TipoEvento, EstadoAnterior, EstadoNuevo,
     IdMovimientoFinanciero, IdExtractoMovimiento, IdUsuario, Fecha, Motivo, Detalle)
SELECT ci.IdConciliacionItem, ci.IdConciliacion, 'ALTA_HISTORICA', NULL, ci.Estado,
       ci.IdMovimientoFinanciero, ci.IdExtractoMovimiento,
       ISNULL(ci.IdUsuario, c.IdUsuario),
       ISNULL(ci.FechaActualizacion, c.FechaCreacion),
       'Evento inicial generado por la migracion V10_4_6.',
       CONCAT('Origen=SIAM_TEST;Vigente=', ci.Vigente)
FROM dbo.ConciliacionItem ci
INNER JOIN dbo.Conciliacion c ON c.IdConciliacion = ci.IdConciliacion
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ConciliacionItemEvento e
    WHERE e.IdConciliacionItem = ci.IdConciliacionItem
);
GO

/* ----------------------------------------------------------------------------
   3. TRIGGERS DE AUDITORIA Y TRANSICIONES (SET-BASED)
   ---------------------------------------------------------------------------- */

CREATE OR ALTER TRIGGER dbo.TR_ConciliacionItem_Evento_AI
ON dbo.ConciliacionItem
AFTER INSERT
AS
BEGIN
    SET NOCOUNT ON;

    INSERT INTO dbo.ConciliacionItemEvento
        (IdConciliacionItem, IdConciliacion, TipoEvento, EstadoAnterior, EstadoNuevo,
         IdMovimientoFinanciero, IdExtractoMovimiento, IdUsuario, Fecha, Motivo, Detalle)
    SELECT i.IdConciliacionItem, i.IdConciliacion, 'ALTA', NULL, i.Estado,
           i.IdMovimientoFinanciero, i.IdExtractoMovimiento,
           ISNULL(i.IdUsuario, c.IdUsuario), SYSDATETIME(), i.Motivo,
           CONCAT('Vigente=', i.Vigente)
    FROM inserted i
    INNER JOIN dbo.Conciliacion c ON c.IdConciliacion = i.IdConciliacion
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.ConciliacionItemEvento e
        WHERE e.IdConciliacionItem = i.IdConciliacionItem
          AND e.TipoEvento = 'ALTA'
    );
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ConciliacionItem_Evento_AU
ON dbo.ConciliacionItem
AFTER UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    INSERT INTO dbo.ConciliacionItemEvento
        (IdConciliacionItem, IdConciliacion, TipoEvento, EstadoAnterior, EstadoNuevo,
         IdMovimientoFinanciero, IdExtractoMovimiento, IdUsuario, Fecha, Motivo, Detalle)
    SELECT i.IdConciliacionItem, i.IdConciliacion,
           CASE
               WHEN i.Vigente = 0 AND d.Vigente = 1 THEN 'BAJA'
               WHEN i.Estado <> d.Estado THEN 'CAMBIO_ESTADO'
               WHEN ISNULL(i.IdMovimientoFinanciero, -1) <> ISNULL(d.IdMovimientoFinanciero, -1)
                 OR ISNULL(i.IdExtractoMovimiento, -1) <> ISNULL(d.IdExtractoMovimiento, -1) THEN 'REVINCULACION'
               ELSE 'ACTUALIZACION'
           END,
           d.Estado, i.Estado,
           CASE WHEN i.Vigente = 0 THEN d.IdMovimientoFinanciero ELSE i.IdMovimientoFinanciero END,
           CASE WHEN i.Vigente = 0 THEN d.IdExtractoMovimiento ELSE i.IdExtractoMovimiento END,
           ISNULL(i.IdUsuarioBaja, i.IdUsuario),
           COALESCE(i.FechaBaja, i.FechaActualizacion, SYSDATETIME()),
           COALESCE(i.MotivoBaja, i.Motivo),
           CONCAT('Vigente=', d.Vigente, '->', i.Vigente,
                  ';Estado=', d.Estado, '->', i.Estado,
                  ';Movimiento=', ISNULL(CONVERT(VARCHAR(20), i.IdMovimientoFinanciero), 'NULL'),
                  ';Extracto=', ISNULL(CONVERT(VARCHAR(20), i.IdExtractoMovimiento), 'NULL'))
    FROM inserted i
    INNER JOIN deleted d ON d.IdConciliacionItem = i.IdConciliacionItem
    WHERE i.Vigente <> d.Vigente
       OR i.Estado <> d.Estado
       OR ISNULL(i.IdMovimientoFinanciero, -1) <> ISNULL(d.IdMovimientoFinanciero, -1)
       OR ISNULL(i.IdExtractoMovimiento, -1) <> ISNULL(d.IdExtractoMovimiento, -1);
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ConciliacionItem_Proteger
ON dbo.ConciliacionItem
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    /* Un item vigente no puede existir dentro de una conciliacion anulada. */
    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN dbo.Conciliacion c ON c.IdConciliacion = i.IdConciliacion
        WHERE i.Vigente = 1 AND c.Estado = 'ANULADA'
    )
    BEGIN
        THROW 54210, 'No se pueden crear ni mantener items vigentes en una conciliacion ANULADA.', 1;
    END;

    /* Toda baja logica debe registrar responsable y motivo. */
    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdConciliacionItem = i.IdConciliacionItem
        WHERE i.Vigente = 0 AND d.Vigente = 1
          AND (i.MotivoBaja IS NULL OR LTRIM(RTRIM(i.MotivoBaja)) = '' OR i.IdUsuarioBaja IS NULL OR i.FechaBaja IS NULL)
    )
    BEGIN
        THROW 54211, 'Toda baja de item debe registrar FechaBaja, IdUsuarioBaja y MotivoBaja.', 1;
    END;

    /* Un item confirmado o anulado no puede revincularse ni cambiar de estado. */
    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdConciliacionItem = i.IdConciliacionItem
        INNER JOIN dbo.Conciliacion c ON c.IdConciliacion = i.IdConciliacion
        WHERE c.Estado IN ('CONFIRMADA', 'ANULADA')
          AND d.Vigente = 1 AND i.Vigente = 1
          AND (ISNULL(i.IdMovimientoFinanciero, -1) <> ISNULL(d.IdMovimientoFinanciero, -1)
            OR ISNULL(i.IdExtractoMovimiento, -1) <> ISNULL(d.IdExtractoMovimiento, -1)
            OR i.Estado <> d.Estado)
    )
    BEGIN
        THROW 54212, 'Un item de una conciliacion CONFIRMADA o ANULADA no puede revincularse ni cambiar de estado.', 1;
    END;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_Conciliacion_Proteger
ON dbo.Conciliacion
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF EXISTS (
        SELECT 1 FROM inserted
        WHERE Estado = 'ANULADA'
          AND (MotivoAnulacion IS NULL OR LTRIM(RTRIM(MotivoAnulacion)) = ''
               OR IdUsuarioAnulacion IS NULL OR ClaveAnulacion IS NULL OR FechaAnulacion IS NULL)
    )
    BEGIN
        THROW 54220, 'La anulacion de cabecera requiere FechaAnulacion, IdUsuarioAnulacion, MotivoAnulacion y ClaveAnulacion.', 1;
    END;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdConciliacion = i.IdConciliacion
        WHERE d.Estado = 'ANULADA' AND i.Estado <> 'ANULADA'
    )
    BEGIN
        THROW 54221, 'Una conciliacion ANULADA no puede volver a otro estado.', 1;
    END;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdConciliacion = i.IdConciliacion
        WHERE d.Estado IN ('CONFIRMADA', 'ANULADA')
          AND (i.IdCuentaFinanciera <> d.IdCuentaFinanciera
            OR i.FechaDesde <> d.FechaDesde
            OR i.FechaHasta <> d.FechaHasta
            OR i.SaldoInicialInformado <> d.SaldoInicialInformado
            OR i.SaldoFinalInformado <> d.SaldoFinalInformado
            OR i.ClaveIdempotencia <> d.ClaveIdempotencia)
    )
    BEGIN
        THROW 54222, 'Los datos financieros de una conciliacion CONFIRMADA o ANULADA son inmutables.', 1;
    END;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        WHERE i.Estado = 'ANULADA'
          AND EXISTS (
              SELECT 1 FROM dbo.ConciliacionItem ci
              WHERE ci.IdConciliacion = i.IdConciliacion AND ci.Vigente = 1
          )
    )
    BEGIN
        THROW 54223, 'Debe dar de baja todos los items antes de marcar la cabecera como ANULADA.', 1;
    END;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ExtractoImportacion_Proteger
ON dbo.ExtractoImportacion
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF EXISTS (
        SELECT 1 FROM inserted
        WHERE Estado = 'ANULADO'
          AND (MotivoAnulacion IS NULL OR LTRIM(RTRIM(MotivoAnulacion)) = ''
               OR IdUsuarioAnulacion IS NULL OR ClaveAnulacion IS NULL OR FechaAnulacion IS NULL)
    )
    BEGIN
        THROW 54230, 'La anulacion de importacion requiere FechaAnulacion, IdUsuarioAnulacion, MotivoAnulacion y ClaveAnulacion.', 1;
    END;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdImportacion = i.IdImportacion
        WHERE d.Estado = 'ANULADO' AND i.Estado <> 'ANULADO'
    )
    BEGIN
        THROW 54231, 'Una importacion ANULADA no puede volver a IMPORTADO.', 1;
    END;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdImportacion = i.IdImportacion
        WHERE i.IdCuentaFinanciera <> d.IdCuentaFinanciera
           OR i.HashArchivo <> d.HashArchivo
           OR i.ClaveIdempotencia <> d.ClaveIdempotencia
    )
    BEGIN
        THROW 54232, 'La cuenta, el hash y la clave de una importacion son inmutables.', 1;
    END;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ExtractoMovimiento_Proteger
ON dbo.ExtractoMovimiento
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON d.IdExtractoMovimiento = i.IdExtractoMovimiento
        WHERE i.IdImportacion <> d.IdImportacion
           OR i.IdCuentaFinanciera <> d.IdCuentaFinanciera
           OR i.NroFila <> d.NroFila
           OR i.Fecha <> d.Fecha
           OR i.Importe <> d.Importe
           OR i.Signo <> d.Signo
           OR i.ClaveUnica <> d.ClaveUnica
    )
    BEGIN
        THROW 54240, 'Los datos de un movimiento de extracto son inmutables; solo puede cambiar su estado.', 1;
    END;
END;
GO

/* ----------------------------------------------------------------------------
   4. ANTI-BORRADO (protege historicos incluso frente a dbo)
   ---------------------------------------------------------------------------- */

CREATE OR ALTER TRIGGER dbo.TR_Conciliacion_NoDelete
ON dbo.Conciliacion INSTEAD OF DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54250, 'Prohibido eliminar conciliaciones. Use la anulacion controlada con auditoria.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ConciliacionItem_NoDelete
ON dbo.ConciliacionItem INSTEAD OF DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54251, 'Prohibido eliminar items de conciliacion. Use la baja logica con auditoria.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ConciliacionItemEvento_AppendOnly
ON dbo.ConciliacionItemEvento INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54252, 'Los eventos de conciliacion son append-only: prohibido modificarlos o eliminarlos.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ExtractoImportacion_NoDelete
ON dbo.ExtractoImportacion INSTEAD OF DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54253, 'Prohibido eliminar importaciones de extractos. Use la anulacion controlada.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_ExtractoMovimiento_NoDelete
ON dbo.ExtractoMovimiento INSTEAD OF DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54254, 'Prohibido eliminar movimientos de extracto.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.TR_AuditoriaFinanciera_NoDelete
ON dbo.AuditoriaFinanciera INSTEAD OF DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 54255, 'Prohibido eliminar auditoria financiera.', 1;
END;
GO

/* ----------------------------------------------------------------------------
   5. VISTA DE DIAGNOSTICO
   ---------------------------------------------------------------------------- */
CREATE OR ALTER VIEW dbo.vw_Fin_Conciliacion_Inconsistencias
AS
SELECT
    'ITEM_MOV_DUPLICADO' AS Tipo,
    CONVERT(NVARCHAR(200), ci.IdMovimientoFinanciero) AS Referencia,
    CONVERT(NVARCHAR(400), CONCAT('Movimiento ', ci.IdMovimientoFinanciero, ' vigente en ', COUNT(*), ' items')) AS Detalle,
    CONVERT(INT, COUNT(*)) AS Cantidad
FROM dbo.ConciliacionItem ci
WHERE ci.Vigente = 1 AND ci.IdMovimientoFinanciero IS NOT NULL
GROUP BY ci.IdMovimientoFinanciero
HAVING COUNT(*) > 1

UNION ALL

SELECT
    'ITEM_EXT_DUPLICADO',
    CONVERT(NVARCHAR(200), ci.IdExtractoMovimiento),
    CONVERT(NVARCHAR(400), CONCAT('Extracto ', ci.IdExtractoMovimiento, ' vigente en ', COUNT(*), ' items')),
    CONVERT(INT, COUNT(*))
FROM dbo.ConciliacionItem ci
WHERE ci.Vigente = 1 AND ci.IdExtractoMovimiento IS NOT NULL
GROUP BY ci.IdExtractoMovimiento
HAVING COUNT(*) > 1

UNION ALL

SELECT
    'ITEM_VIGENTE_EN_ANULADA',
    CONVERT(NVARCHAR(200), c.IdConciliacion),
    CONVERT(NVARCHAR(400), CONCAT('Conciliacion ', c.IdConciliacion, ' ANULADA conserva items vigentes')),
    CONVERT(INT, COUNT(*))
FROM dbo.Conciliacion c
INNER JOIN dbo.ConciliacionItem ci ON ci.IdConciliacion = c.IdConciliacion AND ci.Vigente = 1
WHERE c.Estado = 'ANULADA'
GROUP BY c.IdConciliacion

UNION ALL

SELECT
    'PERIODO_SUPERPUESTO',
    CONVERT(NVARCHAR(200), CONCAT(a.IdConciliacion, '-', b.IdConciliacion)),
    CONVERT(NVARCHAR(400), CONCAT('Conciliaciones ', a.IdConciliacion, ' y ', b.IdConciliacion,
        ' se superponen en la cuenta ', a.IdCuentaFinanciera)),
    1
FROM dbo.Conciliacion a
INNER JOIN dbo.Conciliacion b
    ON b.IdCuentaFinanciera = a.IdCuentaFinanciera
   AND b.IdConciliacion > a.IdConciliacion
   AND b.Estado IN ('BORRADOR', 'CONFIRMADA')
WHERE a.Estado IN ('BORRADOR', 'CONFIRMADA')
  AND a.FechaDesde <= b.FechaHasta
  AND a.FechaHasta >= b.FechaDesde

UNION ALL

SELECT
    'ITEM_BAJA_SIN_EVENTO',
    CONVERT(NVARCHAR(200), ci.IdConciliacionItem),
    CONVERT(NVARCHAR(400), 'Item dado de baja sin evento BAJA registrado'),
    1
FROM dbo.ConciliacionItem ci
WHERE ci.Vigente = 0
  AND NOT EXISTS (
      SELECT 1 FROM dbo.ConciliacionItemEvento e
      WHERE e.IdConciliacionItem = ci.IdConciliacionItem AND e.TipoEvento = 'BAJA'
  )

UNION ALL

SELECT
    'ITEM_BAJA_SIN_MOTIVO',
    CONVERT(NVARCHAR(200), ci.IdConciliacionItem),
    CONVERT(NVARCHAR(400), 'Item dado de baja sin motivo o usuario responsable'),
    1
FROM dbo.ConciliacionItem ci
WHERE ci.Vigente = 0
  AND (ci.MotivoBaja IS NULL OR LTRIM(RTRIM(ci.MotivoBaja)) = '' OR ci.IdUsuarioBaja IS NULL)

UNION ALL

SELECT
    'ITEM_CUENTA_INCONSISTENTE',
    CONVERT(NVARCHAR(200), ci.IdConciliacionItem),
    CONVERT(NVARCHAR(400), CONCAT('Item ', ci.IdConciliacionItem, ' referencia movimientos de otra cuenta')),
    1
FROM dbo.ConciliacionItem ci
INNER JOIN dbo.Conciliacion c ON c.IdConciliacion = ci.IdConciliacion
LEFT JOIN dbo.MovimientoFinanciero m ON m.IdMovimientoFinanciero = ci.IdMovimientoFinanciero
LEFT JOIN dbo.ExtractoMovimiento e ON e.IdExtractoMovimiento = ci.IdExtractoMovimiento
WHERE (m.IdCuentaFinanciera IS NOT NULL AND m.IdCuentaFinanciera <> c.IdCuentaFinanciera)
   OR (e.IdCuentaFinanciera IS NOT NULL AND e.IdCuentaFinanciera <> c.IdCuentaFinanciera)

UNION ALL

SELECT
    'EXTRACTO_CLAVE_DUPLICADA',
    CONVERT(NVARCHAR(200), e.IdCuentaFinanciera),
    CONVERT(NVARCHAR(400), CONCAT('Clave ', e.ClaveUnica, ' repetida ', COUNT(*), ' veces en cuenta ', e.IdCuentaFinanciera)),
    CONVERT(INT, COUNT(*))
FROM dbo.ExtractoMovimiento e
WHERE e.Estado IN ('PENDIENTE', 'CONCILIADO', 'REVISADO')
GROUP BY e.IdCuentaFinanciera, e.ClaveUnica
HAVING COUNT(*) > 1

UNION ALL

SELECT
    'IMPORTACION_HASH_DUPLICADA',
    CONVERT(NVARCHAR(200), i.IdCuentaFinanciera),
    CONVERT(NVARCHAR(400), CONCAT('Hash ', i.HashArchivo, ' repetido ', COUNT(*), ' veces en cuenta ', i.IdCuentaFinanciera)),
    CONVERT(INT, COUNT(*))
FROM dbo.ExtractoImportacion i
WHERE i.Estado = 'IMPORTADO'
GROUP BY i.IdCuentaFinanciera, i.HashArchivo
HAVING COUNT(*) > 1;
GO

PRINT 'V10_4_6: integridad, eventos y protecciones de conciliacion aplicadas en SIAM_TEST.';
GO
