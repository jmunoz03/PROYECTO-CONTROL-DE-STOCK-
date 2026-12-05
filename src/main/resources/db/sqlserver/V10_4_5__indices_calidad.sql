/* ============================================================================
   FIRME38 - ETAPA 10.4.5
   Indices de calidad y rendimiento - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Solo agrega indices nuevos sobre objetos de la etapa 10.4.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_AlertaSistema_Nueva' AND object_id = OBJECT_ID(N'dbo.AlertaSistema'))
    CREATE INDEX IX_AlertaSistema_Nueva ON dbo.AlertaSistema (Prioridad, FechaCreacion DESC)
        WHERE Estado = 'NUEVA';
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_PagoObligacion_Cuenta_Fecha' AND object_id = OBJECT_ID(N'dbo.PagoObligacion'))
    CREATE INDEX IX_PagoObligacion_Cuenta_Fecha ON dbo.PagoObligacion (IdCuentaFinanciera, FechaPago DESC)
        INCLUDE (Importe, IdObligacion, Estado);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_ObligacionProveedor_Estado_Vencimiento' AND object_id = OBJECT_ID(N'dbo.ObligacionProveedor'))
    CREATE INDEX IX_ObligacionProveedor_Estado_Vencimiento ON dbo.ObligacionProveedor (Estado, FechaVencimiento)
        INCLUDE (IdProveedor, ImporteOriginal, IdCompra);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Conciliacion_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.Conciliacion'))
    CREATE INDEX IX_Conciliacion_Estado_Fecha ON dbo.Conciliacion (Estado, FechaCreacion DESC)
        INCLUDE (IdCuentaFinanciera, Diferencia);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_ExtractoMovimiento_Estado_Fecha' AND object_id = OBJECT_ID(N'dbo.ExtractoMovimiento'))
    CREATE INDEX IX_ExtractoMovimiento_Estado_Fecha ON dbo.ExtractoMovimiento (Estado, Fecha)
        INCLUDE (IdCuentaFinanciera, Importe, Signo);
GO

PRINT 'V10_4_5: indices de calidad verificados en SIAM_TEST.';
GO
