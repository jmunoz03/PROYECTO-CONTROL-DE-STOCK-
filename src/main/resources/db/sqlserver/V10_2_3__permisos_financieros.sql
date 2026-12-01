/* ============================================================================
   FIRME38 - SUBETAPA 10.2
   Permisos minimos para el usuario de aplicacion firme38_app - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   - SELECT sobre tablas financieras nuevas (lectura para endpoints).
   - EXECUTE sobre procedimientos financieros nuevos.
   - NO se concede INSERT/UPDATE/DELETE directo.
   - NO se concede db_datawriter ni se altera db_denydatawriter.
   - No se tocan permisos de tablas u objetos historicos.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
GO

DECLARE @Tabla SYSNAME;
DECLARE @Sql NVARCHAR(400);
DECLARE tablas CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.tables
    WHERE schema_id = SCHEMA_ID(N'dbo')
      AND name IN (
        'Caja','CuentaFinanciera','MedioPago','SesionCaja','MovimientoFinanciero',
        'PagoVenta','PagoCompra','CategoriaGasto','Gasto','ArqueoCaja','ArqueoDetalle',
        'MovimientoCuentaCliente','LiquidacionTarjeta','AuditoriaFinanciera','TraspasoCaja'
      )
    ORDER BY name;

OPEN tablas;
FETCH NEXT FROM tablas INTO @Tabla;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM sys.database_permissions dp
        JOIN sys.database_principals pr ON pr.principal_id = dp.grantee_principal_id
        WHERE pr.name = N'firme38_app'
          AND dp.class = 1
          AND dp.major_id = OBJECT_ID(N'dbo.' + @Tabla)
          AND dp.permission_name = N'SELECT'
          AND dp.state = N'G'
    )
    BEGIN
        SET @Sql = N'GRANT SELECT ON dbo.' + QUOTENAME(@Tabla) + N' TO firme38_app;';
        EXEC sp_executesql @Sql;
    END;
    FETCH NEXT FROM tablas INTO @Tabla;
END;
CLOSE tablas;
DEALLOCATE tablas;
GO

DECLARE @Sp SYSNAME;
DECLARE @SqlSp NVARCHAR(400);
DECLARE sps CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.procedures
    WHERE schema_id = SCHEMA_ID(N'dbo')
      AND name IN (
        'SP_Caja_CrearCaja','SP_Caja_CrearCuentaFinanciera','SP_Caja_AbrirSesion',
        'SP_Caja_CerrarSesion','SP_Caja_RegistrarMovimiento','SP_Caja_RegistrarRetiro',
        'SP_Caja_RegistrarGasto','SP_Caja_RegistrarPagoVenta','SP_Caja_RegistrarPagoCompra',
        'SP_Caja_RegistrarArqueo','SP_Caja_RegistrarTraspaso','SP_Caja_ConfirmarTraspaso',
        'SP_Caja_RechazarTraspaso','SP_Caja_ReversarMovimiento',
        'SP_Caja_RegistrarMovimientoCuentaCliente'
      )
    ORDER BY name;

OPEN sps;
FETCH NEXT FROM sps INTO @Sp;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM sys.database_permissions dp
        JOIN sys.database_principals pr ON pr.principal_id = dp.grantee_principal_id
        WHERE pr.name = N'firme38_app'
          AND dp.class = 1
          AND dp.major_id = OBJECT_ID(N'dbo.' + @Sp)
          AND dp.permission_name = N'EXECUTE'
          AND dp.state = N'G'
    )
    BEGIN
        SET @SqlSp = N'GRANT EXECUTE ON dbo.' + QUOTENAME(@Sp) + N' TO firme38_app;';
        EXEC sp_executesql @SqlSp;
    END;
    FETCH NEXT FROM sps INTO @Sp;
END;
CLOSE sps;
DEALLOCATE sps;
GO

PRINT 'V10_2_3: permisos financieros aplicados a firme38_app.';
GO

/* ----------------------------------------------------------------------------
   Verificacion: no debe existir DML directo concedido en tablas nuevas.
   ---------------------------------------------------------------------------- */
SELECT pr.name AS Principal, OBJECT_NAME(dp.major_id) AS Objeto, dp.permission_name, dp.state_desc
FROM sys.database_permissions dp
JOIN sys.database_principals pr ON pr.principal_id = dp.grantee_principal_id
WHERE pr.name = N'firme38_app'
  AND dp.class = 1
  AND dp.permission_name IN ('INSERT','UPDATE','DELETE')
  AND OBJECT_NAME(dp.major_id) IN (
        'Caja','CuentaFinanciera','MedioPago','SesionCaja','MovimientoFinanciero',
        'PagoVenta','PagoCompra','CategoriaGasto','Gasto','ArqueoCaja','ArqueoDetalle',
        'MovimientoCuentaCliente','LiquidacionTarjeta','AuditoriaFinanciera','TraspasoCaja'
  )
ORDER BY Objeto, dp.permission_name;
GO
