package com.firme38.stock.integration;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
 * Reserva 1 de 10.2.1: pruebas de integracion reales y opt-in contra SIAM_TEST.
 *
 * Se habilitan solo con SIAM_TEST_INTEGRATION=true y credenciales por entorno:
 *   SIAM_TEST_DB_PASSWORD (obligatoria)
 *   SIAM_TEST_DB_USER     (opcional, por defecto firme38_app)
 *   SIAM_TEST_JDBC_URL    (opcional, por defecto instancia SQLEXPRESS / SIAM_TEST)
 *
 * Reglas de seguridad aplicadas:
 * - verifica DB_NAME() = SIAM_TEST antes de cualquier escritura;
 * - todos los datos nuevos usan el prefijo TEST-CAJA-1021;
 * - no elimina datos previos ni modifica el historico;
 * - las escrituras se hacen exclusivamente via SP (firme38_app no tiene DML).
 */
@EnabledIfEnvironmentVariable(named = "SIAM_TEST_INTEGRATION", matches = "(?i)true")
class Subetapa1021SiamTestIntegrationTest {

    private static final String PREFIX = "TEST-CAJA-1021";
    private static final String DEFAULT_URL =
            "jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true";

    private static String url;
    private static String user;
    private static String password;

    @BeforeAll
    static void configurar() throws Exception {
        password = System.getenv("SIAM_TEST_DB_PASSWORD");
        Assumptions.assumeTrue(password != null && !password.isBlank(),
                "SIAM_TEST_DB_PASSWORD no configurada: prueba de integracion NO EJECUTADA");
        url = Optional.ofNullable(System.getenv("SIAM_TEST_JDBC_URL")).filter(s -> !s.isBlank()).orElse(DEFAULT_URL);
        user = Optional.ofNullable(System.getenv("SIAM_TEST_DB_USER")).filter(s -> !s.isBlank()).orElse("firme38_app");
        try (Connection c = abrir()) {
            assertDbName(c);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Reserva 2: idempotencia secuencial y concurrente                    */
    /* ------------------------------------------------------------------ */

    @Test
    void pagoCompraReplayDevuelveMismoIdYRechazaPayloadDistinto() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int idCompra = registrarCompra(c, "TEST-CAJA-1021-PC-" + id);
            String clave = clave("PC", id);

            int pago1 = pagarCompra(c, idCompra, new BigDecimal("5.00"), clave);
            int pago2 = pagarCompra(c, idCompra, new BigDecimal("5.00"), clave);

            assertEquals(pago1, pago2, "El replay debe devolver el mismo pago");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.PagoCompra WHERE ClaveIdempotencia=?", clave),
                    "El replay no debe duplicar PagoCompra");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero WHERE Origen='PAGO_COMPRA' AND IdOrigen=?", pago1),
                    "El replay no debe duplicar el movimiento financiero");

