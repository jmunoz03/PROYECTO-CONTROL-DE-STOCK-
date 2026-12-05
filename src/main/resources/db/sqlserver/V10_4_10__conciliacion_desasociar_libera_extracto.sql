/* ============================================================================
   FIRME38 - ETAPA 10.4.10
   Desasociacion: liberacion efectiva del extracto externo - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Motivo:
   - En 10.4.7 el UPDATE de ExtractoMovimiento quedo condicionado a que no
     existiera un item vigente que referenciara el extracto. Como el propio item
     desasociado sigue vigente y conserva IdExtractoMovimiento, la condicion
     nunca se cumplia y el extracto permanecia CONCILIADO aunque el item ya
     estuviera PENDIENTE.
   - El indice UX_ConciliacionItem_Ext_Vigente garantiza un solo item vigente
     por extracto, por lo que el item desasociado es el unico referenciante.
   - Se restaura el comportamiento de 10.4.1: al desasociar, el extracto vuelve
     a PENDIENTE (salvo que ya este ANULADO).

   Seguridad:
   - Aborta si la base actual no es SIAM_TEST.
   - No ejecuta DELETE/TRUNCATE.
   - No modifica MovimientoFinanciero, saldos ni stock.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51010, 'Operacion permitida solo en SIAM_TEST', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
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
    SET ANSI_WARNINGS ON;
    SET ARITHABORT ON;
    SET CONCAT_NULL_YIELDS_NULL ON;
    SET NUMERIC_ROUNDABORT OFF;

    DECLARE @Rol VARCHAR(50), @EstadoConc VARCHAR(20), @Mov BIGINT, @Ext BIGINT,
            @Vigente BIT, @EstadoItem VARCHAR(20), @Rc INT;

    BEGIN TRY
        IF @Motivo IS NULL OR LTRIM(RTRIM(@Motivo)) = ''
            THROW 54035, 'El motivo de la desasociacion es obligatorio.', 1;
        SET @Motivo = LTRIM(RTRIM(@Motivo));

        BEGIN TRANSACTION;

        EXEC @Rc = sys.sp_getapplock
            @Resource = N'FIN_CONC:GLOBAL',
            @LockMode = N'Exclusive',
            @LockOwner = N'Transaction',
            @LockTimeout = 15000;
        IF @Rc < 0 THROW 54100, 'No se pudo adquirir el bloqueo global de conciliaciones. Reintente.', 1;

        SELECT @Rol = r.Nombre
        FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
        WHERE u.IdUsuario = @IdUsuario AND u.Activo = 1;
        IF @Rol IS NULL THROW 54300, 'El usuario no existe o esta inactivo.', 1;
        IF @Rol <> 'Administrador' THROW 54301, 'Solo un Administrador puede desasociar movimientos.', 1;

        SELECT @EstadoConc = Estado FROM dbo.Conciliacion WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacion = @IdConciliacion;
        IF @EstadoConc IS NULL THROW 54201, 'La conciliacion no existe.', 1;
        IF @EstadoConc = 'ANULADA' THROW 54130, 'No se puede operar sobre una conciliacion ANULADA.', 1;
        IF @EstadoConc <> 'BORRADOR' THROW 54131, 'Solo se puede desasociar en conciliaciones BORRADOR.', 1;

        SELECT @Mov = IdMovimientoFinanciero, @Ext = IdExtractoMovimiento,
               @Vigente = Vigente, @EstadoItem = Estado
        FROM dbo.ConciliacionItem WITH (UPDLOCK, HOLDLOCK)
        WHERE IdConciliacionItem = @IdItem AND IdConciliacion = @IdConciliacion;
        IF @Mov IS NULL AND @Ext IS NULL THROW 54202, 'El item no existe.', 1;
        IF @Vigente = 0 THROW 54132, 'El item fue dado de baja.', 1;
        IF @Mov IS NULL OR @Ext IS NULL OR @EstadoItem <> 'CONCILIADO'
            THROW 54133, 'El item no esta conciliado.', 1;

        UPDATE dbo.ConciliacionItem
        SET IdMovimientoFinanciero = NULL, Estado = 'PENDIENTE', Diferencia = NULL,
            Motivo = @Motivo, IdUsuario = @IdUsuario, FechaActualizacion = SYSDATETIME()
        WHERE IdConciliacionItem = @IdItem;

        INSERT INTO dbo.ConciliacionItem (IdConciliacion, IdMovimientoFinanciero, Estado, Vigente, IdUsuario, FechaActualizacion)
        VALUES (@IdConciliacion, @Mov, 'PENDIENTE', 1, @IdUsuario, SYSDATETIME());

        /* Restauracion del comportamiento de 10.4.1: el extracto deja de estar
           conciliado aunque el item conserve su referencia externa. */
        UPDATE dbo.ExtractoMovimiento SET Estado = 'PENDIENTE'
        WHERE IdExtractoMovimiento = @Ext AND Estado <> 'ANULADO';

        INSERT INTO dbo.AuditoriaFinanciera
            (IdUsuario, TipoOperacion, Entidad, IdEntidad, Accion, Resultado, Motivo, Detalle)
        VALUES
            (@IdUsuario, 'DESASOCIAR_CONCILIACION', 'ConciliacionItem', CAST(@IdItem AS VARCHAR(100)), 'DESASOCIAR', 'OK', @Motivo,
             CONCAT('Conciliacion=', @IdConciliacion, ';Interno=', @Mov, ';Externo=', @Ext));

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

GRANT EXECUTE ON dbo.SP_Fin_Conciliacion_Desasociar TO firme38_app;
GO

PRINT 'V10_4_10: desasociacion libera el extracto externo en SIAM_TEST.';
GO
