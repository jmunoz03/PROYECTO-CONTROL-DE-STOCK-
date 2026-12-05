/* ============================================================================
   FIRME38 - ETAPA 10.4.1
   Conciliacion financiera - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Crea:
   - dbo.Conciliacion            (cabecera de conciliacion por cuenta/periodo)
   - dbo.ExtractoImportacion     (lote de extracto externo importado)
   - dbo.ExtractoMovimiento      (movimientos externos del extracto)
   - dbo.ConciliacionItem        (vinculo interno/externo y pendientes)
   Procedimientos:
   - SP_Fin_Conciliacion_Crear / Confirmar / Asociar / Desasociar / Revisar
   - SP_Fin_Extracto_Importar    (importacion atomica desde JSON)
   ----------------------------------------------------------------------------
   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No modifica tablas historicas existentes.
   - Solo crea objetos nuevos y otorga SELECT/EXECUTE minimos a firme38_app.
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
   1. CABECERA DE CONCILIACION
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.Conciliacion', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Conciliacion
    (
        IdConciliacion        INT IDENTITY(1,1) NOT NULL,
        IdCuentaFinanciera    INT NOT NULL,
        FechaDesde            DATE NOT NULL,
        FechaHasta            DATE NOT NULL,
        SaldoInicialInformado DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_Conciliacion_SaldoInicial DEFAULT (0),
        SaldoFinalInformado   DECIMAL(14,2) NOT NULL
            CONSTRAINT DF_Conciliacion_SaldoFinal DEFAULT (0),
        SaldoEsperado         DECIMAL(14,2) NULL,
        Diferencia            DECIMAL(14,2) NULL,
        Estado                VARCHAR(20) NOT NULL
            CONSTRAINT DF_Conciliacion_Estado DEFAULT ('BORRADOR'),
        Observaciones         VARCHAR(500) NULL,
        IdUsuario             INT NOT NULL,
        FechaCreacion         DATETIME2(0) NOT NULL
            CONSTRAINT DF_Conciliacion_FechaCreacion DEFAULT (SYSDATETIME()),
        FechaConfirmacion     DATETIME2(0) NULL,
        ClaveIdempotencia     VARCHAR(100) NOT NULL,
        ClaveConfirmacion     VARCHAR(100) NULL,
        CONSTRAINT PK_Conciliacion PRIMARY KEY (IdConciliacion),
        CONSTRAINT UQ_Conciliacion_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT CK_Conciliacion_Fechas CHECK (FechaDesde <= FechaHasta),
        CONSTRAINT CK_Conciliacion_Estado CHECK (Estado IN ('BORRADOR','CONFIRMADA','ANULADA')),
        CONSTRAINT FK_Conciliacion_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_Conciliacion_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_Conciliacion_Cuenta_Fecha
        ON dbo.Conciliacion (IdCuentaFinanciera, FechaHasta DESC);
    CREATE UNIQUE INDEX UX_Conciliacion_ClaveConfirmacion
        ON dbo.Conciliacion (ClaveConfirmacion)
        WHERE ClaveConfirmacion IS NOT NULL;
END;
GO

/* ----------------------------------------------------------------------------
   2. LOTE DE EXTRACTO EXTERNO
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ExtractoImportacion', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ExtractoImportacion
    (
        IdImportacion      INT IDENTITY(1,1) NOT NULL,
        IdCuentaFinanciera INT NOT NULL,
        NombreArchivo      VARCHAR(200) NOT NULL,
        HashArchivo        CHAR(64) NOT NULL,
        FilasTotal         INT NOT NULL CONSTRAINT DF_ExtractoImportacion_Total DEFAULT (0),
        FilasValidas       INT NOT NULL CONSTRAINT DF_ExtractoImportacion_Validas DEFAULT (0),
        FilasError         INT NOT NULL CONSTRAINT DF_ExtractoImportacion_Error DEFAULT (0),
        FilasOmitidas      INT NOT NULL CONSTRAINT DF_ExtractoImportacion_Omitidas DEFAULT (0),
        Estado             VARCHAR(20) NOT NULL
            CONSTRAINT DF_ExtractoImportacion_Estado DEFAULT ('IMPORTADO'),
        IdUsuario          INT NOT NULL,
        FechaImportacion   DATETIME2(0) NOT NULL
            CONSTRAINT DF_ExtractoImportacion_Fecha DEFAULT (SYSDATETIME()),
        Observacion        VARCHAR(500) NULL,
        ClaveIdempotencia  VARCHAR(100) NOT NULL,
        CONSTRAINT PK_ExtractoImportacion PRIMARY KEY (IdImportacion),
        CONSTRAINT UQ_ExtractoImportacion_Clave UNIQUE (ClaveIdempotencia),
        CONSTRAINT UQ_ExtractoImportacion_Hash UNIQUE (IdCuentaFinanciera, HashArchivo),
        CONSTRAINT CK_ExtractoImportacion_Estado CHECK (Estado IN ('IMPORTADO','ANULADO')),
        CONSTRAINT FK_ExtractoImportacion_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera),
        CONSTRAINT FK_ExtractoImportacion_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE INDEX IX_ExtractoImportacion_Cuenta
        ON dbo.ExtractoImportacion (IdCuentaFinanciera, FechaImportacion DESC);
END;
GO

/* ----------------------------------------------------------------------------
   3. MOVIMIENTOS EXTERNOS DEL EXTRACTO
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ExtractoMovimiento', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ExtractoMovimiento
    (
        IdExtractoMovimiento BIGINT IDENTITY(1,1) NOT NULL,
        IdImportacion        INT NOT NULL,
        IdCuentaFinanciera   INT NOT NULL,
        NroFila              INT NOT NULL,
        Fecha                DATE NOT NULL,
        Importe              DECIMAL(14,2) NOT NULL,
        Signo                SMALLINT NOT NULL,
        Tipo                 VARCHAR(30) NOT NULL,
        Descripcion          VARCHAR(300) NULL,
        Referencia           VARCHAR(100) NULL,
        IdExterno            VARCHAR(120) NULL,
        ClaveUnica           VARCHAR(200) NOT NULL,
        Estado               VARCHAR(20) NOT NULL
            CONSTRAINT DF_ExtractoMovimiento_Estado DEFAULT ('PENDIENTE'),
        CONSTRAINT PK_ExtractoMovimiento PRIMARY KEY (IdExtractoMovimiento),
        CONSTRAINT UQ_ExtractoMovimiento_Clave UNIQUE (IdCuentaFinanciera, ClaveUnica),
        CONSTRAINT UQ_ExtractoMovimiento_Fila UNIQUE (IdImportacion, NroFila),
        CONSTRAINT CK_ExtractoMovimiento_Importe CHECK (Importe > 0),
        CONSTRAINT CK_ExtractoMovimiento_Signo CHECK (Signo IN (-1,1)),
        CONSTRAINT CK_ExtractoMovimiento_Estado CHECK (Estado IN ('PENDIENTE','CONCILIADO','REVISADO')),
        CONSTRAINT FK_ExtractoMovimiento_Importacion FOREIGN KEY (IdImportacion)
            REFERENCES dbo.ExtractoImportacion (IdImportacion),
        CONSTRAINT FK_ExtractoMovimiento_Cuenta FOREIGN KEY (IdCuentaFinanciera)
            REFERENCES dbo.CuentaFinanciera (IdCuentaFinanciera)
    );

    CREATE INDEX IX_ExtractoMovimiento_Cuenta_Fecha
        ON dbo.ExtractoMovimiento (IdCuentaFinanciera, Fecha DESC);
    CREATE INDEX IX_ExtractoMovimiento_Importacion
        ON dbo.ExtractoMovimiento (IdImportacion);
END;
GO

/* ----------------------------------------------------------------------------
   4. ITEMS DE CONCILIACION
   Un item puede representar:
   - un movimiento interno pendiente (solo IdMovimientoFinanciero)
   - un movimiento externo pendiente (solo IdExtractoMovimiento)
   - un par conciliado (ambos)
   ---------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ConciliacionItem', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ConciliacionItem
    (
        IdConciliacionItem    BIGINT IDENTITY(1,1) NOT NULL,
        IdConciliacion        INT NOT NULL,
        IdMovimientoFinanciero BIGINT NULL,
        IdExtractoMovimiento  BIGINT NULL,
        Estado                VARCHAR(20) NOT NULL
            CONSTRAINT DF_ConciliacionItem_Estado DEFAULT ('PENDIENTE'),
        Diferencia            DECIMAL(14,2) NULL,
        Motivo                VARCHAR(500) NULL,
        IdUsuario             INT NULL,
        FechaActualizacion    DATETIME2(0) NULL,
        CONSTRAINT PK_ConciliacionItem PRIMARY KEY (IdConciliacionItem),
        CONSTRAINT CK_ConciliacionItem_Referencia CHECK
            (IdMovimientoFinanciero IS NOT NULL OR IdExtractoMovimiento IS NOT NULL),
        CONSTRAINT CK_ConciliacionItem_Estado CHECK (Estado IN ('CONCILIADO','PENDIENTE','REVISADO')),
        CONSTRAINT FK_ConciliacionItem_Conciliacion FOREIGN KEY (IdConciliacion)
            REFERENCES dbo.Conciliacion (IdConciliacion),
        CONSTRAINT FK_ConciliacionItem_Movimiento FOREIGN KEY (IdMovimientoFinanciero)
            REFERENCES dbo.MovimientoFinanciero (IdMovimientoFinanciero),
        CONSTRAINT FK_ConciliacionItem_Extracto FOREIGN KEY (IdExtractoMovimiento)
            REFERENCES dbo.ExtractoMovimiento (IdExtractoMovimiento),
        CONSTRAINT FK_ConciliacionItem_Usuario FOREIGN KEY (IdUsuario)
            REFERENCES dbo.Usuario (IdUsuario)
    );

    CREATE UNIQUE INDEX UX_ConciliacionItem_Mov
        ON dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero)
        WHERE IdMovimientoFinanciero IS NOT NULL;
    CREATE UNIQUE INDEX UX_ConciliacionItem_Ext
        ON dbo.ConciliacionItem (IdConciliacion, IdExtractoMovimiento)
        WHERE IdExtractoMovimiento IS NOT NULL;
    CREATE INDEX IX_ConciliacionItem_Conciliacion
        ON dbo.ConciliacionItem (IdConciliacion, Estado);
END;
GO

/* ============================================================================
   5. PROCEDIMIENTOS DE CONCILIACION
   ============================================================================ */

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Crear
    @IdCuentaFinanciera INT,
    @FechaDesde DATE,
    @FechaHasta DATE,
    @SaldoInicialInformado DECIMAL(14,2),
    @SaldoFinalInformado DECIMAL(14,2),
    @Observaciones VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdConciliacion INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Existente INT,
            @CantExt INT = 0, @CantInt INT = 0;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54000, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF LEN(@ClaveIdempotencia) > 80
            THROW 54001, 'La clave de idempotencia no puede superar 80 caracteres.', 1;
        IF @FechaDesde IS NULL OR @FechaHasta IS NULL
            THROW 54002, 'El periodo de conciliacion es obligatorio.', 1;
        IF @FechaDesde > @FechaHasta
            THROW 54003, 'La fecha desde no puede ser posterior a la fecha hasta.', 1;

        SELECT @Existente = IdConciliacion FROM dbo.Conciliacion WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdConciliacion = @Existente;
            RETURN;
        END;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u
        INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;

        IF @Rol IS NULL THROW 54004, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador'
            THROW 54005, 'Solo un Administrador puede crear conciliaciones.', 1;

        SELECT @EstadoCuenta = Estado
        FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @EstadoCuenta IS NULL THROW 54006, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54007, 'La cuenta financiera no esta activa.', 1;

        INSERT INTO dbo.Conciliacion
            (IdCuentaFinanciera, FechaDesde, FechaHasta, SaldoInicialInformado, SaldoFinalInformado,
             Estado, Observaciones, IdUsuario, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @FechaDesde, @FechaHasta, @SaldoInicialInformado, @SaldoFinalInformado,
             'BORRADOR', @Observaciones, @IdUsuario, @ClaveIdempotencia);

        SET @IdConciliacion = CAST(SCOPE_IDENTITY() AS INT);

        /* Movimientos internos confirmados del periodo. */
        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado)
        SELECT @IdConciliacion, m.IdMovimientoFinanciero, 'PENDIENTE'
        FROM dbo.MovimientoFinanciero m
        WHERE m.IdCuentaFinanciera = @IdCuentaFinanciera
          AND m.Estado = 'CONFIRMADO'
          AND m.FechaMovimiento >= CAST(@FechaDesde AS DATETIME2)
          AND m.FechaMovimiento < DATEADD(day, 1, CAST(@FechaHasta AS DATETIME2));
        SET @CantInt = @@ROWCOUNT;

        /* Movimientos externos importados del periodo aun no vinculados. */
        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdExtractoMovimiento, Estado)
        SELECT @IdConciliacion, e.IdExtractoMovimiento, 'PENDIENTE'
        FROM dbo.ExtractoMovimiento e
        WHERE e.IdCuentaFinanciera = @IdCuentaFinanciera
          AND e.Fecha BETWEEN @FechaDesde AND @FechaHasta
          AND NOT EXISTS (SELECT 1 FROM dbo.ConciliacionItem ci
                          WHERE ci.IdExtractoMovimiento = e.IdExtractoMovimiento);
        SET @CantExt = @@ROWCOUNT;

        /* Coincidencia automatica solo cuando es inequivoca en ambos sentidos. */
        CREATE TABLE #cand
        (
            IdItemExterno BIGINT NOT NULL,
            IdItemInterno BIGINT NOT NULL,
            IdMovimientoFinanciero BIGINT NOT NULL,
            Dif DECIMAL(14,2) NOT NULL
        );

        INSERT INTO #cand (IdItemExterno, IdItemInterno, IdMovimientoFinanciero, Dif)
        SELECT ext.IdConciliacionItem, inte.IdConciliacionItem, im.IdMovimientoFinanciero,
               CAST(ex.Signo * ex.Importe - im.Signo * im.Importe AS DECIMAL(14,2))
        FROM dbo.ConciliacionItem ext
        INNER JOIN dbo.ExtractoMovimiento ex ON ex.IdExtractoMovimiento = ext.IdExtractoMovimiento
        INNER JOIN dbo.ConciliacionItem inte ON inte.IdConciliacion = @IdConciliacion
             AND inte.IdMovimientoFinanciero IS NOT NULL AND inte.Estado = 'PENDIENTE'
        INNER JOIN dbo.MovimientoFinanciero im ON im.IdMovimientoFinanciero = inte.IdMovimientoFinanciero
        WHERE ext.IdConciliacion = @IdConciliacion
          AND ext.IdExtractoMovimiento IS NOT NULL AND ext.Estado = 'PENDIENTE'
          AND ex.Signo = im.Signo
          AND ABS(ex.Signo * ex.Importe - im.Signo * im.Importe) <= 0.01
          AND ABS(DATEDIFF(day, ex.Fecha, CAST(im.FechaMovimiento AS DATE))) <= 3;

        SELECT IdItemExterno, IdItemInterno, IdMovimientoFinanciero, Dif
        INTO #match
        FROM #cand c
        WHERE (SELECT COUNT(*) FROM #cand c2 WHERE c2.IdItemExterno = c.IdItemExterno) = 1
          AND (SELECT COUNT(*) FROM #cand c3 WHERE c3.IdItemInterno = c.IdItemInterno) = 1;

        UPDATE ci
        SET ci.IdMovimientoFinanciero = m.IdMovimientoFinanciero,
            ci.Estado = 'CONCILIADO',
            ci.Diferencia = m.Dif,
            ci.FechaActualizacion = SYSDATETIME()
        FROM dbo.ConciliacionItem ci
        INNER JOIN #match m ON m.IdItemExterno = ci.IdConciliacionItem;

        DELETE ci
        FROM dbo.ConciliacionItem ci
        INNER JOIN #match m ON m.IdItemInterno = ci.IdConciliacionItem;

        DROP TABLE #match;
        DROP TABLE #cand;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CREAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)), 'CREAR', 'OK',
             CONCAT('Cuenta=', @IdCuentaFinanciera, ';Desde=', CONVERT(VARCHAR(10), @FechaDesde, 23),
                    ';Hasta=', CONVERT(VARCHAR(10), @FechaHasta, 23),
                    ';Internos=', @CantInt, ';Externos=', @CantExt), @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Confirmar
    @IdConciliacion INT,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @Estado VARCHAR(20), @IdCuenta INT,
            @Desde DATE, @Hasta DATE, @SaldoIni DECIMAL(14,2), @SaldoFin DECIMAL(14,2),
            @Esperado DECIMAL(14,2), @Dif DECIMAL(14,2), @Existente INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54010, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));

        SELECT @Existente = IdConciliacion FROM dbo.Conciliacion
        WHERE ClaveConfirmacion = @ClaveIdempotencia AND Estado = 'CONFIRMADA';
        IF @Existente IS NOT NULL RETURN;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54011, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54012, 'Solo un Administrador puede confirmar conciliaciones.', 1;

        SELECT @Estado = Estado, @IdCuenta = IdCuentaFinanciera, @Desde = FechaDesde, @Hasta = FechaHasta,
               @SaldoIni = SaldoInicialInformado, @SaldoFin = SaldoFinalInformado
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @Estado IS NULL THROW 54013, 'La conciliacion no existe.', 1;
        IF @Estado = 'CONFIRMADA' RETURN;
        IF @Estado <> 'BORRADOR' THROW 54014, 'La conciliacion no esta en estado BORRADOR.', 1;

        SELECT @Esperado = @SaldoIni + ISNULL(SUM(Signo * Importe), 0)
        FROM dbo.MovimientoFinanciero
        WHERE IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO'
          AND FechaMovimiento >= CAST(@Desde AS DATETIME2)
          AND FechaMovimiento < DATEADD(day, 1, CAST(@Hasta AS DATETIME2));

        SET @Dif = CAST(@SaldoFin - @Esperado AS DECIMAL(14,2));

        UPDATE dbo.Conciliacion
        SET Estado = 'CONFIRMADA', SaldoEsperado = @Esperado, Diferencia = @Dif,
            FechaConfirmacion = SYSDATETIME(), ClaveConfirmacion = @ClaveIdempotencia
        WHERE IdConciliacion = @IdConciliacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'CONFIRMAR_CONCILIACION', 'Conciliacion', CAST(@IdConciliacion AS VARCHAR(100)),
             'CONFIRMAR', 'OK', CONCAT('Esperado=', @Esperado, ';Informado=', @SaldoFin, ';Diferencia=', @Dif),
             @ClaveIdempotencia);

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Asociar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @IdMovimientoFinanciero BIGINT = NULL,
    @IdExtractoMovimiento BIGINT = NULL,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @IdCuenta INT, @EstadoConc VARCHAR(20),
            @MovActual BIGINT, @ExtActual BIGINT, @EstadoItem VARCHAR(20),
            @SignoInt SMALLINT, @ImporteInt DECIMAL(14,2), @FechaInt DATE,
            @SignoExt SMALLINT, @ImporteExt DECIMAL(14,2), @FechaExt DATE,
            @Dif DECIMAL(14,2), @Usado INT;

    BEGIN TRY
        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54020, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54021, 'Solo un Administrador puede asociar movimientos.', 1;

        SELECT @IdCuenta = IdCuentaFinanciera, @EstadoConc = Estado
        FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK) WHERE IdConciliacion = @IdConciliacion;
        IF @IdCuenta IS NULL THROW 54022, 'La conciliacion no existe.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54023, 'Solo se pueden asociar movimientos en conciliaciones BORRADOR.', 1;

        SELECT @MovActual = IdMovimientoFinanciero, @ExtActual = IdExtractoMovimiento, @EstadoItem = Estado
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @EstadoItem IS NULL THROW 54024, 'El item de conciliacion no existe.', 1;

        IF @IdMovimientoFinanciero IS NOT NULL AND @MovActual IS NULL
        BEGIN
            IF @ExtActual IS NULL THROW 54025, 'El item no tiene movimiento externo para asociar.', 1;
            IF NOT EXISTS (SELECT 1 FROM dbo.MovimientoFinanciero
                           WHERE IdMovimientoFinanciero = @IdMovimientoFinanciero
                             AND IdCuentaFinanciera = @IdCuenta AND Estado = 'CONFIRMADO')
                THROW 54026, 'El movimiento interno no existe, no esta confirmado o no pertenece a la cuenta.', 1;
            SELECT @Usado = COUNT(*) FROM dbo.ConciliacionItem
            WHERE IdConciliacion = @IdConciliacion AND IdMovimientoFinanciero = @IdMovimientoFinanciero
              AND IdConciliacionItem <> @IdItem;
            IF @Usado > 0
            BEGIN
                /* Fusion manual de dos items pendientes: si el otro item contiene
                   solo el movimiento interno pendiente, se absorbe en el actual. */
                IF EXISTS (SELECT 1 FROM dbo.ConciliacionItem
                           WHERE IdConciliacion = @IdConciliacion AND IdMovimientoFinanciero = @IdMovimientoFinanciero
                             AND IdConciliacionItem <> @IdItem
                             AND IdExtractoMovimiento IS NULL AND Estado = 'PENDIENTE')
                    DELETE FROM dbo.ConciliacionItem
                    WHERE IdConciliacion = @IdConciliacion AND IdMovimientoFinanciero = @IdMovimientoFinanciero
                      AND IdConciliacionItem <> @IdItem
                      AND IdExtractoMovimiento IS NULL AND Estado = 'PENDIENTE';
                ELSE
                    THROW 54027, 'El movimiento interno ya esta asociado en esta conciliacion.', 1;
            END;
            UPDATE dbo.ConciliacionItem SET IdMovimientoFinanciero = @IdMovimientoFinanciero
            WHERE IdConciliacionItem = @IdItem;
            SET @MovActual = @IdMovimientoFinanciero;
        END
        ELSE IF @IdExtractoMovimiento IS NOT NULL AND @ExtActual IS NULL
        BEGIN
            IF @MovActual IS NULL THROW 54028, 'El item no tiene movimiento interno para asociar.', 1;
            IF NOT EXISTS (SELECT 1 FROM dbo.ExtractoMovimiento
                           WHERE IdExtractoMovimiento = @IdExtractoMovimiento AND IdCuentaFinanciera = @IdCuenta)
                THROW 54029, 'El movimiento externo no existe o no pertenece a la cuenta.', 1;
            SELECT @Usado = COUNT(*) FROM dbo.ConciliacionItem
            WHERE IdConciliacion = @IdConciliacion AND IdExtractoMovimiento = @IdExtractoMovimiento
              AND IdConciliacionItem <> @IdItem;
            IF @Usado > 0
            BEGIN
                /* Fusion manual de dos items pendientes: si el otro item contiene
                   solo el movimiento externo pendiente, se absorbe en el actual. */
                IF EXISTS (SELECT 1 FROM dbo.ConciliacionItem
                           WHERE IdConciliacion = @IdConciliacion AND IdExtractoMovimiento = @IdExtractoMovimiento
                             AND IdConciliacionItem <> @IdItem
                             AND IdMovimientoFinanciero IS NULL AND Estado = 'PENDIENTE')
                    DELETE FROM dbo.ConciliacionItem
                    WHERE IdConciliacion = @IdConciliacion AND IdExtractoMovimiento = @IdExtractoMovimiento
                      AND IdConciliacionItem <> @IdItem
                      AND IdMovimientoFinanciero IS NULL AND Estado = 'PENDIENTE';
                ELSE
                    THROW 54030, 'El movimiento externo ya esta asociado en esta conciliacion.', 1;
            END;
            UPDATE dbo.ConciliacionItem SET IdExtractoMovimiento = @IdExtractoMovimiento
            WHERE IdConciliacionItem = @IdItem;
            SET @ExtActual = @IdExtractoMovimiento;
        END
        ELSE IF @IdMovimientoFinanciero IS NULL AND @IdExtractoMovimiento IS NULL
            THROW 54031, 'Debe indicar el movimiento interno o el externo a asociar.', 1;
        ELSE
            THROW 54032, 'El item ya tiene ambos movimientos asociados.', 1;

        SELECT @SignoInt = Signo, @ImporteInt = Importe, @FechaInt = CAST(FechaMovimiento AS DATE)
        FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero = @MovActual;
        SELECT @SignoExt = Signo, @ImporteExt = Importe, @FechaExt = Fecha
        FROM dbo.ExtractoMovimiento WHERE IdExtractoMovimiento = @ExtActual;

        SET @Dif = CAST(@SignoExt * @ImporteExt - @SignoInt * @ImporteInt AS DECIMAL(14,2));

        UPDATE dbo.ConciliacionItem
        SET Estado = 'CONCILIADO', Diferencia = @Dif, Motivo = @Motivo,
            IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        UPDATE dbo.ExtractoMovimiento SET Estado = 'CONCILIADO' WHERE IdExtractoMovimiento = @ExtActual;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'ASOCIAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'ASOCIAR', 'OK',
             CONCAT('Conciliacion=', @IdConciliacion, ';Interno=', @MovActual, ';Externo=', @ExtActual, ';Dif=', @Dif));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Desasociar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @IdUsuario INT,
    @Motivo VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @Mov BIGINT, @Ext BIGINT;

    BEGIN TRY
        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54040, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54041, 'Solo un Administrador puede desasociar movimientos.', 1;

        SELECT @EstadoConc = Estado FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @EstadoConc IS NULL THROW 54042, 'La conciliacion no existe.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54043, 'Solo se puede desasociar en conciliaciones BORRADOR.', 1;

        SELECT @Mov = IdMovimientoFinanciero, @Ext = IdExtractoMovimiento
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @Mov IS NULL AND @Ext IS NULL THROW 54044, 'El item no existe.', 1;
        IF @Mov IS NULL OR @Ext IS NULL THROW 54045, 'El item no esta conciliado.', 1;

        UPDATE dbo.ConciliacionItem
        SET IdMovimientoFinanciero = NULL, Estado = 'PENDIENTE', Diferencia = NULL,
            Motivo = @Motivo, IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado, IdUsuario, FechaActualizacion)
        VALUES (@IdConciliacion, @Mov, 'PENDIENTE', @IdUsuario, SYSDATETIME());

        UPDATE dbo.ExtractoMovimiento SET Estado = 'PENDIENTE' WHERE IdExtractoMovimiento = @Ext;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle)
        VALUES
            (@IdUsuario, 'DESASOCIAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'DESASOCIAR', 'OK',
             CONCAT('Conciliacion=', @IdConciliacion, ';Interno=', @Mov, ';Externo=', @Ext));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

