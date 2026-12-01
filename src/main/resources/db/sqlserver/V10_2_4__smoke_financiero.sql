/* ============================================================================
   FIRME38 - SUBETAPA 10.2
   Smoke test controlado del modelo financiero - SOLO SIAM_TEST
   ----------------------------------------------------------------------------
   Usa las cajas creadas por el setup:
     TEST-CAJA-102 Caja Principal
     TEST-CAJA-102 Caja Secundaria
   Genera movimientos sinteticos con claves prefijadas TEST-CAJA-102.
   No toca tablas historicas ni StockActual.
   ============================================================================ */

IF DB_NAME() <> N'SIAM_TEST'
BEGIN
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
END;
GO
SET NOCOUNT ON;
GO

EXECUTE AS USER = 'firme38_app';

DECLARE @Caja1 INT, @Caja2 INT, @Cuenta1 INT, @Cuenta2 INT, @MedioEfectivo INT,
        @Categoria INT, @Run VARCHAR(40), @Sesion1 INT, @Sesion2 INT,
        @Mov BIGINT, @Gasto INT, @Arqueo INT, @Traspaso INT, @MovSal BIGINT, @MovEnt BIGINT,
        @Esp1 DECIMAL(14,2), @Dif1 DECIMAL(14,2), @Esp2 DECIMAL(14,2), @Dif2 DECIMAL(14,2),
        @Arqueo2 INT, @FailOut BIGINT, @FailPagoVenta INT, @FailPagoCompra INT, @FailSesion INT,
        @KOpen1 VARCHAR(100), @KOpen2 VARCHAR(100), @KMov1 VARCHAR(100), @KGasto1 VARCHAR(100),
        @KArqueo1 VARCHAR(100), @KTrasp1 VARCHAR(100), @KClose1 VARCHAR(100), @KClose2 VARCHAR(100),
        @KFailRetiro VARCHAR(100), @KFailPvAnul VARCHAR(100), @KFailPvExceed VARCHAR(100),
        @KFailPcExceed VARCHAR(100), @KFailOpenDup VARCHAR(100);

SET @Run = REPLACE(CONVERT(VARCHAR(23), SYSDATETIME(), 121), ':', '');
SET @Run = CONCAT('TEST-CAJA-102-SMOKE-', @Run);
SET @KOpen1 = CONCAT(@Run, '-OPEN1');
SET @KOpen2 = CONCAT(@Run, '-OPEN2');
SET @KMov1 = CONCAT(@Run, '-MOV1');
SET @KGasto1 = CONCAT(@Run, '-GASTO1');
SET @KArqueo1 = CONCAT(@Run, '-ARQUEO1');
SET @KTrasp1 = CONCAT(@Run, '-TRASP1');
SET @KClose1 = CONCAT(@Run, '-CLOSE1');
SET @KClose2 = CONCAT(@Run, '-CLOSE2');
SET @KFailRetiro = CONCAT(@Run, '-FAIL-RETIRO');
SET @KFailPvAnul = CONCAT(@Run, '-FAIL-PV-ANUL');
SET @KFailPvExceed = CONCAT(@Run, '-FAIL-PV-EXCEED');
SET @KFailPcExceed = CONCAT(@Run, '-FAIL-PC-EXCEED');
SET @KFailOpenDup = CONCAT(@Run, '-FAIL-OPEN-DUP');

SELECT @Caja1 = IdCaja FROM dbo.Caja WHERE Nombre = 'TEST-CAJA-102 Caja Principal';
SELECT @Caja2 = IdCaja FROM dbo.Caja WHERE Nombre = 'TEST-CAJA-102 Caja Secundaria';
SELECT @Cuenta1 = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE IdCaja = @Caja1 AND Tipo = 'EFECTIVO';
SELECT @Cuenta2 = IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE IdCaja = @Caja2 AND Tipo = 'EFECTIVO';
SELECT @MedioEfectivo = IdMedioPago FROM dbo.MedioPago WHERE Codigo = 'EFECTIVO';
SELECT @Categoria = MIN(IdCategoriaGasto) FROM dbo.CategoriaGasto WHERE Activo = 1;

IF @Caja1 IS NULL OR @Caja2 IS NULL OR @Cuenta1 IS NULL OR @Cuenta2 IS NULL
BEGIN
    RAISERROR('Faltan cajas/cuentas TEST-CAJA-102. Ejecute el setup.', 16, 1);
    RETURN;
