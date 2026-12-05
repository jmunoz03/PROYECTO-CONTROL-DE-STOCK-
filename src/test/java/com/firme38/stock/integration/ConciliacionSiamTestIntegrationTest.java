package com.firme38.stock.integration;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas de integracion opt-in de la Etapa 10.4 sobre SIAM_TEST.
 *
 * Se habilitan con SIAM_TEST_INTEGRATION=true y:
 *   SIAM_TEST_DB_PASSWORD (obligatoria)
 *   SIAM_TEST_DB_USER     (opcional, por defecto firme38_app)
 *   SIAM_TEST_JDBC_URL    (opcional, por defecto SQLEXPRESS / SIAM_TEST)
 *
 * Reglas:
 * - verifica DB_NAME() = SIAM_TEST antes de escribir;
 * - usa prefijo TEST-CONC-104 y claves aleatorias;
 * - no elimina datos; las importaciones de prueba se anulan al final;
 * - las escrituras pasan exclusivamente por procedimientos almacenados.
 */
@EnabledIfEnvironmentVariable(named = "SIAM_TEST_INTEGRATION", matches = "(?i)true")
class ConciliacionSiamTestIntegrationTest {

    private static final String PREFIX = "TEST-CONC-104";
    private static final String DEFAULT_URL =
            "jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true";

    private static String url;
    private static String user;
    private static String password;
    private static int idCuenta;
    private static int idCuentaSecundaria;
    private static int idAdmin;

