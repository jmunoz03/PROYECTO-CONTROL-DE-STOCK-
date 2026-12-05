/* ============================================================================
   V10_2_11 - Reporte de alertas de stock sin ampliar permisos de tabla
   ----------------------------------------------------------------------------
   Reserva 3 de 10.2.1. El endpoint GET /api/reportes/stock/alertas fallaba con
   400 porque firme38_app no tiene SELECT sobre dbo.AlertaStock.

   Solucion: vista dbo.vw_ReporteAlertasStock (propiedad dbo, ownership chaining
   con VarianteProducto/Producto/AlertaStock) y GRANT SELECT unicamente sobre la
   vista. No se otorga SELECT/INSERT/UPDATE/DELETE sobre la tabla base ni se
   tocan db_datawriter / db_denydatawriter.

   Base: SIAM_TEST. Idempotente y re-ejecutable.
============================================================================ */
SET NOCOUNT ON;
IF DB_NAME() <> N'SIAM_TEST' THROW 54110, 'V10_2_11 solo puede aplicarse en SIAM_TEST.', 1;
GO

CREATE OR ALTER VIEW dbo.vw_ReporteAlertasStock
AS
SELECT CAST(NULL AS INT)          AS idAlerta,
       v.IdVariante,
       p.Nombre                   AS productoNombre,
       v.SKU,
       v.StockActual,
       v.StockMinimo,
       GETDATE()                  AS fecha,
       CAST(0 AS INT)             AS atendida,
       CAST('ACTUAL' AS VARCHAR(10)) AS tipo
FROM dbo.VarianteProducto v
INNER JOIN dbo.Producto p ON p.IdProducto = v.IdProducto
WHERE v.StockActual <= v.StockMinimo
UNION ALL
SELECT a.IdAlerta,
       a.IdVariante,
       p.Nombre                   AS productoNombre,
       v.SKU,
       a.StockActual,
       a.StockMinimo,
       a.Fecha,
       a.Atendida,
       CAST('HISTORICA' AS VARCHAR(10)) AS tipo
FROM dbo.AlertaStock a
INNER JOIN dbo.VarianteProducto v ON v.IdVariante = a.IdVariante
INNER JOIN dbo.Producto p ON p.IdProducto = v.IdProducto;
GO

GRANT SELECT ON OBJECT::dbo.vw_ReporteAlertasStock TO [firme38_app];
GO

PRINT 'V10_2_11: vista segura de alertas de stock aplicada en SIAM_TEST.';
GO