END;

PRINT CONCAT('RUN=', @Run);

/* --- Apertura de dos sesiones --- */
EXEC dbo.SP_Caja_AbrirSesion @IdCaja=@Caja1, @IdUsuario=2, @ImporteInicial=10000,
    @Observaciones='Apertura smoke 10.2',  @ClaveIdempotencia=@KOpen1, @IdSesionCaja=@Sesion1 OUTPUT;

EXEC dbo.SP_Caja_AbrirSesion @IdCaja=@Caja2, @IdUsuario=3, @ImporteInicial=0,
    @Observaciones='Apertura smoke 10.2',  @ClaveIdempotencia=@KOpen2, @IdSesionCaja=@Sesion2 OUTPUT;

PRINT CONCAT('SESIONES=', @Sesion1, ',', @Sesion2);

/* --- Doble apertura: debe fallar mientras la sesion esta abierta --- */
BEGIN TRY
    EXEC dbo.SP_Caja_AbrirSesion @IdCaja=@Caja1, @IdUsuario=2, @ImporteInicial=0,
        @ClaveIdempotencia=@KFailOpenDup, @IdSesionCaja=@FailSesion OUTPUT;
    PRINT 'FALLO: se abrio una segunda sesion';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK doble apertura denegada: ', ERROR_NUMBER(), ' ', ERROR_MESSAGE());
END CATCH;

/* --- Movimiento manual (solo Admin) --- */
EXEC dbo.SP_Caja_RegistrarMovimiento @IdCuentaFinanciera=@Cuenta1, @IdSesionCaja=@Sesion1,
    @TipoMovimiento='INGRESO', @Signo=1, @Importe=5000, @IdUsuario=1,
    @Observacion='Ingreso manual smoke',  @ClaveIdempotencia=@KMov1,
    @IdMovimientoFinanciero=@Mov OUTPUT;

/* --- Gasto operativo (Vendedor) --- */
EXEC dbo.SP_Caja_RegistrarGasto @IdCategoriaGasto=@Categoria, @Concepto='Gasto smoke 10.2',
    @Importe=1000, @IdMedioPago=@MedioEfectivo, @IdCuentaFinanciera=@Cuenta1,
    @IdSesionCaja=@Sesion1, @IdUsuario=2,  @ClaveIdempotencia=@KGasto1,
    @IdGasto=@Gasto OUTPUT;

/* --- Arqueo con detalle --- */
EXEC dbo.SP_Caja_RegistrarArqueo @IdSesionCaja=@Sesion1, @IdUsuario=2, @EfectivoContado=14000,
    @Observacion='Arqueo smoke', @DetallesJson=N'[{"denominacion":10000,"cantidad":1,"tipo":"BILLETE"},{"denominacion":2000,"cantidad":2,"tipo":"BILLETE"}]',
     @ClaveIdempotencia=@KArqueo1, @IdArqueo=@Arqueo OUTPUT;

/* --- Idempotencia: repetir arqueo con la misma clave --- */
EXEC dbo.SP_Caja_RegistrarArqueo @IdSesionCaja=@Sesion1, @IdUsuario=2, @EfectivoContado=14000,
    @Observacion='Repeticion', @DetallesJson=NULL,
     @ClaveIdempotencia=@KArqueo1, @IdArqueo=@Arqueo2 OUTPUT;

IF @Arqueo <> @Arqueo2
    RAISERROR('Fallo de idempotencia en arqueo.', 16, 1);

/* --- Traspaso entre cajas: crea saliente, confirma entrante --- */
EXEC dbo.SP_Caja_RegistrarTraspaso @IdCaja=@Caja1, @IdSesionOrigen=@Sesion1,
    @IdUsuarioSaliente=2, @IdUsuarioEntrante=3, @Importe=2000,
    @Observacion='Traspaso smoke',  @ClaveIdempotencia=@KTrasp1,
    @IdTraspasoCaja=@Traspaso OUTPUT;

EXEC dbo.SP_Caja_ConfirmarTraspaso @IdTraspasoCaja=@Traspaso, @IdUsuario=3,
    @IdSesionDestino=@Sesion2,  @ClaveIdempotencia=@KTrasp1,
    @IdMovimientoSalida=@MovSal OUTPUT, @IdMovimientoEntrada=@MovEnt OUTPUT;