            SQLException mismatch = assertThrows(SQLException.class,
                    () -> pagarCompra(c, idCompra, new BigDecimal("4.00"), clave),
                    "Misma clave con otro importe debe fallar");
            assertEquals(52718, mismatch.getErrorCode(),
                    "El codigo de negocio debe ser 52718 (payload distinto)");
        }
    }

    @Test
    void reversionReplayDevuelveMismoIdYRechazaOtroMovimiento() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int compraA = registrarCompra(c, "TEST-CAJA-1021-RVA-" + id);
            int pagoA = pagarCompra(c, compraA, new BigDecimal("5.00"), clave("RPCA", id));
            long movA = movimientoDePagoCompra(c, pagoA);

            int compraB = registrarCompra(c, "TEST-CAJA-1021-RVB-" + id);
            int pagoB = pagarCompra(c, compraB, new BigDecimal("5.00"), clave("RPCB", id));
            long movB = movimientoDePagoCompra(c, pagoB);

            String claveRev = clave("REV", id);
            long rev1 = reversar(c, movA, "TEST-CAJA-1021 reversion A", claveRev, null);
            long rev2 = reversar(c, movA, "TEST-CAJA-1021 reversion A", claveRev, null);

            assertEquals(rev1, rev2, "El replay de la reversion debe devolver el mismo id");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado=?", movA),
                    "El replay no debe duplicar la reversion");

            SQLException mismatch = assertThrows(SQLException.class,
                    () -> reversar(c, movB, "TEST-CAJA-1021 reversion B", claveRev, null),
                    "La misma clave no puede reversar otro movimiento");
            assertEquals(53012, mismatch.getErrorCode(),
                    "El codigo de negocio debe ser 53012 (reversion de otro movimiento)");
        }
    }

    @Test
    void abrirSesionReplayExistenteNoCreaOtraSesionYRechazaPayloadDistinto() throws Exception {
        try (Connection c = abrir()) {
            // Sesion de fixture ya existente: caja 2, usuario 8, importe 7.00.
            String clave = "TEST-CAJA-1021-CONC-SESION";
            int sesion = abrirSesion(c, 2, 8, new BigDecimal("7.00"), clave);
            assertEquals(12, sesion, "El replay debe devolver la sesion ya creada");

            SQLException mismatch = assertThrows(SQLException.class,
                    () -> abrirSesion(c, 2, 8, new BigDecimal("8.00"), clave),
                    "Misma clave con otro importe debe fallar");
            assertEquals(52008, mismatch.getErrorCode(),
                    "El codigo de negocio debe ser 52008 (payload distinto)");
        }
    }

    @Test
    void pagoCompraConcurrenteMismaClaveProduceUnSoloEfecto() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int idCompra = registrarCompra(c, "TEST-CAJA-1021-PCC-" + id);
            String clave = clave("PCC", id);

            int[] ids = ejecutarConcurrente(
                    () -> conConexion(cn -> pagarCompra(cn, idCompra, new BigDecimal("5.00"), clave)),
                    () -> conConexion(cn -> pagarCompra(cn, idCompra, new BigDecimal("5.00"), clave)));

            assertEquals(ids[0], ids[1], "Ambas solicitudes concurrentes deben recibir el mismo pago");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.PagoCompra WHERE ClaveIdempotencia=?", clave),
                    "La carrera no debe duplicar PagoCompra");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero WHERE Origen='PAGO_COMPRA' AND IdOrigen=?", ids[0]),
                    "La carrera no debe duplicar el movimiento financiero");
        }
    }

    @Test
    void reversionConcurrenteMismaClaveProduceUnaSolaReversion() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int idCompra = registrarCompra(c, "TEST-CAJA-1021-RVC-" + id);
            int pago = pagarCompra(c, idCompra, new BigDecimal("5.00"), clave("RVCP", id));
            long movimiento = movimientoDePagoCompra(c, pago);
            String claveRev = clave("RVCC", id);

            long[] ids = ejecutarConcurrenteLong(
                    () -> conConexion(cn -> reversar(cn, movimiento, "TEST-CAJA-1021 reversion concurrente", claveRev, null)),
                    () -> conConexion(cn -> reversar(cn, movimiento, "TEST-CAJA-1021 reversion concurrente", claveRev, null)));

            assertEquals(ids[0], ids[1], "Ambas reversiones concurrentes deben devolver el mismo id");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado=?", movimiento),
                    "La carrera no debe duplicar la reversion");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Anulaciones y compensacion de stock                                 */
    /* ------------------------------------------------------------------ */

    @Test
    void anulacionCompraRecibidaCompensaStock() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int stockInicial = stock(c, 1);
            int idCompra = registrarCompra(c, "TEST-CAJA-1021-ACR-" + id);
            recibirCompra(c, idCompra);
            assertEquals(stockInicial + 1, stock(c, 1), "Recibir la compra debe sumar stock");

            String clave = clave("ACR", id);
            anularCompra(c, idCompra, "TEST-CAJA-1021 anulacion recibida", clave);

            assertEquals("ANULADA", texto(c, "SELECT Estado FROM dbo.Compra WHERE IdCompra=?", idCompra));
            assertEquals(stockInicial, stock(c, 1), "Anular la compra RECIBIDA debe devolver el stock");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoStock WHERE IdCompra=? AND TipoMovimiento='SALIDA'", idCompra),
                    "Debe existir el movimiento compensatorio SALIDA");
            assertTrue(stock(c, 1) >= 0, "El stock nunca debe quedar negativo");
        }
    }

    @Test
    void anulacionVentaConPagoRevierteCobroYStock() throws Exception {
        String id = sufijo();
        try (Connection c = abrir()) {
            int stockInicial = stock(c, 1);
            int idVenta = registrarVenta(c, 1, 1);
            assertEquals(stockInicial - 1, stock(c, 1), "La venta debe descontar stock");

            BigDecimal total = decimal(c, "SELECT Total FROM dbo.Venta WHERE IdVenta=?", idVenta);
            int pago = pagarVenta(c, idVenta, total, clave("PV", id));
            long movimiento = longQuery(c,
                    "SELECT IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='COBRO_VENTA' AND IdOrigen=? AND Estado='CONFIRMADO'",
                    pago);

            anularVenta(c, idVenta, "TEST-CAJA-1021 anulacion venta", clave("AV", id));

            assertEquals("ANULADA", texto(c, "SELECT Estado FROM dbo.Venta WHERE IdVenta=?", idVenta));
            assertEquals("ANULADO", texto(c, "SELECT Estado FROM dbo.PagoVenta WHERE IdPagoVenta=?", pago));
            assertEquals(stockInicial, stock(c, 1), "La anulacion debe devolver el stock");
            assertEquals(1, contar(c, "SELECT COUNT(*) FROM dbo.MovimientoFinanciero WHERE TipoMovimiento='REVERSION' AND IdMovimientoReversado=?", movimiento),
                    "Debe existir la reversion del cobro");
        }
    }

    /* ------------------------------------------------------------------ */
    /* Reserva 3: reportes preexistentes y auditoria de fallos             */
    /* ------------------------------------------------------------------ */

    @Test
    void vistaDeAlertasEsLegibleSinPermisoSobreTablaBase() throws Exception {
        try (Connection c = abrir()) {
            assertTrue(contar(c, "SELECT COUNT(*) FROM dbo.vw_ReporteAlertasStock") >= 0,
                    "La vista de alertas debe ser legible por firme38_app");

            SQLException denied = assertThrows(SQLException.class,
                    () -> contar(c, "SELECT COUNT(*) FROM dbo.AlertaStock"),
                    "firme38_app no debe poder leer la tabla base AlertaStock");
            assertEquals(229, denied.getErrorCode(),
                    "El acceso directo a AlertaStock debe seguir denegado (error 229)");
        }
    }

    @Test
    void auditoriaFalloPersisteViaSpSinErrorDePermiso() throws Exception {
        String token = PREFIX + "-IT-AUD-" + sufijo();
        try (Connection c = abrir()) {
            try (CallableStatement cs = c.prepareCall("{call dbo.SP_AuditoriaFinancieraFallo_Registrar(?,?,?,?,?,?,?)}")) {
                cs.setInt(1, 1);
                cs.setString(2, "IT_AUDITORIA_FALLO");
                cs.setString(3, "TestIntegracion");
                cs.setString(4, token);
                cs.setString(5, token);
                cs.setInt(6, 52718);
                cs.setString(7, token);
                cs.execute();
            }
            // La tabla AuditoriaFinancieraFallo no es legible por firme38_app (denydatawriter).
            // Se deja el token para verificacion administrativa posterior con sqlcmd -E.
            Path evidencia = Paths.get("target", "test-evidence");
            Files.createDirectories(evidencia);
            Files.writeString(evidencia.resolve("auditoria-fallo-token.txt"), token, StandardCharsets.UTF_8);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers de conexion y acceso a SPs                                  */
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

    private static String clave(String tipo, String id) {
        String k = PREFIX + "-IT-" + tipo + "-" + id;
        assertTrue(k.length() <= 80, "La clave de idempotencia no puede superar 80 caracteres");
        return k;
    }

    private static int registrarCompra(Connection c, String nro) throws SQLException {
        assertTrue(nro.length() <= 30, "NroComprobante no puede superar 30 caracteres: " + nro);
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_RegistrarCompra(?,?,?,?,?,?)}")) {
            cs.setInt(1, 1);
            cs.setInt(2, 1);
            cs.setInt(3, 1);
            cs.setInt(4, 1);
            cs.setBigDecimal(5, new BigDecimal("5.00"));
            cs.setString(6, nro);
            cs.execute();
            try (ResultSet rs = cs.getResultSet()) {
                assertTrue(rs != null && rs.next(), "SP_RegistrarCompra debe devolver IdCompraGenerada");
                return rs.getInt("IdCompraGenerada");
            }
        }
    }

    private static void recibirCompra(Connection c, int idCompra) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_RecibirCompra(?,?)}")) {
            cs.setInt(1, idCompra);
            cs.setInt(2, 1);
            cs.execute();
        }
    }

    private static int pagarCompra(Connection c, int idCompra, BigDecimal importe, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_RegistrarPagoCompra(?,?,?,?,?,?,?,?,?)}")) {
            cs.setInt(1, idCompra);
            cs.setInt(2, 1);
            cs.setInt(3, 1);
            cs.setNull(4, Types.INTEGER);
            cs.setBigDecimal(5, importe);
            cs.setInt(6, 1);
            cs.setString(7, "TEST-CAJA-1021 integracion pago compra");
            cs.setString(8, clave);
            cs.registerOutParameter(9, Types.INTEGER);
            cs.execute();
            return cs.getInt(9);
        }
    }

    private static long reversar(Connection c, long idMovimiento, String motivo, String clave, Integer idSesion) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_ReversarMovimiento(?,?,?,?,?,?)}")) {
            cs.setLong(1, idMovimiento);
            cs.setInt(2, 1);
            cs.setString(3, motivo);
            cs.setString(4, clave);
            cs.registerOutParameter(5, Types.BIGINT);
            if (idSesion == null) cs.setNull(6, Types.INTEGER); else cs.setInt(6, idSesion);
            cs.execute();
            return cs.getLong(5);
        }
    }

    private static int abrirSesion(Connection c, int idCaja, int idUsuario, BigDecimal importe, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_AbrirSesion(?,?,?,?,?,?)}")) {
            cs.setInt(1, idCaja);
            cs.setInt(2, idUsuario);
            cs.setBigDecimal(3, importe);
            cs.setString(4, "TEST-CAJA-1021 integracion replay apertura");
            cs.setString(5, clave);
            cs.registerOutParameter(6, Types.INTEGER);
            cs.execute();
            return cs.getInt(6);
        }
    }

    private static void anularCompra(Connection c, int idCompra, String motivo, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_AnularCompraConReversion(?,?,?,?,?)}")) {
            cs.setInt(1, idCompra);
            cs.setInt(2, 1);
            cs.setString(3, motivo);
            cs.setString(4, clave);
            cs.setNull(5, Types.INTEGER);
            cs.execute();
        }
    }

    private static int registrarVenta(Connection c, int idVariante, int cantidad) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_RegistrarVenta(?,?,?,?,?,?)}")) {
            cs.setNull(1, Types.INTEGER);
            cs.setInt(2, 1);
            cs.setString(3, "EFECTIVO");
            cs.setInt(4, idVariante);
            cs.setInt(5, cantidad);
            cs.setBigDecimal(6, BigDecimal.ZERO);
            cs.execute();
            try (ResultSet rs = cs.getResultSet()) {
                assertTrue(rs != null && rs.next(), "SP_RegistrarVenta debe devolver IdVentaGenerada");
                return rs.getInt("IdVentaGenerada");
            }
        }
    }

    private static int pagarVenta(Connection c, int idVenta, BigDecimal importe, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_RegistrarPagoVenta(?,?,?,?,?,?,?,?,?,?)}")) {
            cs.setInt(1, idVenta);
            cs.setInt(2, 1);
            cs.setInt(3, 1);
            cs.setNull(4, Types.INTEGER);
            cs.setBigDecimal(5, importe);
            cs.setBigDecimal(6, importe);
            cs.setInt(7, 1);
            cs.setString(8, "TEST-CAJA-1021 integracion cobro venta");
            cs.setString(9, clave);
            cs.registerOutParameter(10, Types.INTEGER);
            cs.execute();
            return cs.getInt(10);
        }
    }

    private static void anularVenta(Connection c, int idVenta, String motivo, String clave) throws SQLException {
        try (CallableStatement cs = c.prepareCall("{call dbo.SP_Caja_AnularVentaConReversion(?,?,?,?,?)}")) {
            cs.setInt(1, idVenta);
            cs.setInt(2, 1);
            cs.setString(3, motivo);
            cs.setString(4, clave);
            cs.setNull(5, Types.INTEGER);
            cs.execute();
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers de lectura y concurrencia                                   */
    /* ------------------------------------------------------------------ */

    private static int stock(Connection c, int idVariante) throws SQLException {
        return (int) longQuery(c, "SELECT StockActual FROM dbo.VarianteProducto WHERE IdVariante=?", idVariante);
    }

    private static long movimientoDePagoCompra(Connection c, int idPago) throws SQLException {
        return longQuery(c,
                "SELECT IdMovimientoFinanciero FROM dbo.MovimientoFinanciero WHERE Origen='PAGO_COMPRA' AND IdOrigen=? AND Estado='CONFIRMADO'",
                idPago);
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

    private static BigDecimal decimal(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "La consulta no devolvio filas: " + sql);
                return rs.getBigDecimal(1);
            }
        }
    }

    private static int[] ejecutarConcurrente(Callable<Integer> a, Callable<Integer> b) throws Exception {
        long[] r = ejecutarConcurrenteLong(
                () -> (long) a.call(),
                () -> (long) b.call());
        return new int[]{(int) r[0], (int) r[1]};
    }

    private static long[] ejecutarConcurrenteLong(Callable<Long> a, Callable<Long> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrera = new CyclicBarrier(2);
        try {
            Callable<Long> ta = () -> { barrera.await(15, TimeUnit.SECONDS); return a.call(); };
            Callable<Long> tb = () -> { barrera.await(15, TimeUnit.SECONDS); return b.call(); };
            Future<Long> fa = pool.submit(ta);
            Future<Long> fb = pool.submit(tb);
            return new long[]{fa.get(60, TimeUnit.SECONDS), fb.get(60, TimeUnit.SECONDS)};
        } finally {
            pool.shutdownNow();
        }
    }
}