CREATE OR ALTER PROCEDURE dbo.SP_Fin_Conciliacion_Revisar
    @IdConciliacion INT,
    @IdItem BIGINT,
    @Motivo VARCHAR(500),
    @IdUsuario INT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @EstadoItem VARCHAR(20), @IdCuenta INT, @EstadoExt VARCHAR(20);

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54050, 'El motivo de revision es obligatorio.', 1;

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54051, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54052, 'Solo un Administrador puede revisar diferencias.', 1;

        SELECT @EstadoConc = Estado, @IdCuenta = IdCuentaFinanciera FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @EstadoConc IS NULL THROW 54053, 'La conciliacion no existe.', 1;

        SELECT @EstadoItem = Estado, @EstadoExt = (SELECT Estado FROM dbo.ExtractoMovimiento e
                                                   WHERE e.IdExtractoMovimiento = ci.IdExtractoMovimiento)
        FROM dbo.ConciliacionItem ci WITH (UPDLOCK, HOLDLOCK)
        WHERE ci.IdConciliacionItem = @IdItem AND ci.IdConciliacion = @IdConciliacion;
        IF @EstadoItem IS NULL THROW 54054, 'El item de conciliacion no existe.', 1;

        UPDATE dbo.ConciliacionItem
        SET Estado = 'REVISADO', Motivo = @Motivo, IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        IF @EstadoExt IS NOT NULL
            UPDATE dbo.ExtractoMovimiento SET Estado = 'REVISADO'
            WHERE IdExtractoMovimiento = (SELECT IdExtractoMovimiento FROM dbo.ConciliacionItem WHERE IdConciliacionItem = @IdItem);

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'REVISAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'REVISAR', 'OK',
             @Motivo, CONCAT('Conciliacion=', @IdConciliacion, ';EstadoAnterior=', @EstadoItem));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

