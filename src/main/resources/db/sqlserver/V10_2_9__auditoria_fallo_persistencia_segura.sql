/* ============================================================================
   FIRME38 - SUBETAPA 10.2.1
   V10_2_9 - Persistencia segura de AuditoriaFinancieraFallo - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Contexto del defecto (detectado en prueba E2E HTTP 8081):
   - El usuario de aplicacion [firme38_app] tiene db_denydatawriter y no posee
     INSERT directo sobre dbo.AuditoriaFinancieraFallo (SQL error 229).
   - El servicio Java insertaba con JdbcTemplate.update directo, por lo que la
     auditoria de fallos nunca se persistia (solo se logueaba el warning).
   - Se mantiene el patron del resto de 10.2: escritura encapsulada en SP con
     EXECUTE AS OWNER + GRANT EXECUTE acotado. No se modifican db_datawriter,
     db_denydatawriter, grants DML ni permisos de tablas existentes.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: V10_2_9 solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

CREATE OR ALTER PROCEDURE dbo.SP_AuditoriaFinancieraFallo_Registrar
    @IdUsuario INT = NULL,
    @Operacion VARCHAR(100),
    @Entidad VARCHAR(100) = NULL,
    @IdEntidad VARCHAR(100) = NULL,
    @ClaveIdempotencia VARCHAR(100) = NULL,
    @CodigoError INT = NULL,
    @DetalleSeguro VARCHAR(500) = NULL
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    IF @Operacion IS NULL OR LTRIM(RTRIM(@Operacion)) = ''
        THROW 54000, 'La operacion es obligatoria.', 1;

    INSERT INTO dbo.AuditoriaFinancieraFallo
        (IdUsuario, Operacion, Entidad, IdEntidad, ClaveIdempotencia, CodigoError, Resultado, DetalleSeguro)
    VALUES
        (@IdUsuario, LTRIM(RTRIM(@Operacion)), @Entidad, @IdEntidad, @ClaveIdempotencia, @CodigoError, 'ERROR', @DetalleSeguro);
END;
GO

GRANT EXECUTE ON OBJECT::dbo.SP_AuditoriaFinancieraFallo_Registrar TO [firme38_app];
GO

PRINT 'V10_2_9: persistencia segura de AuditoriaFinancieraFallo aplicada en SIAM_TEST.';
GO
