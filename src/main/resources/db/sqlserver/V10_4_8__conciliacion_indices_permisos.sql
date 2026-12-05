/* ============================================================================
   FIRME38 - ETAPA 10.4.8
   Indices de integridad global y permisos minimos - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Objetivo:
   - Preflight obligatorio: aborta si existen inconsistencias vigentes.
   - Sustituye los indices unicos por conciliacion (que permitian duplicados
     entre conciliaciones) por indices unicos GLOBALES filtrados por Vigente=1.
   - Reemplaza las restricciones de hash/clave por indices filtrados por estado
     operativo, permitiendo reutilizar claves solo tras anulacion controlada.
   - Aplica DENY INSERT/UPDATE/DELETE a firme38_app solo sobre las tablas del
     modulo de conciliacion. El acceso de escritura queda exclusivamente por los
     procedimientos almacenados (EXECUTE AS OWNER). Se conserva SELECT.
   ----------------------------------------------------------------------------
   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No ejecuta DELETE/TRUNCATE sobre datos.
   - No modifica MovimientoFinanciero, saldos ni StockActual.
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
   1. PREFLIGHT: no debe existir ninguna inconsistencia vigente.
   ---------------------------------------------------------------------------- */
DECLARE @Inconsistencias INT, @Detalle NVARCHAR(2000);

SELECT @Inconsistencias = COUNT(*) FROM dbo.vw_Fin_Conciliacion_Inconsistencias;

IF @Inconsistencias > 0
BEGIN
    SELECT @Detalle = STRING_AGG(CONVERT(NVARCHAR(400), CONCAT(Tipo, ':', Referencia)), ', ')
    FROM dbo.vw_Fin_Conciliacion_Inconsistencias;

    THROW 54190, @Detalle, 1;
END;
GO

/* ----------------------------------------------------------------------------
   2. INDICES UNICOS GLOBALES DE ITEMS (Vigente = 1)
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ConciliacionItem')
      AND name = N'UX_ConciliacionItem_Mov_Vigente'
)
BEGIN
    CREATE UNIQUE INDEX UX_ConciliacionItem_Mov_Vigente
        ON dbo.ConciliacionItem (IdMovimientoFinanciero)
        WHERE IdMovimientoFinanciero IS NOT NULL AND Vigente = 1;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ConciliacionItem')
      AND name = N'UX_ConciliacionItem_Ext_Vigente'
)
BEGIN
    CREATE UNIQUE INDEX UX_ConciliacionItem_Ext_Vigente
        ON dbo.ConciliacionItem (IdExtractoMovimiento)
        WHERE IdExtractoMovimiento IS NOT NULL AND Vigente = 1;
END;
GO

/* Eliminar los indices unicos acotados por conciliacion (permitian duplicados). */
IF EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ConciliacionItem')
      AND name = N'UX_ConciliacionItem_Mov'
)
    DROP INDEX UX_ConciliacionItem_Mov ON dbo.ConciliacionItem;
GO

IF EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ConciliacionItem')
      AND name = N'UX_ConciliacionItem_Ext'
)
    DROP INDEX UX_ConciliacionItem_Ext ON dbo.ConciliacionItem;
GO

/* ----------------------------------------------------------------------------
   3. HASH DE IMPORTACION: unico solo para importaciones vigentes (IMPORTADO)
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ExtractoImportacion')
      AND name = N'UX_ExtractoImportacion_Hash_Importado'
)
BEGIN
    CREATE UNIQUE INDEX UX_ExtractoImportacion_Hash_Importado
        ON dbo.ExtractoImportacion (IdCuentaFinanciera, HashArchivo)
        WHERE Estado = 'IMPORTADO';
END;
GO

IF EXISTS (SELECT 1 FROM sys.key_constraints WHERE name = N'UQ_ExtractoImportacion_Hash')
    ALTER TABLE dbo.ExtractoImportacion DROP CONSTRAINT UQ_ExtractoImportacion_Hash;
GO

/* ----------------------------------------------------------------------------
   4. CLAVE DE MOVIMIENTO EXTERNO: unica solo en estados operativos
   ---------------------------------------------------------------------------- */
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.ExtractoMovimiento')
      AND name = N'UX_ExtractoMovimiento_Clave_Activa'
)
BEGIN
    CREATE UNIQUE INDEX UX_ExtractoMovimiento_Clave_Activa
        ON dbo.ExtractoMovimiento (IdCuentaFinanciera, ClaveUnica)
        WHERE Estado IN ('PENDIENTE', 'CONCILIADO', 'REVISADO');
END;
GO

IF EXISTS (SELECT 1 FROM sys.key_constraints WHERE name = N'UQ_ExtractoMovimiento_Clave')
    ALTER TABLE dbo.ExtractoMovimiento DROP CONSTRAINT UQ_ExtractoMovimiento_Clave;
GO

/* ----------------------------------------------------------------------------
   5. PERMISOS: DENY DML acotado a las tablas de conciliacion
   ---------------------------------------------------------------------------- */
DENY INSERT, UPDATE, DELETE ON dbo.Conciliacion TO firme38_app;
DENY INSERT, UPDATE, DELETE ON dbo.ConciliacionItem TO firme38_app;
DENY INSERT, UPDATE, DELETE ON dbo.ConciliacionItemEvento TO firme38_app;
DENY INSERT, UPDATE, DELETE ON dbo.ExtractoImportacion TO firme38_app;
DENY INSERT, UPDATE, DELETE ON dbo.ExtractoMovimiento TO firme38_app;
DENY INSERT, UPDATE, DELETE ON dbo.ExtractoPrevisualizacion TO firme38_app;
GO

PRINT 'V10_4_8: indices globales e integridad/permisos de conciliacion aplicados en SIAM_TEST.';
GO