/* ============================================================================
   6. IMPORTACION ATOMICA DE EXTRACTOS (JSON)
   El backend valida el archivo y envia solo filas validas; el SP evita
   duplicados por clave unica y registra el lote.
   ============================================================================ */
CREATE OR ALTER PROCEDURE dbo.SP_Fin_Extracto_Importar
    @IdCuentaFinanciera INT,
    @NombreArchivo VARCHAR(200),
    @HashArchivo CHAR(64),
    @FilasTotal INT,
    @FilasError INT,
    @FilasJson NVARCHAR(MAX),
    @Observacion VARCHAR(500) = NULL,
    @ClaveIdempotencia VARCHAR(100),
    @IdUsuario INT,
    @IdImportacion INT OUTPUT,
    @Insertadas INT OUTPUT,
    @Omitidas INT OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    DECLARE @Rol VARCHAR(50), @EstadoCuenta VARCHAR(20), @Existente INT, @CantJson INT;

    BEGIN TRY
        IF @ClaveIdempotencia IS NULL OR LTRIM(RTRIM(@ClaveIdempotencia)) = ''
            THROW 54060, 'La clave de idempotencia es obligatoria.', 1;
        SET @ClaveIdempotencia = LTRIM(RTRIM(@ClaveIdempotencia));
        IF @NombreArchivo IS NULL OR LTRIM(RTRIM(@NombreArchivo)) = ''
            THROW 54061, 'El nombre del archivo es obligatorio.', 1;
        IF @HashArchivo IS NULL OR LEN(LTRIM(RTRIM(@HashArchivo))) <> 64
            THROW 54062, 'El hash del archivo es invalido.', 1;

        SELECT @Existente = IdImportacion FROM dbo.ExtractoImportacion WHERE ClaveIdempotencia = @ClaveIdempotencia;
        IF @Existente IS NOT NULL
        BEGIN
            SET @IdImportacion = @Existente;
            SET @Insertadas = 0;
            SET @Omitidas = 0;
            RETURN;
        END;

        IF EXISTS (SELECT 1 FROM dbo.ExtractoImportacion
                   WHERE IdCuentaFinanciera = @IdCuentaFinanciera AND HashArchivo = @HashArchivo)
            THROW 54063, 'El archivo ya fue importado para esta cuenta.', 1;

        IF @FilasJson IS NULL OR ISJSON(@FilasJson) <> 1
            THROW 54064, 'El contenido del extracto es invalido.', 1;

        SELECT @CantJson = COUNT(*) FROM OPENJSON(@FilasJson);

        BEGIN TRANSACTION;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54065, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol NOT IN ('Administrador','Vendedor')
            THROW 54066, 'Solo Administrador o Vendedor pueden importar extractos.', 1;

        SELECT @EstadoCuenta = Estado FROM dbo.CuentaFinanciera WITH (UPDLOCK, HOLDLOCK)
        WHERE IdCuentaFinanciera = @IdCuentaFinanciera;
        IF @EstadoCuenta IS NULL THROW 54067, 'La cuenta financiera no existe.', 1;
        IF @EstadoCuenta <> 'ACTIVA' THROW 54068, 'La cuenta financiera no esta activa.', 1;

        INSERT INTO dbo.ExtractoImportacion
            (IdCuentaFinanciera, NombreArchivo, HashArchivo, FilasTotal, FilasValidas, FilasError,
             FilasOmitidas, Estado, IdUsuario, Observacion, ClaveIdempotencia)
        VALUES
            (@IdCuentaFinanciera, @NombreArchivo, @HashArchivo, ISNULL(@FilasTotal, @CantJson), 0,
             ISNULL(@FilasError, 0), 0, 'IMPORTADO', @IdUsuario, @Observacion, @ClaveIdempotencia);

        SET @IdImportacion = CAST(SCOPE_IDENTITY() AS INT);

        INSERT INTO dbo.ExtractoMovimiento
            (IdImportacion, IdCuentaFinanciera, NroFila, Fecha, Importe, Signo, Tipo,
             Descripcion, Referencia, IdExterno, ClaveUnica, Estado)
        SELECT @IdImportacion, @IdCuentaFinanciera,
               j.NroFila, j.Fecha, j.Importe, j.Signo, j.Tipo,
               j.Descripcion, j.Referencia, j.IdExterno, j.ClaveUnica, 'PENDIENTE'
        FROM OPENJSON(@FilasJson)
        WITH (
            NroFila INT '$.nroFila',
            Fecha DATE '$.fecha',
            Importe DECIMAL(14,2) '$.importe',
            Signo SMALLINT '$.signo',
            Tipo VARCHAR(30) '$.tipo',
            Descripcion VARCHAR(300) '$.descripcion',
            Referencia VARCHAR(100) '$.referencia',
            IdExterno VARCHAR(120) '$.idExterno',
            ClaveUnica VARCHAR(200) '$.claveUnica'
        ) j
        WHERE j.NroFila IS NOT NULL
          AND j.Fecha IS NOT NULL
          AND j.Importe > 0
          AND j.Signo IN (-1,1)
          AND j.ClaveUnica IS NOT NULL
          AND NOT EXISTS (
              SELECT 1 FROM dbo.ExtractoMovimiento e
              WHERE e.IdCuentaFinanciera = @IdCuentaFinanciera AND e.ClaveUnica = j.ClaveUnica
          );

        SET @Insertadas = @@ROWCOUNT;
        SET @Omitidas = @CantJson - @Insertadas;

        UPDATE dbo.ExtractoImportacion
        SET FilasValidas = @Insertadas, FilasOmitidas = @Omitidas,
            FilasError = CASE WHEN ISNULL(@FilasError, 0) < 0 THEN 0 ELSE ISNULL(@FilasError, 0) END
        WHERE IdImportacion = @IdImportacion;

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Detalle, ClaveIdempotencia)
        VALUES
            (@IdUsuario, 'IMPORTAR_EXTRACTO', 'ExtractoImportacion', CAST(@IdImportacion AS VARCHAR(100)),
             'IMPORTAR', 'OK',
             CONCAT('Archivo=', @NombreArchivo, ';Cuenta=', @IdCuentaFinanciera,
                    ';Insertadas=', @Insertadas, ';Omitidas=', @Omitidas, ';Errores=', ISNULL(@FilasError,0)),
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
   7. PERMISOS MINIMOS
   ============================================================================ */
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.Conciliacion') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.Conciliacion TO firme38_app;
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.ConciliacionItem') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.ConciliacionItem TO firme38_app;
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.ExtractoImportacion') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.ExtractoImportacion TO firme38_app;
IF NOT EXISTS (SELECT 1 FROM sys.database_permissions dp
               JOIN sys.database_principals p ON p.principal_id = dp.grantee_principal_id
               WHERE p.name = N'firme38_app' AND dp.class = 1
                 AND dp.major_id = OBJECT_ID(N'dbo.ExtractoMovimiento') AND dp.permission_name = N'SELECT' AND dp.state = N'G')
    GRANT SELECT ON dbo.ExtractoMovimiento TO firme38_app;
GO

DECLARE @Sp SYSNAME, @Sql NVARCHAR(400);
DECLARE sps CURSOR LOCAL FAST_FORWARD FOR
    SELECT name FROM sys.procedures
    WHERE schema_id = SCHEMA_ID(N'dbo') AND name IN (
        'SP_Fin_Conciliacion_Crear','SP_Fin_Conciliacion_Confirmar','SP_Fin_Conciliacion_Asociar',
        'SP_Fin_Conciliacion_Desasociar','SP_Fin_Conciliacion_Revisar','SP_Fin_Extracto_Importar'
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

PRINT 'V10_4_1: conciliacion financiera creada/verificada en SIAM_TEST.';
GO