    @BeforeAll
    static void configurar() throws Exception {
        password = System.getenv("SIAM_TEST_DB_PASSWORD");
        Assumptions.assumeTrue(password != null && !password.isBlank(),
                "SIAM_TEST_DB_PASSWORD no configurada: prueba de integracion NO EJECUTADA");
        url = Optional.ofNullable(System.getenv("SIAM_TEST_JDBC_URL")).filter(s -> !s.isBlank()).orElse(DEFAULT_URL);
        user = Optional.ofNullable(System.getenv("SIAM_TEST_DB_USER")).filter(s -> !s.isBlank()).orElse("firme38_app");
        try (Connection c = abrir()) {
            assertDbName(c);
            idCuenta = (int) longQuery(c,
                    "SELECT TOP 1 IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE Estado='ACTIVA' ORDER BY IdCuentaFinanciera");
            idCuentaSecundaria = (int) longQuery(c,
                    "SELECT IdCuentaFinanciera FROM dbo.CuentaFinanciera WHERE Estado='ACTIVA' " +
                            "ORDER BY IdCuentaFinanciera OFFSET 1 ROWS FETCH NEXT 1 ROWS ONLY");
            idAdmin = (int) longQuery(c,
                    "SELECT TOP 1 u.IdUsuario FROM dbo.Usuario u INNER JOIN dbo.Rol r ON r.IdRol=u.IdRol " +
                            "WHERE u.Activo=1 AND r.Nombre='Administrador' ORDER BY u.IdUsuario");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Preview + importacion server-side, idempotencia y anulacion         */
    /* ------------------------------------------------------------------ */

    @Test
    void previewImportacionIdempotenteYAnulacionLiberaMovimientos() throws Exception {
        String id = sufijo();
        String tokenHash = sha256("token-" + id);
        String json = filaJson("EXT-" + id);

        try (Connection c = abrir()) {
            long idPreview = registrarPreview(c, tokenHash, json, "extracto-" + id + ".csv");
            assertTrue(idPreview > 0, "La previsualizacion debe registrarse");
            assertEquals("PENDIENTE", texto(c,
                    "SELECT Estado FROM dbo.ExtractoPrevisualizacion WHERE TokenHash=?", tokenHash));

            String claveImport = PREFIX + "-IMP-" + id;
            int importacion1 = importar(c, tokenHash, claveImport);
            int importacion2 = importar(c, tokenHash, claveImport);

            assertEquals(importacion1, importacion2, "El replay debe devolver la misma importacion");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoImportacion WHERE ClaveIdempotencia=?", claveImport),
                    "El replay no debe duplicar la importacion");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoMovimiento WHERE IdImportacion=?", importacion1),
                    "El replay no debe duplicar movimientos externos");
            assertEquals("CONSUMIDA", texto(c,
                    "SELECT Estado FROM dbo.ExtractoPrevisualizacion WHERE TokenHash=?", tokenHash),
                    "La preview debe quedar consumida");

            String claveAnul = PREFIX + "-ANUL-IMP-" + id;
            anularImportacion(c, importacion1, claveAnul);
            anularImportacion(c, importacion1, claveAnul);

            assertEquals("ANULADO", texto(c,
                    "SELECT Estado FROM dbo.ExtractoImportacion WHERE IdImportacion=?", importacion1));
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoMovimiento WHERE IdImportacion=? AND Estado='ANULADO'",
                    importacion1), "Los movimientos externos deben quedar anulados");
        }
    }

    @Test
    void importacionConcurrenteConMismoTokenProduceUnSoloEfecto() throws Exception {
        String id = sufijo();
        String tokenHash = sha256("token-conc-" + id);
        String json = filaJson("EXT-CONC-" + id);
        String claveImport = PREFIX + "-IMP-CONC-" + id;

        try (Connection c = abrir()) {
            registrarPreview(c, tokenHash, json, "extracto-conc-" + id + ".csv");

            int[] ids = ejecutarConcurrente(
                    () -> conConexion(cn -> importar(cn, tokenHash, claveImport)),
                    () -> conConexion(cn -> importar(cn, tokenHash, claveImport)));

            assertEquals(ids[0], ids[1], "Ambas importaciones concurrentes deben recibir el mismo id");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoImportacion WHERE ClaveIdempotencia=?", claveImport),
                    "La carrera no debe duplicar la importacion");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoMovimiento WHERE IdImportacion=?", ids[0]),
                    "La carrera no debe duplicar los movimientos externos");

            anularImportacion(c, ids[0], PREFIX + "-ANUL-CONC-" + id);
        }
    }

    @Test
    void nuevaPreviewInvalidaLaAnterior() throws Exception {
        String id = sufijo();
        String tokenViejo = sha256("token-viejo-" + id);
        String tokenNuevo = sha256("token-nuevo-" + id);

        try (Connection c = abrir()) {
            registrarPreview(c, tokenViejo, filaJson("EXT-VIEJO-" + id), "viejo-" + id + ".csv");
            registrarPreview(c, tokenNuevo, filaJson("EXT-NUEVO-" + id), "nuevo-" + id + ".csv");

            assertEquals("ANULADA", texto(c,
                    "SELECT Estado FROM dbo.ExtractoPrevisualizacion WHERE TokenHash=?", tokenViejo),
                    "La preview anterior debe quedar anulada");
            assertEquals("PENDIENTE", texto(c,
                    "SELECT Estado FROM dbo.ExtractoPrevisualizacion WHERE TokenHash=?", tokenNuevo));

            SQLException vencida = assertThrows(SQLException.class,
                    () -> importar(c, tokenViejo, PREFIX + "-IMP-VIEJO-" + id),
                    "Importar con el token reemplazado debe fallar");
            assertEquals(54163, vencida.getErrorCode(),
                    "El codigo debe indicar previsualizacion anulada/reemplazada");

            int importacion = importar(c, tokenNuevo, PREFIX + "-IMP-NUEVO-" + id);
            anularImportacion(c, importacion, PREFIX + "-ANUL-NUEVO-" + id);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Anulacion de conciliacion y permisos                                */
    /* ------------------------------------------------------------------ */

    @Test
    void conciliacionCreadaConfirmadaYAnuladaNoConservaItemsVigentes() throws Exception {
        String id = sufijo();
        String claveCrear = PREFIX + "-CONC-" + id;
        String claveConfirmar = PREFIX + "-CONF-" + id;
        String claveAnular = PREFIX + "-ANUL-CONC-" + id;

        try (Connection c = abrir()) {
            int idConciliacion = crearConciliacion(c, claveCrear, "2099-01-01", "2099-01-02");
            confirmarConciliacion(c, idConciliacion, claveConfirmar);
            anularConciliacion(c, idConciliacion, claveAnular);
            // Replay de la anulacion: no debe fallar ni cambiar la clave.
            anularConciliacion(c, idConciliacion, claveAnular);

            assertEquals("ANULADA", texto(c,
                    "SELECT Estado FROM dbo.Conciliacion WHERE IdConciliacion=?", idConciliacion));
            assertEquals(claveAnular, texto(c,
                    "SELECT ClaveAnulacion FROM dbo.Conciliacion WHERE IdConciliacion=?", idConciliacion));
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=? AND Vigente=1",
                    idConciliacion), "La anulacion no debe dejar items vigentes");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.AuditoriaFinanciera " +
                            "WHERE ClaveIdempotencia=? AND TipoOperacion='ANULAR_CONCILIACION'", claveAnular),
                    "Debe registrarse la auditoria de anulacion");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Idempotencia, periodos y concurrencia de borradores                 */
    /* ------------------------------------------------------------------ */

    @Test
    void replayDeCreacionConPayloadDistintoEsRechazado() throws Exception {
        String id = sufijo();
        String clave = PREFIX + "-REPLAY-" + id;
        try (Connection c = abrir()) {
            int idConciliacion = crearConciliacion(c, idCuenta, clave, "2099-07-01", "2099-07-02");

            SQLException replay = assertThrows(SQLException.class,
                    () -> crearConciliacion(c, idCuenta, clave, "2099-07-03", "2099-07-04"),
                    "Reutilizar la clave con otro contenido debe fallar");
            assertEquals(54116, replay.getErrorCode(), "El replay con payload distinto debe ser conflicto");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.Conciliacion WHERE ClaveIdempotencia=?", clave),
                    "El replay invalido no debe crear otra conciliacion");

            anularConciliacion(c, idConciliacion, PREFIX + "-ANUL-REPLAY-" + id);
        }
    }

    @Test
    void periodosIgualesEnCuentasDistintasSonPermitidos() throws Exception {
        String id = sufijo();
        String claveA = PREFIX + "-CTA-A-" + id;
        String claveB = PREFIX + "-CTA-B-" + id;
        try (Connection c = abrir()) {
            int primera = crearConciliacion(c, idCuenta, claveA, "2099-08-01", "2099-08-02");
            int segunda = crearConciliacion(c, idCuentaSecundaria, claveB, "2099-08-01", "2099-08-02");

            assertTrue(primera > 0 && segunda > 0, "Ambas cuentas deben poder conciliar el mismo periodo");
            assertNotEquals(primera, segunda, "Cada cuenta debe tener su propia conciliacion");

            anularConciliacion(c, primera, PREFIX + "-ANUL-A-" + id);
            anularConciliacion(c, segunda, PREFIX + "-ANUL-B-" + id);
        }
    }

    @Test
    void superposicionDePeriodoEnLaMismaCuentaEsRechazada() throws Exception {
        String id = sufijo();
        String clave1 = PREFIX + "-SUP-1-" + id;
        String clave2 = PREFIX + "-SUP-2-" + id;
        try (Connection c = abrir()) {
            int primera = crearConciliacion(c, idCuentaSecundaria, clave1, "2099-09-01", "2099-09-05");

            SQLException solapada = assertThrows(SQLException.class,
                    () -> crearConciliacion(c, idCuentaSecundaria, clave2, "2099-09-03", "2099-09-07"),
                    "Un periodo superpuesto debe rechazarse");
            assertEquals(54110, solapada.getErrorCode(), "La superposicion debe ser conflicto");
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.Conciliacion WHERE ClaveIdempotencia=?", clave2));

            anularConciliacion(c, primera, PREFIX + "-ANUL-SUP-" + id);
        }
    }

    @Test
    void claveDeCreacionNoPuedeReutilizarseParaRefrescar() throws Exception {
        String id = sufijo();
        String clave = PREFIX + "-CRUCE-OP-" + id;
        try (Connection c = abrir()) {
            int idConciliacion = crearConciliacion(c, idCuenta, clave, "2099-10-01", "2099-10-02");

            SQLException cruce = assertThrows(SQLException.class,
                    () -> refrescar(c, idConciliacion, clave),
                    "La clave de creacion no puede reutilizarse en un refresco");
            assertEquals(54155, cruce.getErrorCode(), "La reutilizacion cruzada debe ser conflicto");

            anularConciliacion(c, idConciliacion, PREFIX + "-ANUL-CRUCE-" + id);
        }
    }

    @Test
    void refrescoDeBorradorEsIdempotente() throws Exception {
        String id = sufijo();
        String claveRefresco = PREFIX + "-REFR-IDEM-" + id;
        try (Connection c = abrir()) {
            int idConciliacion = crearConciliacion(c, idCuentaSecundaria,
                    PREFIX + "-REFR-CONC-" + id, "2099-11-01", "2099-11-02");

            int[] primero = refrescar(c, idConciliacion, claveRefresco);
            int[] replay = refrescar(c, idConciliacion, claveRefresco);
            assertArrayEquals(primero, replay, "El replay debe devolver el mismo resultado");
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.AuditoriaFinanciera " +
                            "WHERE ClaveIdempotencia=? AND TipoOperacion='REFRESCAR_CONCILIACION'",
                    claveRefresco), "El replay no debe duplicar la auditoria");

            int[] segundaClave = refrescar(c, idConciliacion, PREFIX + "-REFR-IDEM-2-" + id);
            assertEquals(0, segundaClave[0] + segundaClave[1],
                    "Un nuevo refresco sin movimientos nuevos no debe insertar items");

            anularConciliacion(c, idConciliacion, PREFIX + "-ANUL-REFR-" + id);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Asociacion manual, desasociacion, liberacion y auditoria de bajas   */
    /* ------------------------------------------------------------------ */

    @Test
    void asociacionDesasociacionYLiberacionDeMovimientos() throws Exception {
        String id = sufijo();
        int cuenta = idCuenta;
        String claveCrear = PREFIX + "-ASOC-CONC-" + id;
        String claveImport = PREFIX + "-ASOC-IMP-" + id;
        String claveRefresco = PREFIX + "-ASOC-REFR-" + id;
        String tokenHash = sha256("token-asoc-" + id);
        String filas = "[" + filaJson(1, "2026-11-30", "111.11", 1, "EXT-ASOC-A-" + id) + ","
                + filaJson(2, "2026-11-30", "222.22", 1, "EXT-ASOC-B-" + id) + "]";

        try (Connection c = abrir()) {
            int idConciliacion = crearConciliacion(c, cuenta, claveCrear, "2026-11-30", "2026-11-30");

            long idPreview = registrarPreview(c, cuenta, tokenHash, filas, "asoc-" + id + ".csv");
            assertTrue(idPreview > 0, "La preview de asociacion debe registrarse");
            int idImportacion = importar(c, tokenHash, claveImport);

            int[] refresco = refrescar(c, idConciliacion, claveRefresco);
            assertEquals(2, refresco[1], "El refresco debe incorporar los dos movimientos externos");

            long itemExterno1 = longQuery(c,
                    "SELECT TOP 1 IdConciliacionItem FROM dbo.ConciliacionItem " +
                            "WHERE IdConciliacion=? AND IdExtractoMovimiento IS NOT NULL " +
                            "AND IdMovimientoFinanciero IS NULL AND Vigente=1 ORDER BY IdConciliacionItem",
                    idConciliacion);
            long itemExterno2 = longQuery(c,
                    "SELECT TOP 1 IdConciliacionItem FROM dbo.ConciliacionItem " +
                            "WHERE IdConciliacion=? AND IdExtractoMovimiento IS NOT NULL " +
                            "AND IdMovimientoFinanciero IS NULL AND Vigente=1 AND IdConciliacionItem<>? " +
                            "ORDER BY IdConciliacionItem",
                    idConciliacion, itemExterno1);
            long itemInterno = longQuery(c,
                    "SELECT TOP 1 IdConciliacionItem FROM dbo.ConciliacionItem " +
                            "WHERE IdConciliacion=? AND IdMovimientoFinanciero IS NOT NULL " +
                            "AND IdExtractoMovimiento IS NULL AND Vigente=1 ORDER BY IdConciliacionItem",
                    idConciliacion);
            long movimientoInterno = longQuery(c,
                    "SELECT IdMovimientoFinanciero FROM dbo.ConciliacionItem WHERE IdConciliacionItem=?",
                    itemInterno);
            long extractoExterno1 = longQuery(c,
                    "SELECT IdExtractoMovimiento FROM dbo.ConciliacionItem WHERE IdConciliacionItem=?",
                    itemExterno1);
            long movimientoFueraPeriodo = longQuery(c,
                    "SELECT TOP 1 IdMovimientoFinanciero FROM dbo.MovimientoFinanciero " +
                            "WHERE IdCuentaFinanciera=? AND Estado='CONFIRMADO' " +
                            "AND CAST(FechaMovimiento AS DATE) <> '2026-11-30' ORDER BY IdMovimientoFinanciero",
                    cuenta);

            SQLException fuera = assertThrows(SQLException.class,
                    () -> asociar(c, idConciliacion, itemExterno2, movimientoFueraPeriodo, null,
                            "Movimiento fuera del periodo"),
                    "No debe asociarse un movimiento fuera del periodo");
            assertEquals(54036, fuera.getErrorCode());

            asociar(c, idConciliacion, itemExterno1, movimientoInterno, null, "Asociacion manual valida");
            assertEquals("CONCILIADO", texto(c,
                    "SELECT Estado FROM dbo.ConciliacionItem WHERE IdConciliacionItem=?", itemExterno1));
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacionItem=? AND Vigente=1",
                    itemInterno), "El item interno absorbido debe quedar dado de baja");

            SQLException dobleUso = assertThrows(SQLException.class,
                    () -> asociar(c, idConciliacion, itemExterno2, movimientoInterno, null,
                            "Doble uso del mismo movimiento"),
                    "El mismo movimiento interno no puede usarse en dos items vigentes");
            assertEquals(54123, dobleUso.getErrorCode());

            SQLException sinMotivo = assertThrows(SQLException.class,
                    () -> desasociar(c, idConciliacion, itemExterno1, "   "),
                    "La desasociacion sin motivo debe rechazarse");
            assertEquals(54035, sinMotivo.getErrorCode());

            desasociar(c, idConciliacion, itemExterno1, "Desasociacion manual valida");
            assertEquals("PENDIENTE", texto(c,
                    "SELECT Estado FROM dbo.ConciliacionItem WHERE IdConciliacionItem=?", itemExterno1));
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem " +
                            "WHERE IdConciliacionItem=? AND IdMovimientoFinanciero IS NOT NULL", itemExterno1));
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=? AND Vigente=1 " +
                            "AND IdMovimientoFinanciero=? AND IdExtractoMovimiento IS NULL",
                    idConciliacion, movimientoInterno), "El interno debe quedar libre en un item nuevo");
            assertEquals("PENDIENTE", texto(c,
                    "SELECT Estado FROM dbo.ExtractoMovimiento WHERE IdExtractoMovimiento=?", extractoExterno1),
                    "El extracto liberado debe volver a PENDIENTE");

            SQLException yaDesasociado = assertThrows(SQLException.class,
                    () -> desasociar(c, idConciliacion, itemExterno1, "Segunda desasociacion"),
                    "No puede desasociarse un item que ya no esta conciliado");
            assertEquals(54133, yaDesasociado.getErrorCode());

            SQLException importacionProtegida = assertThrows(SQLException.class,
                    () -> anularImportacion(c, idImportacion, PREFIX + "-ASOC-ANUL-BLOQ-" + id),
                    "No debe anularse una importacion con movimientos en conciliaciones vigentes");
            assertEquals(54172, importacionProtegida.getErrorCode());

            int vigentesAntes = contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=? AND Vigente=1",
                    idConciliacion);
            assertEquals(1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItemEvento WHERE IdConciliacion=? AND TipoEvento='BAJA'",
                    idConciliacion), "La fusion manual del item interno debe registrar un evento BAJA");

            anularConciliacion(c, idConciliacion, PREFIX + "-ASOC-ANUL-CONC-" + id);
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=? AND Vigente=1",
                    idConciliacion), "La anulacion no debe dejar items vigentes");
            assertEquals(vigentesAntes + 1, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItemEvento WHERE IdConciliacion=? AND TipoEvento='BAJA'",
                    idConciliacion), "Cada item vigente y la fusion previa deben registrar su evento BAJA");

            anularImportacion(c, idImportacion, PREFIX + "-ASOC-ANUL-IMP-" + id);
            assertEquals("ANULADO", texto(c,
                    "SELECT Estado FROM dbo.ExtractoImportacion WHERE IdImportacion=?", idImportacion));
            assertEquals(2, contar(c,
                    "SELECT COUNT(*) FROM dbo.ExtractoMovimiento WHERE IdImportacion=? AND Estado='ANULADO'",
                    idImportacion), "Los movimientos externos deben quedar anulados");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Invariantes protegidos                                              */
    /* ------------------------------------------------------------------ */

    @Test
    void conciliacionesProtegidasYMovimientosCriticosPermanecenIntactos() throws Exception {
        try (Connection c = abrir()) {
            assertEquals("CONFIRMADA", texto(c,
                    "SELECT Estado FROM dbo.Conciliacion WHERE IdConciliacion=1"));
            assertEquals("6.00", texto(c,
                    "SELECT SaldoEsperado FROM dbo.Conciliacion WHERE IdConciliacion=1"));
            assertEquals("-3.00", texto(c,
                    "SELECT Diferencia FROM dbo.Conciliacion WHERE IdConciliacion=1"));
            assertEquals(6, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=1 AND Vigente=1"));
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.AuditoriaFinanciera " +
                            "WHERE Entidad='Conciliacion' AND IdEntidad='1' AND TipoOperacion='ANULAR_CONCILIACION'"),
                    "La conciliacion 1 no debe haber sido anulada");

            assertEquals("ANULADA", texto(c,
                    "SELECT Estado FROM dbo.Conciliacion WHERE IdConciliacion=2"));
            assertEquals(0, contar(c,
                    "SELECT COUNT(*) FROM dbo.ConciliacionItem WHERE IdConciliacion=2 AND Vigente=1"));

            for (int movimiento : new int[]{89, 99}) {
                assertEquals("CONFIRMADO", texto(c,
                        "SELECT Estado FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=?",
                        movimiento));
                assertEquals("100.00", texto(c,
                        "SELECT Importe FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=?",
                        movimiento));
                assertEquals("1", texto(c,
                        "SELECT Signo FROM dbo.MovimientoFinanciero WHERE IdMovimientoFinanciero=?",
                        movimiento));
            }

            assertEquals(105, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero"),
                    "Las pruebas de conciliacion no deben crear ni borrar movimientos financieros");
            assertEquals("45335.00", texto(c,
                    "SELECT SUM(Signo * Importe) FROM dbo.MovimientoFinanciero"),
                    "El total de movimientos financieros no debe cambiar");
            assertEquals(0, contar(c, "SELECT COUNT(*) FROM dbo.vw_Fin_Conciliacion_Inconsistencias"),
                    "La vista de inconsistencias debe permanecer en cero");
        }
    }

    @Test
    void firme38AppNoPuedeModificarTablasDeConciliacionDirectamente() throws Exception {
        try (Connection c = abrir()) {
            SQLException update = assertThrows(SQLException.class, () -> {
                try (Statement st = c.createStatement()) {
                    st.executeUpdate("UPDATE dbo.Conciliacion SET Observaciones = Observaciones WHERE 1=0");
                }
            }, "firme38_app no debe tener UPDATE directo");
            assertEquals(229, update.getErrorCode(), "El DENY debe devolver error 229");

            SQLException delete = assertThrows(SQLException.class, () -> {
                try (Statement st = c.createStatement()) {
                    st.executeUpdate("DELETE FROM dbo.ConciliacionItem WHERE 1=0");
                }
            }, "firme38_app no debe tener DELETE directo");
            assertEquals(229, delete.getErrorCode(), "El DENY debe devolver error 229");

            SQLException insert = assertThrows(SQLException.class, () -> {
                try (Statement st = c.createStatement()) {
                    st.executeUpdate("INSERT INTO dbo.ExtractoMovimiento " +
                            "(IdImportacion, IdCuentaFinanciera, NroFila, Fecha, Importe, Signo, Tipo, ClaveUnica, Estado) " +
                            "VALUES (1, 1, 999, '2099-01-01', 1, 1, 'TEST', 'X', 'PENDIENTE')");
                }
            }, "firme38_app no debe tener INSERT directo");
            assertEquals(229, insert.getErrorCode(), "El DENY debe devolver error 229");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers de SP                                                       */
    /* ------------------------------------------------------------------ */

    private static long registrarPreview(Connection c, String tokenHash, String filasJson, String nombreArchivo)
            throws SQLException {
        return registrarPreview(c, idCuenta, tokenHash, filasJson, nombreArchivo);
    }

    private static long registrarPreview(Connection c, int cuenta, String tokenHash, String filasJson,
                                         String nombreArchivo) throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Extracto_Preview_Registrar(?,?,?,?,?,?,?,?,?,?,?,?,?)}")) {
            cs.setInt(1, idAdmin);
            cs.setInt(2, cuenta);
            cs.setString(3, nombreArchivo);
            cs.setString(4, sha256(nombreArchivo));
            cs.setString(5, sha256(filasJson));
            cs.setString(6, filasJson);
            cs.setInt(7, 1);
            cs.setInt(8, 1);
            cs.setInt(9, 0);
            cs.setInt(10, 0);
            cs.setString(11, tokenHash);
            cs.setInt(12, 30);
            cs.registerOutParameter(13, Types.BIGINT);
            cs.execute();
            return cs.getLong(13);
        }
    }

    private static int importar(Connection c, String tokenHash, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Extracto_Importar(?,?,?,?,?,?,?,?,?)}")) {
            cs.setString(1, tokenHash);
            cs.setString(2, "TEST-CONC-104 integracion");
            cs.setString(3, clave);
            cs.setInt(4, idAdmin);
            cs.registerOutParameter(5, Types.INTEGER);
            cs.registerOutParameter(6, Types.INTEGER);
            cs.registerOutParameter(7, Types.INTEGER);
            cs.registerOutParameter(8, Types.INTEGER);
            cs.registerOutParameter(9, Types.INTEGER);
            cs.execute();
            return cs.getInt(5);
        }
    }

    private static void anularImportacion(Connection c, int idImportacion, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Fin_Extracto_Anular(?,?,?,?)}")) {
            cs.setInt(1, idImportacion);
            cs.setString(2, "TEST-CONC-104 anulacion de fixture");
            cs.setString(3, clave);
            cs.setInt(4, idAdmin);
            cs.execute();
        }
    }

    private static int crearConciliacion(Connection c, String clave, String desde, String hasta) throws SQLException {
        return crearConciliacion(c, idCuenta, clave, desde, hasta);
    }

    private static int crearConciliacion(Connection c, int cuenta, String clave, String desde, String hasta)
            throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Conciliacion_Crear(?,?,?,?,?,?,?,?,?)}")) {
            cs.setInt(1, cuenta);
            cs.setString(2, desde);
            cs.setString(3, hasta);
            cs.setBigDecimal(4, java.math.BigDecimal.ZERO);
            cs.setBigDecimal(5, java.math.BigDecimal.ZERO);
            cs.setString(6, "TEST-CONC-104 integracion");
            cs.setString(7, clave);
            cs.setInt(8, idAdmin);
            cs.registerOutParameter(9, Types.INTEGER);
            cs.execute();
            return cs.getInt(9);
        }
    }

    private static void confirmarConciliacion(Connection c, int idConciliacion, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Fin_Conciliacion_Confirmar(?,?,?)}")) {
            cs.setInt(1, idConciliacion);
            cs.setString(2, clave);
            cs.setInt(3, idAdmin);
            cs.execute();
        }
    }

    private static void anularConciliacion(Connection c, int idConciliacion, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Fin_Conciliacion_Anular(?,?,?,?)}")) {
            cs.setInt(1, idConciliacion);
            cs.setString(2, "TEST-CONC-104 anulacion de fixture");
            cs.setString(3, clave);
            cs.setInt(4, idAdmin);
            cs.execute();
        }
    }

    private static int[] refrescar(Connection c, int idConciliacion, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Conciliacion_Refrescar(?,?,?,?,?,?,?)}")) {
            cs.setInt(1, idConciliacion);
            cs.setString(2, clave);
            cs.setInt(3, idAdmin);
            cs.registerOutParameter(4, Types.INTEGER);
            cs.registerOutParameter(5, Types.INTEGER);
            cs.registerOutParameter(6, Types.DECIMAL);
            cs.registerOutParameter(7, Types.DECIMAL);
            cs.execute();
            return new int[]{cs.getInt(4), cs.getInt(5)};
        }
    }

    private static void asociar(Connection c, int idConciliacion, long idItem, Long idMovimiento,
                                Long idExtracto, String motivo) throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Conciliacion_Asociar(?,?,?,?,?,?)}")) {
            cs.setInt(1, idConciliacion);
            cs.setLong(2, idItem);
            if (idMovimiento == null) {
                cs.setNull(3, Types.BIGINT);
            } else {
                cs.setLong(3, idMovimiento);
            }
            if (idExtracto == null) {
                cs.setNull(4, Types.BIGINT);
            } else {
                cs.setLong(4, idExtracto);
            }
            cs.setInt(5, idAdmin);
            cs.setString(6, motivo);
            cs.execute();
        }
    }

    private static void desasociar(Connection c, int idConciliacion, long idItem, String motivo)
            throws SQLException {
        try (CallableStatement cs = c.prepareCall(
                "{call dbo.SP_Fin_Conciliacion_Desasociar(?,?,?,?)}")) {
            cs.setInt(1, idConciliacion);
            cs.setLong(2, idItem);
            cs.setInt(3, idAdmin);
            cs.setString(4, motivo);
            cs.execute();
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers generales                                                   */
    /* ------------------------------------------------------------------ */

    private static Connection abrir() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static void assertDbName(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT DB_NAME()")) {
            rs.next();
            String db = rs.getString(1);
            if (!"SIAM_TEST".equals(db)) {
                throw new IllegalStateException("ABORTADO: la prueba solo puede ejecutarse sobre SIAM_TEST, DB actual=" + db);
            }
        }
    }

    private interface OperacionConConexion<T> {
        T ejecutar(Connection c) throws SQLException;
    }

    private static <T> T conConexion(OperacionConConexion<T> operacion) throws SQLException {
        try (Connection c = abrir()) {
            return operacion.ejecutar(c);
        }
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private static String filaJson(String claveUnica) {
        return "[" + filaJson(1, "2099-01-01", "10.00", 1, claveUnica) + "]";
    }

    private static String filaJson(int nroFila, String fecha, String importe, int signo, String claveUnica) {
        return "{\"nroFila\":" + nroFila + ",\"fecha\":\"" + fecha + "\",\"importe\":" + importe +
                ",\"signo\":" + signo + ",\"tipo\":\"" + (signo < 0 ? "DEBITO" : "CREDITO") + "\"" +
                ",\"descripcion\":\"TEST-CONC-104\",\"referencia\":\"REF\"," +
                "\"idExterno\":\"EXT\",\"claveUnica\":\"" + claveUnica + "\"}";
    }

    private static String sha256(String valor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(valor.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static int contar(Connection c, String sql, Object... args) throws SQLException {
        return (int) longQuery(c, sql, args);
    }

    private static long longQuery(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "La consulta no devolvio filas: " + sql);
                return rs.getLong(1);
            }
        }
    }

    private static String texto(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "La consulta no devolvio filas: " + sql);
                return rs.getString(1);
            }
        }
    }

    private static int[] ejecutarConcurrente(Callable<Integer> a, Callable<Integer> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrera = new CyclicBarrier(2);
        try {
            Callable<Integer> ta = () -> { barrera.await(15, TimeUnit.SECONDS); return a.call(); };
            Callable<Integer> tb = () -> { barrera.await(15, TimeUnit.SECONDS); return b.call(); };
            Future<Integer> fa = pool.submit(ta);
            Future<Integer> fb = pool.submit(tb);
            return new int[]{fa.get(60, TimeUnit.SECONDS), fb.get(60, TimeUnit.SECONDS)};
        } finally {
            pool.shutdownNow();
        }
    }
}
