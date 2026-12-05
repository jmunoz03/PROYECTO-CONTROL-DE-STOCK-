/* ============================================================================
   FIRME38 - ETAPA 10.4.2
   Indices de apoyo para reportes financieros - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Solo agrega indices nuevos. No modifica datos ni columnas.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Venta_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.Venta'))
    CREATE INDEX IX_Venta_Estado_Fecha ON dbo.Venta (Estado, Fecha)
        INCLUDE (Total, MedioPago, IdCliente, IdUsuario);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Gasto_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.Gasto'))
    CREATE INDEX IX_Gasto_Estado_Fecha ON dbo.Gasto (Estado, FechaGasto)
        INCLUDE (Importe, IdCategoriaGasto, IdMedioPago, IdCuentaFinanciera);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Compra_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.Compra'))
    CREATE INDEX IX_Compra_Estado_Fecha ON dbo.Compra (Estado, Fecha)
        INCLUDE (Total, IdProveedor, IdUsuario);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoCompra_Compra_Estado' AND object_id = OBJECT_ID(N'dbo.PagoCompra'))
    CREATE INDEX IX_PagoCompra_Compra_Estado ON dbo.PagoCompra (IdCompra, Estado)
        INCLUDE (Importe, FechaPago, IdMedioPago, IdCuentaFinanciera);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimientoFinanciero_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.MovimientoFinanciero'))
    CREATE INDEX IX_MovimientoFinanciero_Estado_Fecha ON dbo.MovimientoFinanciero (Estado, FechaMovimiento)
        INCLUDE (IdCuentaFinanciera, Signo, Importe, Origen, TipoMovimiento);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_DetalleVenta_Variante' AND object_id = OBJECT_ID(N'dbo.DetalleVenta'))
    CREATE INDEX IX_DetalleVenta_Variante ON dbo.DetalleVenta (IdVariante)
        INCLUDE (IdVenta, Cantidad, PrecioUnitario);
GO

PRINT 'V10_4_2: indices de reportes financieros verificados en SIAM_TEST.';
GO
