package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.dashboard.*;
import com.firme38.stock.report.util.ReporteFechaResolver;
import com.firme38.stock.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteDashboardService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteDashboardService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public DashboardKpisDTO obtener(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        String rol = rolActual();
        boolean puedeVentas = "ADMINISTRADOR".equals(rol) || "VENDEDOR".equals(rol) || "CONSULTA".equals(rol);
        boolean puedeCompras = "ADMINISTRADOR".equals(rol) || "ENCARGADOSTOCK".equals(rol) || "CONSULTA".equals(rol);
        boolean puedeMovimientos = "ADMINISTRADOR".equals(rol) || "ENCARGADOSTOCK".equals(rol) || "CONSULTA".equals(rol) || "VENDEDOR".equals(rol);
        LocalDate hoy = LocalDate.now(ReporteFechaResolver.ARGENTINA);
        LocalDate inicioMes = hoy.withDayOfMonth(1);
        Timestamp hoyIni = Timestamp.valueOf(ReporteFechaResolver.inicioDia(hoy));
        Timestamp hoyFin = Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(hoy));
        Timestamp mesIni = Timestamp.valueOf(ReporteFechaResolver.inicioDia(inicioMes));
        Timestamp mesFin = Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(hoy));
        Timestamp rangoIni = Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde()));
        Timestamp rangoFin = Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta()));

        BigDecimal ventasHoy = BigDecimal.ZERO, ventasMes = BigDecimal.ZERO, ticket = BigDecimal.ZERO;
        long cantMes = 0;
        List<DashboardSerieDTO> ventasPorDia = List.of();
        List<DashboardMedioPagoDTO> porMedio = List.of();
        List<DashboardVendedorDTO> porVendedor = List.of();
        List<DashboardTopProductoDTO> top = List.of();
        List<DashboardVentaRecienteDTO> ventasRecientes = List.of();
        if (puedeVentas) {
            Map<String, Object> ventas = jdbcTemplate.queryForMap(
                    "SELECT COALESCE(SUM(CASE WHEN Fecha>=? AND Fecha<? THEN Total ELSE 0 END),0) AS hoy, " +
                            "COALESCE(SUM(CASE WHEN Fecha>=? AND Fecha<? THEN Total ELSE 0 END),0) AS mes, " +
                            "COALESCE(SUM(CASE WHEN Fecha>=? AND Fecha<? THEN 1 ELSE 0 END),0) AS cantMes " +
                            "FROM Venta WHERE Estado='CONFIRMADA' AND Fecha>=? AND Fecha<?",
                    hoyIni, hoyFin, mesIni, mesFin, mesIni, mesFin, mesIni, mesFin);
            ventasHoy = toBD(ventas.get("hoy")); ventasMes = toBD(ventas.get("mes")); cantMes = toLong(ventas.get("cantMes"));
            ticket = cantMes == 0 ? BigDecimal.ZERO : ventasMes.divide(BigDecimal.valueOf(cantMes), 2, RoundingMode.HALF_UP);
            ventasPorDia = jdbcTemplate.query("SELECT CAST(Fecha AS date) AS fecha, COALESCE(SUM(Total),0) AS total, COUNT(*) AS cantidad FROM Venta WHERE Estado='CONFIRMADA' AND Fecha>=? AND Fecha<? GROUP BY CAST(Fecha AS date) ORDER BY fecha",
                    (rs, rn) -> new DashboardSerieDTO(rs.getDate("fecha").toLocalDate(), rs.getBigDecimal("total"), rs.getLong("cantidad")), rangoIni, rangoFin);
            porMedio = jdbcTemplate.query("SELECT MedioPago, COUNT(*) AS cantidad, COALESCE(SUM(Total),0) AS total FROM Venta WHERE Estado='CONFIRMADA' AND Fecha>=? AND Fecha<? GROUP BY MedioPago ORDER BY total DESC",
                    (rs, rn) -> new DashboardMedioPagoDTO(rs.getString("MedioPago"), rs.getLong("cantidad"), rs.getBigDecimal("total")), rangoIni, rangoFin);
            porVendedor = jdbcTemplate.query("SELECT v.IdUsuario, CONCAT(u.Nombre,' ',u.Apellido) AS vendedor, COUNT(*) AS cantidad, COALESCE(SUM(v.Total),0) AS total FROM Venta v JOIN Usuario u ON u.IdUsuario=v.IdUsuario WHERE v.Estado='CONFIRMADA' AND v.Fecha>=? AND v.Fecha<? GROUP BY v.IdUsuario,u.Nombre,u.Apellido ORDER BY total DESC",
                    (rs, rn) -> new DashboardVendedorDTO(rs.getInt("IdUsuario"), rs.getString("vendedor"), rs.getLong("cantidad"), rs.getBigDecimal("total")), rangoIni, rangoFin);
            top = jdbcTemplate.query("SELECT TOP 5 p.Nombre AS producto, vp.SKU, COALESCE(SUM(dv.Cantidad),0) AS unidades, COALESCE(SUM(CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento),0) AS importe FROM DetalleVenta dv JOIN Venta v ON v.IdVenta=dv.IdVenta JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto WHERE v.Estado='CONFIRMADA' AND v.Fecha>=? AND v.Fecha<? GROUP BY p.Nombre,vp.SKU ORDER BY unidades DESC, importe DESC",
                    (rs, rn) -> new DashboardTopProductoDTO(rs.getString("producto"), rs.getString("SKU"), rs.getLong("unidades"), rs.getBigDecimal("importe")), rangoIni, rangoFin);
            ventasRecientes = jdbcTemplate.query("SELECT TOP 10 v.IdVenta, v.Fecha, CASE WHEN c.IdCliente IS NULL THEN 'Consumidor Final' ELSE CONCAT(c.Nombre,' ',c.Apellido) END AS cliente, CONCAT(u.Nombre,' ',u.Apellido) AS vendedor, v.Total, v.Estado FROM Venta v LEFT JOIN Cliente c ON c.IdCliente=v.IdCliente JOIN Usuario u ON u.IdUsuario=v.IdUsuario ORDER BY v.Fecha DESC, v.IdVenta DESC",
                    (rs, rn) -> new DashboardVentaRecienteDTO(rs.getInt("IdVenta"), rs.getTimestamp("Fecha").toLocalDateTime(), rs.getString("cliente"), rs.getString("vendedor"), rs.getBigDecimal("Total"), rs.getString("Estado")));
        }
        BigDecimal comprasRecibidasMes = BigDecimal.ZERO; List<DashboardCompraDiaDTO> comprasPorPeriodo = List.of();
        if (puedeCompras) {
            comprasRecibidasMes = toBD(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(Total),0) FROM Compra WHERE Estado='RECIBIDA' AND Fecha>=? AND Fecha<?", BigDecimal.class, mesIni, mesFin));
            comprasPorPeriodo = jdbcTemplate.query("SELECT CAST(Fecha AS date) AS fecha, COALESCE(SUM(Total),0) AS total, COUNT(*) AS cantidad FROM Compra WHERE Estado='RECIBIDA' AND Fecha>=? AND Fecha<? GROUP BY CAST(Fecha AS date) ORDER BY fecha",
                    (rs, rn) -> new DashboardCompraDiaDTO(rs.getDate("fecha").toLocalDate(), rs.getBigDecimal("total"), rs.getLong("cantidad")), rangoIni, rangoFin);
        }
        long productosActivos = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Producto WHERE Activo=1", Long.class));
        long cantidadVariantes = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM VarianteProducto", Long.class));
        Map<String, Object> stock = jdbcTemplate.queryForMap("SELECT COALESCE(SUM(StockActual),0) AS total, COALESCE(SUM(CASE WHEN StockActual<=StockMinimo THEN 1 ELSE 0 END),0) AS bajo, COALESCE(SUM(CASE WHEN StockActual=0 THEN 1 ELSE 0 END),0) AS sinStock FROM VarianteProducto");
        List<DashboardStockCategoriaDTO> stockCat = jdbcTemplate.query("SELECT cat.Nombre AS categoria, COALESCE(SUM(v.StockActual),0) AS stockTotal, COALESCE(SUM(CASE WHEN v.StockActual<=v.StockMinimo THEN 1 ELSE 0 END),0) AS bajo FROM Categoria cat LEFT JOIN Producto p ON p.IdCategoria=cat.IdCategoria LEFT JOIN VarianteProducto v ON v.IdProducto=p.IdProducto GROUP BY cat.Nombre ORDER BY cat.Nombre",
                (rs, rn) -> new DashboardStockCategoriaDTO(rs.getString("categoria"), rs.getLong("stockTotal"), rs.getLong("bajo")));
        List<DashboardMovimientoRecienteDTO> movRec = puedeMovimientos ? jdbcTemplate.query("SELECT TOP 10 ms.IdMovimiento, ms.Fecha, p.Nombre AS producto, vp.SKU, ms.TipoMovimiento, ms.Cantidad, CONCAT(u.Nombre,' ',u.Apellido) AS usuario FROM MovimientoStock ms JOIN VarianteProducto vp ON vp.IdVariante=ms.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto JOIN Usuario u ON u.IdUsuario=ms.IdUsuario ORDER BY ms.Fecha DESC, ms.IdMovimiento DESC",
                (rs, rn) -> new DashboardMovimientoRecienteDTO(rs.getInt("IdMovimiento"), rs.getTimestamp("Fecha").toLocalDateTime(), rs.getString("producto"), rs.getString("SKU"), rs.getString("TipoMovimiento"), rs.getInt("Cantidad"), rs.getString("usuario"))) : List.of();
        List<DashboardAlertaStockDTO> alertas = jdbcTemplate.query("SELECT TOP 10 v.IdVariante, p.Nombre AS producto, v.SKU, v.StockActual, v.StockMinimo, CASE WHEN v.StockActual=0 THEN 'SIN_STOCK' WHEN v.StockActual<=v.StockMinimo THEN 'STOCK_BAJO' ELSE 'OK' END AS estado FROM VarianteProducto v JOIN Producto p ON p.IdProducto=v.IdProducto WHERE v.StockActual<=v.StockMinimo ORDER BY v.StockActual ASC, v.StockMinimo DESC",
                (rs, rn) -> new DashboardAlertaStockDTO(rs.getInt("IdVariante"), rs.getString("producto"), rs.getString("SKU"), rs.getInt("StockActual"), rs.getInt("StockMinimo"), rs.getString("estado")));
        return new DashboardKpisDTO(ventasHoy, ventasMes, cantMes, ticket, comprasRecibidasMes, productosActivos, cantidadVariantes,
                toLong(stock.get("total")), toLong(stock.get("bajo")), toLong(stock.get("sinStock")),
                ventasPorDia, porMedio, porVendedor, top, stockCat, comprasPorPeriodo, ventasRecientes, movRec, alertas);
    }

    private String rolActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return "";
        Object p = auth.getPrincipal();
        if (p instanceof UserPrincipal up) return up.getRol() == null ? "" : up.getRol().toUpperCase();
        return auth.getAuthorities().stream().map(a -> a.getAuthority().replace("ROLE_", "")).findFirst().orElse("");
    }

    private BigDecimal toBD(Object o) { if (o == null) return BigDecimal.ZERO; if (o instanceof BigDecimal bd) return bd; return new BigDecimal(o.toString()); }
    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
