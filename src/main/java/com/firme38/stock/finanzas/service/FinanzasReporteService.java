package com.firme38.stock.finanzas.service;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.report.util.ReporteFechaResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reportes financieros de la Etapa 10.4.2.
 *
 * Definicion: los importes de caja se calculan en base caja sobre
 * MovimientoFinanciero en estado CONFIRMADO. Las ventas devengadas se
 * exponen como KPI auxiliar y no se suman a los ingresos de caja para
 * evitar doble conteo con los cobros.
 */
@Service
@Transactional(readOnly = true)
public class FinanzasReporteService {

    private static final String EXCLUIR_TRANSFERENCIAS =
            "('APERTURA','CIERRE','TRASPASO','TRANSFERENCIA')";
    private static final String EXCLUIR_INGRESOS =
            "('APERTURA','CIERRE','COBRO_VENTA','TRASPASO','TRANSFERENCIA','REVERSION')";
    private static final String EXCLUIR_EGRESOS =
            "('APERTURA','CIERRE','GASTO','PAGO_COMPRA','PAGO_OBLIGACION','TRASPASO','TRANSFERENCIA','REVERSION')";

    private final JdbcTemplate jdbcTemplate;

    public FinanzasReporteService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /* ------------------------------------------------------------------ */
    /* Resumen financiero                                                 */
    /* ------------------------------------------------------------------ */

