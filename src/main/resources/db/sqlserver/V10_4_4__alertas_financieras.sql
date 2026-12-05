/* ============================================================================
   FIRME38 - ETAPA 10.4.4
   Alertas y control de inconsistencias - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Crea:
   - dbo.AlertaSistema
   Procedimientos:
   - SP_Fin_Alertas_Generar  (escaneo idempotente por ClaveUnica)
   - SP_Fin_Alerta_Revisar
   ----------------------------------------------------------------------------
   No elimina alertas historicas. No modifica movimientos ni saldos.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
GO

IF OBJECT_ID(N'dbo.AlertaSistema', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.AlertaSistema
    (
        IdAlerta             BIGINT IDENTITY(1,1) NOT NULL,
        Tipo                 VARCHAR(30) NOT NULL,
        Prioridad            VARCHAR(20) NOT NULL,
        Entidad              VARCHAR(50) NULL,
        IdEntidad            VARCHAR(100) NULL,
        Titulo               VARCHAR(200) NOT NULL,
        Detalle              VARCHAR(1000) NULL,
        Estado               VARCHAR(20) NOT NULL
            CONSTRAINT DF_AlertaSistema_Estado DEFAULT ('NUEVA'),
        ClaveUnica           VARCHAR(200) NOT NULL,
        FechaCreacion        DATETIME2(0) NOT NULL
            CONSTRAINT DF_AlertaSistema_Fecha DEFAULT (SYSDATETIME()),
        IdUsuarioRevision    INT NULL,
        FechaRevision        DATETIME2(0) NULL,
        ObservacionRevision  VARCHAR(500) NULL,
        CONSTRAINT PK_AlertaSistema PRIMARY KEY (IdAlerta),
        CONSTRAINT UQ_AlertaSistema_Clave UNIQUE (ClaveUnica),
        CONSTRAINT CK_AlertaSistema_Prioridad CHECK (Prioridad IN ('INFORMATIVA','ADVERTENCIA','CRITICA')),
        CONSTRAINT CK_AlertaSistema_Estado CHECK (Estado IN ('NUEVA','REVISADA')),
        CONSTRAINT FK_AlertaSistema_Usuario FOREIGN KEY (IdUsuarioRevision)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_AlertaSistema_Estado_Prioridad
        ON dbo.AlertaSistema (Estado, Prioridad, FechaCreacion DESC);
    CREATE INDEX IX_AlertaSistema_Tipo
        ON dbo.AlertaSistema (Tipo, FechaCreacion DESC);
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Alertas_Generar
    @IdUsuario INT,
    @Insertadas INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Total INT = 0;

    BEGIN TRY
        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54200, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54201, 'Solo un Administrador puede generar alertas.', 1;

        /* Diferencias de conciliacion confirmadas. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CONCILIACION', 'CRITICA', 'Conciliacion', CAST(c.IdConciliacion AS VARCHAR(100)),
               'Diferencia de conciliacion',
               CONCAT('Cuenta=', c.IdCuentaFinanciera, ';Periodo=', CONVERT(VARCHAR(10), c.FechaDesde, 23),
                      ' a ', CONVERT(VARCHAR(10), c.FechaHasta, 23), ';Diferencia=', c.Diferencia),
               CONCAT('CONC-DIF-', c.IdConciliacion)
        FROM dbo.Conciliacion c
        WHERE c.Estado = 'CONFIRMADA' AND c.Diferencia <> 0
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('CONC-DIF-', c.IdConciliacion));
        SET @Total = @Total + @@ROWCOUNT;

        /* Conciliaciones con pendientes antiguos. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CONCILIACION', 'ADVERTENCIA', 'Conciliacion', CAST(c.IdConciliacion AS VARCHAR(100)),
               'Conciliacion con movimientos pendientes',
               CONCAT('Cuenta=', c.IdCuentaFinanciera, ';Periodo=', CONVERT(VARCHAR(10), c.FechaDesde, 23),
                      ' a ', CONVERT(VARCHAR(10), c.FechaHasta, 23)),
               CONCAT('CONC-PEND-', c.IdConciliacion)
        FROM dbo.Conciliacion c
        WHERE c.Estado = 'BORRADOR'
          AND c.FechaCreacion < DATEADD(day, -7, SYSDATETIME())
          AND EXISTS (SELECT 1 FROM dbo.ConciliacionItem ci
                      WHERE ci.IdConciliacion = c.IdConciliacion AND ci.Estado = 'PENDIENTE')
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('CONC-PEND-', c.IdConciliacion));
        SET @Total = @Total + @@ROWCOUNT;

        /* Cierres de caja con diferencia. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CAJA', 'CRITICA', 'SesionCaja', CAST(s.IdSesionCaja AS VARCHAR(100)),
               'Cierre de caja con diferencia',
               CONCAT('Caja=', s.IdCaja, ';Esperado=', s.ImporteEsperado,
                      ';Contado=', s.ImporteContado, ';Diferencia=', s.Diferencia),
               CONCAT('CIERRE-DIF-', s.IdSesionCaja)
        FROM dbo.SesionCaja s
        WHERE s.Estado = 'CERRADA' AND s.Diferencia <> 0
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('CIERRE-DIF-', s.IdSesionCaja));
        SET @Total = @Total + @@ROWCOUNT;

        /* Movimientos financieros duplicados por misma clave de negocio. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CAJA', 'CRITICA', 'MovimientoFinanciero', CONCAT(m.IdCuentaFinanciera, '/', m.Origen, '/', m.IdOrigen),
               'Movimiento financiero duplicado',
               CONCAT('Cuenta=', m.IdCuentaFinanciera, ';Tipo=', m.TipoMovimiento, ';Signo=', m.Signo,
                      ';Importe=', m.Importe, ';Origen=', m.Origen, ';IdOrigen=', m.IdOrigen,
                      ';Cantidad=', COUNT(*), ';Ids=', MIN(m.IdMovimientoFinanciero), '-', MAX(m.IdMovimientoFinanciero)),
               CONCAT('MOV-DUP-', m.IdCuentaFinanciera, '-', m.TipoMovimiento, '-', m.Signo, '-',
                      CONVERT(VARCHAR(30), m.Importe), '-', m.Origen, '-', m.IdOrigen)
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdOrigen IS NOT NULL
        GROUP BY m.IdCuentaFinanciera, m.TipoMovimiento, m.Signo, m.Importe, m.Origen, m.IdOrigen
        HAVING COUNT(*) > 1
           AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a
                           WHERE a.ClaveUnica = CONCAT('MOV-DUP-', m.IdCuentaFinanciera, '-', m.TipoMovimiento, '-',
                                                      m.Signo, '-', CONVERT(VARCHAR(30), m.Importe), '-', m.Origen, '-', m.IdOrigen));
        SET @Total = @Total + @@ROWCOUNT;

        /* Traspasos pendientes antiguos o inconsistentes. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CAJA', 'ADVERTENCIA', 'TraspasoCaja', CAST(t.IdTraspasoCaja AS VARCHAR(100)),
               'Traspaso pendiente antiguo',
               CONCAT('Caja=', t.IdCaja, ';Importe=', t.Importe, ';Fecha=', CONVERT(VARCHAR(19), t.FechaHora, 120)),
               CONCAT('TRASP-PEND-', t.IdTraspasoCaja)
        FROM dbo.TraspasoCaja t
        WHERE t.Estado = 'PENDIENTE' AND t.FechaHora < DATEADD(day, -2, SYSDATETIME())
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('TRASP-PEND-', t.IdTraspasoCaja));
        SET @Total = @Total + @@ROWCOUNT;

        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'CAJA', 'CRITICA', 'TraspasoCaja', CAST(t.IdTraspasoCaja AS VARCHAR(100)),
               'Traspaso confirmado con firmas incompletas',
               CONCAT('Caja=', t.IdCaja, ';Saliente=', t.ConfirmacionSaliente, ';Entrante=', t.ConfirmacionEntrante),
               CONCAT('TRASP-INC-', t.IdTraspasoCaja)
        FROM dbo.TraspasoCaja t
        WHERE t.Estado = 'CONFIRMADO' AND (t.ConfirmacionSaliente = 0 OR t.ConfirmacionEntrante = 0)
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('TRASP-INC-', t.IdTraspasoCaja));
        SET @Total = @Total + @@ROWCOUNT;

        /* Obligaciones vencidas o proximas a vencer. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'PROVEEDOR',
               CASE WHEN DATEDIFF(day, o.FechaVencimiento, CAST(GETDATE() AS DATE)) > 30 THEN 'CRITICA' ELSE 'ADVERTENCIA' END,
               'ObligacionProveedor', CAST(o.IdObligacion AS VARCHAR(100)),
               'Obligacion vencida',
               CONCAT('Proveedor=', o.IdProveedor, ';Importe=', o.ImporteOriginal,
                      ';Vencimiento=', CONVERT(VARCHAR(10), o.FechaVencimiento, 23),
                      ';DiasAtraso=', DATEDIFF(day, o.FechaVencimiento, CAST(GETDATE() AS DATE))),
               CONCAT('OBL-VENC-', o.IdObligacion)
        FROM dbo.ObligacionProveedor o
        WHERE o.Estado NOT IN ('PAGADA','ANULADA')
          AND o.FechaVencimiento < CAST(GETDATE() AS DATE)
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('OBL-VENC-', o.IdObligacion));
        SET @Total = @Total + @@ROWCOUNT;

        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'PROVEEDOR', 'INFORMATIVA', 'ObligacionProveedor', CAST(o.IdObligacion AS VARCHAR(100)),
               'Obligacion proxima a vencer',
               CONCAT('Proveedor=', o.IdProveedor, ';Importe=', o.ImporteOriginal,
                      ';Vencimiento=', CONVERT(VARCHAR(10), o.FechaVencimiento, 23)),
               CONCAT('OBL-PROX-', o.IdObligacion)
        FROM dbo.ObligacionProveedor o
        WHERE o.Estado NOT IN ('PAGADA','ANULADA')
          AND o.FechaVencimiento BETWEEN CAST(GETDATE() AS DATE) AND DATEADD(day, 7, CAST(GETDATE() AS DATE))
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('OBL-PROX-', o.IdObligacion));
        SET @Total = @Total + @@ROWCOUNT;

        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'PROVEEDOR', 'INFORMATIVA', 'ObligacionProveedor', CAST(o.IdObligacion AS VARCHAR(100)),
               'Obligacion con informacion incompleta',
               CONCAT('Proveedor=', o.IdProveedor, ';Importe=', o.ImporteOriginal),
               CONCAT('OBL-INC-', o.IdObligacion)
        FROM dbo.ObligacionProveedor o
        WHERE o.Descripcion IS NULL AND o.Referencia IS NULL
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('OBL-INC-', o.IdObligacion));
        SET @Total = @Total + @@ROWCOUNT;

        /* Inconsistencia entre estado de obligacion y pagos registrados. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'PROVEEDOR', 'ADVERTENCIA', 'ObligacionProveedor', CAST(x.IdObligacion AS VARCHAR(100)),
               'Obligacion con saldo inconsistente',
               CONCAT('Proveedor=', x.IdProveedor, ';ImporteOriginal=', x.ImporteOriginal,
                      ';Pagado=', x.Pagado, ';EstadoGuardado=', x.Estado),
               CONCAT('OBL-SALDO-', x.IdObligacion)
        FROM (
            SELECT o.IdObligacion, o.IdProveedor, o.ImporteOriginal, o.Estado,
                   CASE WHEN o.IdCompra IS NOT NULL THEN
                       (SELECT ISNULL(SUM(pc.Importe), 0) FROM dbo.PagoCompra pc
                        WHERE pc.IdCompra = o.IdCompra AND pc.Estado = 'CONFIRMADO')
                   ELSE
                       (SELECT ISNULL(SUM(po.Importe), 0) FROM dbo.PagoObligacion po
                        WHERE po.IdObligacion = o.IdObligacion AND po.Estado = 'CONFIRMADO')
                   END AS Pagado
            FROM dbo.ObligacionProveedor o
            WHERE o.Estado <> 'ANULADA'
        ) x
        WHERE ((x.Estado = 'PAGADA' AND x.Pagado < x.ImporteOriginal)
            OR (x.Estado IN ('PENDIENTE','PARCIAL') AND x.Pagado >= x.ImporteOriginal))
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('OBL-SALDO-', x.IdObligacion));
        SET @Total = @Total + @@ROWCOUNT;

        /* Fallos recientes registrados por la auditoria segura. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'SISTEMA', 'ADVERTENCIA', 'AuditoriaFinancieraFallo', CAST(f.IdAuditoriaFallo AS VARCHAR(100)),
               'Operacion financiera rechazada',
               CONCAT('Operacion=', f.Operacion, ';Codigo=', f.CodigoError, ';Detalle=', LEFT(ISNULL(f.DetalleSeguro,''), 300)),
               CONCAT('FALLO-', f.IdAuditoriaFallo)
        FROM dbo.AuditoriaFinancieraFallo f
        WHERE f.FechaHora >= DATEADD(day, -7, SYSDATETIME())
          AND ISNULL(f.DetalleSeguro,'') NOT LIKE '%permiso%'
          AND ISNULL(f.DetalleSeguro,'') NOT LIKE '%deneg%'
          AND ISNULL(f.DetalleSeguro,'') NOT LIKE '%no autoriz%'
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('FALLO-', f.IdAuditoriaFallo));
        SET @Total = @Total + @@ROWCOUNT;

        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'SISTEMA', 'CRITICA', 'AuditoriaFinancieraFallo', CAST(f.IdAuditoriaFallo AS VARCHAR(100)),
               'Intento de operacion no autorizada',
               CONCAT('Operacion=', f.Operacion, ';Codigo=', f.CodigoError, ';Detalle=', LEFT(ISNULL(f.DetalleSeguro,''), 300)),
               CONCAT('DENEG-', f.IdAuditoriaFallo)
        FROM dbo.AuditoriaFinancieraFallo f
        WHERE f.FechaHora >= DATEADD(day, -7, SYSDATETIME())
          AND (ISNULL(f.DetalleSeguro,'') LIKE '%permiso%'
               OR ISNULL(f.DetalleSeguro,'') LIKE '%deneg%'
               OR ISNULL(f.DetalleSeguro,'') LIKE '%no autoriz%')
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema a WHERE a.ClaveUnica = CONCAT('DENEG-', f.IdAuditoriaFallo));
        SET @Total = @Total + @@ROWCOUNT;

        /* Errores registrados en AuditoriaFinanciera. */
        INSERT INTO dbo.AlertaSistema (Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, ClaveUnica)
        SELECT 'SISTEMA', 'ADVERTENCIA', 'AuditoriaFinanciera', CAST(a.IdAuditoria AS VARCHAR(100)),
               'Error de auditoria financiera',
               CONCAT('Tipo=', a.TipoOperacion, ';Entidad=', a.Entidad, ';Detalle=', LEFT(ISNULL(a.Detalle,''), 300)),
               CONCAT('AUD-ERR-', a.IdAuditoria)
        FROM dbo.AuditoriaFinanciera a
        WHERE a.Resultado = 'ERROR'
          AND a.Fecha >= DATEADD(day, -7, SYSDATETIME())
          AND NOT EXISTS (SELECT 1 FROM dbo.AlertaSistema al WHERE al.ClaveUnica = CONCAT('AUD-ERR-', a.IdAuditoria));
        SET @Total = @Total + @@ROWCOUNT;

        SET @Insertadas = @Total;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'GENERAR_ALERTAS', 'AlertaSistema', '0', 'GENERAR', 'OK',
             CONCAT('AlertasNuevas=', @Total));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Alerta_Revisar
    @IdAlerta BIGINT,
    @Observacion VARCHAR(500),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @Prioridad VARCHAR(20);

    BEGIN TRY
        IF @Observacion IS NULL OR LTRIM(RTRIM(@Observacion)) = ''
            THROW 54210, 'La observacion de revision es obligatoria.', 1;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54211, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54212, 'Solo un Administrador puede revisar alertas.', 1;

        SELECT @Estado = Estado, @Prioridad = Prioridad
        FROM dbo.AlertaSistema WITH (UPDLOCK, HOLDLOCK)
        WHERE IdAlerta = @IdAlerta;
        IF @Estado IS NULL THROW 54213, 'La alerta no existe.', 1;
        IF @Estado = 'REVISADA' RETURN;

        UPDATE dbo.AlertaSistema
        SET Estado = 'REVISADA', IdUsuarioRevision = @IdUsuario,
            FechaRevision = SYSDATETIME(), ObservacionRevision = @Observacion
        WHERE IdAlerta = @IdAlerta;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'REVISAR_ALERTA', 'AlertaSistema', CAST(@IdAlerta AS VARCHAR(100)),
             'REVISAR', 'OK', @Observacion,
             CONCAT('Prioridad=', @Prioridad, ';EstadoAnterior=', @Estado));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   PERMISOS MINIMOS
   ============================================================================ */
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.AlertaSistema') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.AlertaSistema TO firme38_app;
GO

DECLARE @Sp SYSNAME, @Sql NVARCHAR(400);
DECLARE sps CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.procedures
    WHERE schema_id = SCHEMA_ID(N'dbo') AND name IN (
        'SP_Fin_Alertas_Generar','SP_Fin_Alerta_Revisar'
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

PRINT 'V10_4_4: alertas financieras creadas/verificadas en SIAM_TEST.';
GO