/* --- Cierre de ambas sesiones --- */
EXEC dbo.SP_Caja_CerrarSesion @IdSesionCaja=@Sesion1, @IdUsuario=2, @ImporteContado=12000,
    @Observaciones='Cierre smoke caja 1',  @ClaveIdempotencia=@KClose1,
    @ImporteEsperado=@Esp1 OUTPUT, @Diferencia=@Dif1 OUTPUT;

EXEC dbo.SP_Caja_CerrarSesion @IdSesionCaja=@Sesion2, @IdUsuario=3, @ImporteContado=2000,
    @Observaciones='Cierre smoke caja 2',  @ClaveIdempotencia=@KClose2,
    @ImporteEsperado=@Esp2 OUTPUT, @Diferencia=@Dif2 OUTPUT;

PRINT CONCAT('CIERRE1 esperado=', @Esp1, ' diferencia=', @Dif1);
PRINT CONCAT('CIERRE2 esperado=', @Esp2, ' diferencia=', @Dif2);

/* --- Pruebas de rechazo (no deben persistir datos) --- */
BEGIN TRY
    EXEC dbo.SP_Caja_RegistrarRetiro @IdSesionCaja=@Sesion1, @Importe=100, @IdUsuario=2,
         @ClaveIdempotencia=@KFailRetiro, @IdMovimientoFinanciero=@FailOut OUTPUT;
    PRINT 'FALLO: vendedor pudo registrar retiro';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK retiro denegado: ', ERROR_NUMBER(), ' ', ERROR_MESSAGE());
END CATCH;

BEGIN TRY
    DECLARE @VentaAnulada INT = (SELECT MIN(IdVenta) FROM dbo.Venta WHERE Estado = 'ANULADA');
    EXEC dbo.SP_Caja_RegistrarPagoVenta @IdVenta=@VentaAnulada, @IdMedioPago=@MedioEfectivo,
        @IdCuentaFinanciera=@Cuenta1, @ImporteAplicado=100, @ImporteRecibido=100, @IdUsuario=2,
         @ClaveIdempotencia=@KFailPvAnul, @IdPagoVenta=@FailPagoVenta OUTPUT;
    PRINT 'FALLO: se cobro una venta anulada';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK cobro anulado denegado: ', ERROR_NUMBER(), ' ', ERROR_MESSAGE());
END CATCH;

BEGIN TRY
    EXEC dbo.SP_Caja_RegistrarPagoVenta @IdVenta=8, @IdMedioPago=@MedioEfectivo,
        @IdCuentaFinanciera=@Cuenta1, @ImporteAplicado=999999, @ImporteRecibido=999999, @IdUsuario=1,
         @ClaveIdempotencia=@KFailPvExceed, @IdPagoVenta=@FailPagoVenta OUTPUT;
    PRINT 'FALLO: se cobro de mas una venta';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK exceso cobro denegado: ', ERROR_NUMBER(), ' ', ERROR_MESSAGE());
END CATCH;

BEGIN TRY
    EXEC dbo.SP_Caja_RegistrarPagoCompra @IdCompra=2, @IdMedioPago=@MedioEfectivo,
        @IdCuentaFinanciera=@Cuenta1, @Importe=999999, @IdUsuario=1,
         @ClaveIdempotencia=@KFailPcExceed, @IdPagoCompra=@FailPagoCompra OUTPUT;
    PRINT 'FALLO: se pago de mas una compra';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK exceso pago compra denegado: ', ERROR_NUMBER(), ' ', ERROR_MESSAGE());
END CATCH;

/* --- Estado final del smoke --- */
SELECT 'SESIONES_SMOKE' AS Control, IdSesionCaja, IdCaja, IdUsuarioApertura, ImporteInicial,
       Estado, ImporteEsperado, ImporteContado, Diferencia
FROM dbo.SesionCaja
WHERE ClaveIdempotencia LIKE CONCAT(@Run, '%')
ORDER BY IdSesionCaja;

SELECT 'MOVIMIENTOS_SMOKE' AS Control, IdMovimientoFinanciero, TipoMovimiento, Signo, Importe,
       IdCuentaFinanciera, IdSesionCaja, ClaveIdempotencia
FROM dbo.MovimientoFinanciero
WHERE ClaveIdempotencia LIKE CONCAT(@Run, '%')
ORDER BY IdMovimientoFinanciero;

REVERT;
GO