    public ResumenFinancieroDTO resumen(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        PeriodoDTO periodoDto = periodo(rango);

        Map<String, Object> actual = agregadosCaja(rango.desde(), rango.hasta());
        Map<String, Object> anterior = agregadosCaja(periodoDto.desdeAnterior(), periodoDto.hastaAnterior());

        BigDecimal ingresosCobros = valor(actual, "cobros");
        BigDecimal otrosIngresos = valor(actual, "otrosIngresos");
        BigDecimal ajustes = valor(actual, "ajustes");
        BigDecimal egresosGastos = valor(actual, "gastos");
        BigDecimal egresosCompras = valor(actual, "compras");
        BigDecimal egresosObligaciones = valor(actual, "obligaciones");
        BigDecimal otrosEgresos = valor(actual, "otrosEgresos");
        BigDecimal transferencias = valor(actual, "transferencias");
        BigDecimal totalIngresos = valor(actual, "totalIngresos");
        BigDecimal totalEgresos = valor(actual, "totalEgresos");
        BigDecimal resultado = totalIngresos.subtract(totalEgresos);
        BigDecimal resultadoAnterior = valor(anterior, "totalIngresos").subtract(valor(anterior, "totalEgresos"));

        BigDecimal ingresosVentas = jdbcTemplate.queryForObject(
                "SELECT ISNULL(SUM(Total),0) FROM dbo.Venta WHERE Estado = 'CONFIRMADA' " +
                        "AND Fecha >= ? AND Fecha < ?", BigDecimal.class,
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        return new ResumenFinancieroDTO(periodoDto, ingresosVentas, ingresosCobros, otrosIngresos,
                egresosGastos, egresosCompras, egresosObligaciones, otrosEgresos, transferencias, ajustes,
                totalIngresos, totalEgresos, resultado, resultadoAnterior,
                variacion(resultado, resultadoAnterior), saldosCuenta(rango));
    }

    private Map<String, Object> agregadosCaja(LocalDate desde, LocalDate hasta) {
        return jdbcTemplate.query(
                "SELECT " +
                        "ISNULL(SUM(CASE WHEN Origen = 'COBRO_VENTA' THEN Importe ELSE 0 END), 0) AS cobros, " +
                        "ISNULL(SUM(CASE WHEN Signo = 1 AND Origen NOT IN " + EXCLUIR_INGRESOS +
                        " THEN Importe ELSE 0 END), 0) AS otrosIngresos, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'REVERSION' THEN Signo * Importe ELSE 0 END), 0) AS ajustes, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'GASTO' THEN Importe ELSE 0 END), 0) AS gastos, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'PAGO_COMPRA' THEN Importe ELSE 0 END), 0) AS compras, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'PAGO_OBLIGACION' THEN Importe ELSE 0 END), 0) AS obligaciones, " +
                        "ISNULL(SUM(CASE WHEN Signo = -1 AND Origen NOT IN " + EXCLUIR_EGRESOS +
                        " THEN Importe ELSE 0 END), 0) AS otrosEgresos, " +
                        "ISNULL(SUM(CASE WHEN Origen IN ('TRASPASO','TRANSFERENCIA') THEN Importe ELSE 0 END), 0) AS transferencias, " +
                        "ISNULL(SUM(CASE WHEN Signo = 1 AND Origen NOT IN " + EXCLUIR_TRANSFERENCIAS +
                        " THEN Importe ELSE 0 END), 0) AS totalIngresos, " +
                        "ISNULL(SUM(CASE WHEN Signo = -1 AND Origen NOT IN " + EXCLUIR_TRANSFERENCIAS +
                        " THEN Importe ELSE 0 END), 0) AS totalEgresos " +
                        "FROM dbo.MovimientoFinanciero WHERE Estado = 'CONFIRMADO' " +
                        "AND FechaMovimiento >= ? AND FechaMovimiento < ?",
                rs -> {
                    Map<String, Object> resultado = new LinkedHashMap<>();
                    if (rs.next()) {
                        resultado.put("cobros", rs.getBigDecimal("cobros"));
                        resultado.put("otrosIngresos", rs.getBigDecimal("otrosIngresos"));
                        resultado.put("ajustes", rs.getBigDecimal("ajustes"));
                        resultado.put("gastos", rs.getBigDecimal("gastos"));
                        resultado.put("compras", rs.getBigDecimal("compras"));
                        resultado.put("obligaciones", rs.getBigDecimal("obligaciones"));
                        resultado.put("otrosEgresos", rs.getBigDecimal("otrosEgresos"));
                        resultado.put("transferencias", rs.getBigDecimal("transferencias"));
                        resultado.put("totalIngresos", rs.getBigDecimal("totalIngresos"));
                        resultado.put("totalEgresos", rs.getBigDecimal("totalEgresos"));
                    }
                    return resultado;
                },
                inicio(desde), finExclusivo(hasta));
    }

    private List<SaldoCuentaDTO> saldosCuenta(ReporteFechaResolver.Rango rango) {
        return jdbcTemplate.query(
                "SELECT cf.IdCuentaFinanciera, cf.Nombre, cf.Tipo, " +
                        "ISNULL(SUM(CASE WHEN m.FechaMovimiento < ? THEN m.Signo * m.Importe ELSE 0 END), 0) AS SaldoAnterior, " +
                        "ISNULL(SUM(CASE WHEN m.FechaMovimiento < ? THEN m.Signo * m.Importe ELSE 0 END), 0) AS Saldo " +
                        "FROM dbo.CuentaFinanciera cf " +
                        "LEFT JOIN dbo.MovimientoFinanciero m ON m.IdCuentaFinanciera = cf.IdCuentaFinanciera " +
                        "AND m.Estado = 'CONFIRMADO' " +
                        "WHERE cf.Estado = 'ACTIVA' " +
                        "GROUP BY cf.IdCuentaFinanciera, cf.Nombre, cf.Tipo ORDER BY cf.Nombre",
                (rs, i) -> {
                    BigDecimal saldo = rs.getBigDecimal("Saldo");
                    BigDecimal anterior = rs.getBigDecimal("SaldoAnterior");
                    return new SaldoCuentaDTO(rs.getInt("IdCuentaFinanciera"), rs.getString("Nombre"),
                            rs.getString("Tipo"), saldo, anterior, saldo.subtract(anterior));
                },
                inicio(rango.desde()), finExclusivo(rango.hasta()));
    }

    /* ------------------------------------------------------------------ */
    /* Flujo de caja                                                      */
    /* ------------------------------------------------------------------ */

    public FlujoCajaDTO flujoCaja(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        Map<LocalDate, Map<String, BigDecimal>> porDia = new LinkedHashMap<>();
        jdbcTemplate.query(
                "SELECT CAST(FechaMovimiento AS DATE) AS Dia, " +
                        "ISNULL(SUM(CASE WHEN Signo = 1 AND Origen NOT IN " + EXCLUIR_TRANSFERENCIAS +
                        " THEN Importe ELSE 0 END), 0) AS Ingresos, " +
                        "ISNULL(SUM(CASE WHEN Signo = -1 AND Origen NOT IN " + EXCLUIR_TRANSFERENCIAS +
                        " THEN Importe ELSE 0 END), 0) AS Egresos, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'GASTO' THEN Importe ELSE 0 END), 0) AS Gastos, " +
                        "ISNULL(SUM(CASE WHEN Origen = 'COBRO_VENTA' THEN Importe ELSE 0 END), 0) AS Cobros, " +
                        "ISNULL(SUM(CASE WHEN Origen IN ('PAGO_COMPRA','PAGO_OBLIGACION') THEN Importe ELSE 0 END), 0) AS Pagos, " +
                        "ISNULL(SUM(CASE WHEN Origen IN ('TRASPASO','TRANSFERENCIA') THEN Importe ELSE 0 END), 0) AS Traspasos " +
                        "FROM dbo.MovimientoFinanciero WHERE Estado = 'CONFIRMADO' " +
                        "AND FechaMovimiento >= ? AND FechaMovimiento < ? " +
                        "GROUP BY CAST(FechaMovimiento AS DATE)",
                rs -> {
                    Map<String, BigDecimal> dia = new LinkedHashMap<>();
                    dia.put("ingresos", rs.getBigDecimal("Ingresos"));
                    dia.put("egresos", rs.getBigDecimal("Egresos"));
                    dia.put("gastos", rs.getBigDecimal("Gastos"));
                    dia.put("cobros", rs.getBigDecimal("Cobros"));
                    dia.put("pagos", rs.getBigDecimal("Pagos"));
                    dia.put("traspasos", rs.getBigDecimal("Traspasos"));
                    porDia.put(rs.getDate("Dia").toLocalDate(), dia);
                },
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        BigDecimal saldoAcumulado = jdbcTemplate.queryForObject(
                "SELECT ISNULL(SUM(Signo * Importe), 0) FROM dbo.MovimientoFinanciero " +
                        "WHERE Estado = 'CONFIRMADO' AND FechaMovimiento < ?",
                BigDecimal.class, inicio(rango.desde()));

        List<FlujoCajaDiaDTO> dias = new ArrayList<>();
        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalEgresos = BigDecimal.ZERO;
        BigDecimal totalGastos = BigDecimal.ZERO;
        BigDecimal totalCobros = BigDecimal.ZERO;
        BigDecimal totalPagos = BigDecimal.ZERO;
        BigDecimal totalTraspasos = BigDecimal.ZERO;

        LocalDate cursor = rango.desde();
        while (!cursor.isAfter(rango.hasta())) {
            Map<String, BigDecimal> dia = porDia.getOrDefault(cursor, Map.of());
            BigDecimal ingresos = valor(dia, "ingresos");
            BigDecimal egresos = valor(dia, "egresos");
            BigDecimal gastos = valor(dia, "gastos");
            BigDecimal cobros = valor(dia, "cobros");
            BigDecimal pagos = valor(dia, "pagos");
            BigDecimal traspasos = valor(dia, "traspasos");
            saldoAcumulado = saldoAcumulado.add(ingresos).subtract(egresos);
            dias.add(new FlujoCajaDiaDTO(cursor, ingresos, egresos, gastos, cobros, pagos, traspasos, saldoAcumulado));
            totalIngresos = totalIngresos.add(ingresos);
            totalEgresos = totalEgresos.add(egresos);
            totalGastos = totalGastos.add(gastos);
            totalCobros = totalCobros.add(cobros);
            totalPagos = totalPagos.add(pagos);
            totalTraspasos = totalTraspasos.add(traspasos);
            cursor = cursor.plusDays(1);
        }

        return new FlujoCajaDTO(periodo(rango), dias, totalIngresos, totalEgresos, totalGastos,
                totalCobros, totalPagos, totalTraspasos, saldoAcumulado);
    }

    /* ------------------------------------------------------------------ */
    /* Ventas                                                             */
    /* ------------------------------------------------------------------ */

    public VentasReporteDTO ventas(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        PeriodoDTO periodoDto = periodo(rango);

        Map<String, Object> actual = agregadoVentas(rango.desde(), rango.hasta());
        BigDecimal totalAnterior = jdbcTemplate.queryForObject(
                "SELECT ISNULL(SUM(Total),0) FROM dbo.Venta WHERE Estado = 'CONFIRMADA' " +
                        "AND Fecha >= ? AND Fecha < ?", BigDecimal.class,
                inicio(periodoDto.desdeAnterior()), finExclusivo(periodoDto.hastaAnterior()));

        List<VentaPeriodoDTO> evolucion = jdbcTemplate.query(
                "SELECT CAST(Fecha AS DATE) AS Dia, COUNT(*) AS Cantidad, ISNULL(SUM(Total),0) AS Total " +
                        "FROM dbo.Venta WHERE Estado = 'CONFIRMADA' AND Fecha >= ? AND Fecha < ? " +
                        "GROUP BY CAST(Fecha AS DATE) ORDER BY Dia",
                (rs, i) -> new VentaPeriodoDTO(rs.getDate("Dia").toLocalDate(), rs.getLong("Cantidad"),
                        rs.getBigDecimal("Total")),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        List<VentaMedioPagoDTO> medios = jdbcTemplate.query(
                "SELECT MedioPago, COUNT(*) AS Cantidad, ISNULL(SUM(Total),0) AS Total " +
                        "FROM dbo.Venta WHERE Estado = 'CONFIRMADA' AND Fecha >= ? AND Fecha < ? " +
                        "GROUP BY MedioPago ORDER BY Total DESC",
                (rs, i) -> new VentaMedioPagoDTO(rs.getString("MedioPago"), rs.getLong("Cantidad"),
                        rs.getBigDecimal("Total")),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        return new VentasReporteDTO(periodoDto, ((Number) actual.get("cantidad")).longValue(),
                (BigDecimal) actual.get("total"), ((Number) actual.get("anuladas")).longValue(),
                (BigDecimal) actual.get("totalAnulado"), evolucion, medios,
                variacion((BigDecimal) actual.get("total"), totalAnterior));
    }

    private Map<String, Object> agregadoVentas(LocalDate desde, LocalDate hasta) {
        return jdbcTemplate.query(
                "SELECT " +
                        "ISNULL(SUM(CASE WHEN Estado = 'CONFIRMADA' THEN 1 ELSE 0 END), 0) AS cantidad, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'CONFIRMADA' THEN Total ELSE 0 END), 0) AS total, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'ANULADA' THEN 1 ELSE 0 END), 0) AS anuladas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'ANULADA' THEN Total ELSE 0 END), 0) AS totalAnulado " +
                        "FROM dbo.Venta WHERE Fecha >= ? AND Fecha < ?",
                rs -> {
                    Map<String, Object> resultado = new LinkedHashMap<>();
                    if (rs.next()) {
                        resultado.put("cantidad", rs.getLong("cantidad"));
                        resultado.put("total", rs.getBigDecimal("total"));
                        resultado.put("anuladas", rs.getLong("anuladas"));
                        resultado.put("totalAnulado", rs.getBigDecimal("totalAnulado"));
                    }
                    return resultado;
                },
                inicio(desde), finExclusivo(hasta));
    }

    /* ------------------------------------------------------------------ */
    /* Gastos                                                             */
    /* ------------------------------------------------------------------ */

    public GastosReporteDTO gastos(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        PeriodoDTO periodoDto = periodo(rango);

        Map<String, Object> actual = jdbcTemplate.query(
                "SELECT COUNT(*) AS cantidad, ISNULL(SUM(Importe),0) AS total FROM dbo.Gasto " +
                        "WHERE Estado = 'CONFIRMADO' AND FechaGasto >= ? AND FechaGasto < ?",
                rs -> {
                    Map<String, Object> resultado = new LinkedHashMap<>();
                    if (rs.next()) {
                        resultado.put("cantidad", rs.getLong("cantidad"));
                        resultado.put("total", rs.getBigDecimal("total"));
                    }
                    return resultado;
                },
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        BigDecimal totalAnterior = jdbcTemplate.queryForObject(
                "SELECT ISNULL(SUM(Importe),0) FROM dbo.Gasto WHERE Estado = 'CONFIRMADO' " +
                        "AND FechaGasto >= ? AND FechaGasto < ?", BigDecimal.class,
                inicio(periodoDto.desdeAnterior()), finExclusivo(periodoDto.hastaAnterior()));

        List<GastoCategoriaDTO> categorias = jdbcTemplate.query(
                "SELECT cg.Nombre AS Categoria, COUNT(*) AS Cantidad, ISNULL(SUM(g.Importe),0) AS Total " +
                        "FROM dbo.Gasto g INNER JOIN dbo.CategoriaGasto cg ON cg.IdCategoriaGasto = g.IdCategoriaGasto " +
                        "WHERE g.Estado = 'CONFIRMADO' AND g.FechaGasto >= ? AND g.FechaGasto < ? " +
                        "GROUP BY cg.Nombre ORDER BY Total DESC",
                (rs, i) -> new GastoCategoriaDTO(rs.getString("Categoria"), rs.getLong("Cantidad"),
                        rs.getBigDecimal("Total")),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        List<GastoPeriodoDTO> evolucion = jdbcTemplate.query(
                "SELECT CAST(FechaGasto AS DATE) AS Dia, COUNT(*) AS Cantidad, ISNULL(SUM(Importe),0) AS Total " +
                        "FROM dbo.Gasto WHERE Estado = 'CONFIRMADO' AND FechaGasto >= ? AND FechaGasto < ? " +
                        "GROUP BY CAST(FechaGasto AS DATE) ORDER BY Dia",
                (rs, i) -> new GastoPeriodoDTO(rs.getDate("Dia").toLocalDate(), rs.getLong("Cantidad"),
                        rs.getBigDecimal("Total")),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        List<GastoMedioPagoDTO> medios = jdbcTemplate.query(
                "SELECT mp.Nombre AS MedioPago, COUNT(*) AS Cantidad, ISNULL(SUM(g.Importe),0) AS Total " +
                        "FROM dbo.Gasto g INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = g.IdMedioPago " +
                        "WHERE g.Estado = 'CONFIRMADO' AND g.FechaGasto >= ? AND g.FechaGasto < ? " +
                        "GROUP BY mp.Nombre ORDER BY Total DESC",
                (rs, i) -> new GastoMedioPagoDTO(rs.getString("MedioPago"), rs.getLong("Cantidad"),
                        rs.getBigDecimal("Total")),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        return new GastosReporteDTO(periodoDto, ((Number) actual.get("cantidad")).longValue(),
                (BigDecimal) actual.get("total"), categorias, evolucion, medios,
                variacion((BigDecimal) actual.get("total"), totalAnterior));
    }

    /* ------------------------------------------------------------------ */
    /* Compras                                                            */
    /* ------------------------------------------------------------------ */

    public ComprasReporteDTO compras(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        PeriodoDTO periodoDto = periodo(rango);

        Map<String, Object> actual = jdbcTemplate.query(
                "SELECT COUNT(*) AS registradas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'RECIBIDA' THEN 1 ELSE 0 END), 0) AS recibidas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'ANULADA' THEN 1 ELSE 0 END), 0) AS anuladas, " +
                        "ISNULL(SUM(CASE WHEN Estado <> 'ANULADA' THEN Total ELSE 0 END), 0) AS importe " +
                        "FROM dbo.Compra WHERE Fecha >= ? AND Fecha < ?",
                rs -> {
                    Map<String, Object> resultado = new LinkedHashMap<>();
                    if (rs.next()) {
                        resultado.put("registradas", rs.getLong("registradas"));
                        resultado.put("recibidas", rs.getLong("recibidas"));
                        resultado.put("anuladas", rs.getLong("anuladas"));
                        resultado.put("importe", rs.getBigDecimal("importe"));
                    }
                    return resultado;
                },
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        BigDecimal totalPagado = jdbcTemplate.queryForObject(
                "SELECT ISNULL(SUM(pc.Importe),0) FROM dbo.PagoCompra pc " +
                        "INNER JOIN dbo.Compra c ON c.IdCompra = pc.IdCompra " +
                        "WHERE pc.Estado = 'CONFIRMADO' AND c.Estado <> 'ANULADA' " +
                        "AND c.Fecha >= ? AND c.Fecha < ?", BigDecimal.class,
                inicio(rango.desde()), finExclusivo(rango.hasta()));
        BigDecimal importe = (BigDecimal) actual.get("importe");
        BigDecimal saldo = importe.subtract(totalPagado);

        List<CompraProveedorDTO> porProveedor = jdbcTemplate.query(
                "SELECT c.IdProveedor, p.RazonSocial AS Proveedor, COUNT(*) AS Compras, " +
                        "ISNULL(SUM(c.Total),0) AS TotalCompras, " +
                        "(SELECT ISNULL(SUM(pc.Importe),0) FROM dbo.PagoCompra pc " +
                        " INNER JOIN dbo.Compra c2 ON c2.IdCompra = pc.IdCompra " +
                        " WHERE c2.IdProveedor = c.IdProveedor AND c2.Estado <> 'ANULADA' " +
                        " AND c2.Fecha >= ? AND c2.Fecha < ? AND pc.Estado = 'CONFIRMADO') AS TotalPagado " +
                        "FROM dbo.Compra c INNER JOIN dbo.Proveedor p ON p.IdProveedor = c.IdProveedor " +
                        "WHERE c.Estado <> 'ANULADA' AND c.Fecha >= ? AND c.Fecha < ? " +
                        "GROUP BY c.IdProveedor, p.RazonSocial ORDER BY TotalCompras DESC",
                (rs, i) -> {
                    BigDecimal totalCompras = rs.getBigDecimal("TotalCompras");
                    BigDecimal pagado = rs.getBigDecimal("TotalPagado");
                    return new CompraProveedorDTO(rs.getInt("IdProveedor"), rs.getString("Proveedor"),
                            rs.getLong("Compras"), totalCompras, pagado, totalCompras.subtract(pagado));
                },
                inicio(rango.desde()), finExclusivo(rango.hasta()),
                inicio(rango.desde()), finExclusivo(rango.hasta()));

        return new ComprasReporteDTO(periodoDto, ((Number) actual.get("registradas")).longValue(),
                ((Number) actual.get("recibidas")).longValue(), ((Number) actual.get("anuladas")).longValue(),
                importe, totalPagado, saldo, porProveedor);
    }

    /* ------------------------------------------------------------------ */
    /* Utilidades                                                         */
    /* ------------------------------------------------------------------ */

    private static PeriodoDTO periodo(ReporteFechaResolver.Rango rango) {
        long dias = ChronoUnit.DAYS.between(rango.desde(), rango.hasta()) + 1;
        LocalDate hastaAnterior = rango.desde().minusDays(1);
        LocalDate desdeAnterior = hastaAnterior.minusDays(dias - 1);
        return new PeriodoDTO(rango.desde(), rango.hasta(), desdeAnterior, hastaAnterior);
    }

    private static Timestamp inicio(LocalDate fecha) {
        return Timestamp.valueOf(fecha.atStartOfDay());
    }

    private static Timestamp finExclusivo(LocalDate fecha) {
        return Timestamp.valueOf(fecha.plusDays(1).atStartOfDay());
    }

    private static BigDecimal valor(Map<String, ?> mapa, String clave) {
        Object valor = mapa.get(clave);
        return valor instanceof BigDecimal decimal ? decimal : BigDecimal.ZERO;
    }

    private static BigDecimal variacion(BigDecimal actual, BigDecimal anterior) {
        if (anterior == null || anterior.signum() == 0) {
            return null;
        }
        return actual.subtract(anterior)
                .multiply(new BigDecimal("100"))
                .divide(anterior.abs(), 2, RoundingMode.HALF_UP);
    }
}
