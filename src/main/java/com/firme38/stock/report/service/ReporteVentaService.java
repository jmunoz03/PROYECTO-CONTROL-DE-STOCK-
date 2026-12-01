package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.ventas.*;
import com.firme38.stock.report.util.ReporteFechaResolver;
import com.firme38.stock.report.util.ReportePagingUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteVentaService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteVentaService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public VentaReporteResumenDTO resumen(String periodo, String desde, String hasta, String estado, Integer usuarioId,
                                          Integer clienteId, String medioPago, Integer productoId, Integer varianteId,
                                          Integer categoriaId, Integer marcaId) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        Where w = baseWhere(rango, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, "v");

        String baseFrom = baseFromVentas();

        String kpiSql = "SELECT " +
                "COALESCE(SUM(CASE WHEN v.Estado='CONFIRMADA' THEN v.Total ELSE 0 END),0) AS totalVendido, " +
                "COALESCE(SUM(CASE WHEN v.Estado='CONFIRMADA' THEN 1 ELSE 0 END),0) AS cantidadVentas, " +
                "COALESCE(SUM(CASE WHEN v.Estado='ANULADA' THEN 1 ELSE 0 END),0) AS cantidadAnuladas, " +
                "COALESCE(SUM(CASE WHEN v.Estado='ANULADA' THEN v.Total ELSE 0 END),0) AS totalAnulado " +
                "FROM Venta v " + w.join + " WHERE " + w.where;

        Map<String, Object> kpi = jdbcTemplate.queryForMap(kpiSql, w.params.toArray());
        BigDecimal totalVendido = toBD(kpi.get("totalVendido"));
        long cantidadVentas = toLong(kpi.get("cantidadVentas"));
        long cantidadAnuladas = toLong(kpi.get("cantidadAnuladas"));
        BigDecimal totalAnulado = toBD(kpi.get("totalAnulado"));
        BigDecimal ticket = cantidadVentas == 0 ? BigDecimal.ZERO : totalVendido.divide(BigDecimal.valueOf(cantidadVentas), 2, RoundingMode.HALF_UP);

        String estadoEfectivo = (estado == null || estado.isBlank()) ? "CONFIRMADA" : estado.trim().toUpperCase();
        Where ws = baseWhere(rango, estadoEfectivo, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, "v");

        List<VentaReporteDiaDTO> porDia = jdbcTemplate.query(
                "SELECT CAST(v.Fecha AS date) AS fecha, COUNT(DISTINCT v.IdVenta) AS cantidad, COALESCE(SUM(v.Total),0) AS total " +
                        "FROM Venta v " + ws.join + " WHERE " + ws.where + " GROUP BY CAST(v.Fecha AS date) ORDER BY fecha",
                (rs, rn) -> new VentaReporteDiaDTO(rs.getDate("fecha").toLocalDate(), rs.getLong("cantidad"), rs.getBigDecimal("total")),
                ws.params.toArray());

        List<VentaReporteMedioPagoDTO> porMedio = jdbcTemplate.query(
                "SELECT v.MedioPago AS medioPago, COUNT(DISTINCT v.IdVenta) AS cantidad, COALESCE(SUM(v.Total),0) AS total " +
                        "FROM Venta v " + ws.join + " WHERE " + ws.where + " GROUP BY v.MedioPago ORDER BY total DESC",
                (rs, rn) -> new VentaReporteMedioPagoDTO(rs.getString("medioPago"), rs.getLong("cantidad"), rs.getBigDecimal("total")),
                ws.params.toArray());

        List<VentaReporteVendedorDTO> porVendedor = jdbcTemplate.query(
                "SELECT v.IdUsuario AS usuarioId, CONCAT(u.Nombre,' ',u.Apellido) AS vendedor, COUNT(DISTINCT v.IdVenta) AS cantidad, COALESCE(SUM(v.Total),0) AS total " +
                        "FROM Venta v JOIN Usuario u ON u.IdUsuario=v.IdUsuario " + ws.joinNoVentaUser() + " WHERE " + ws.where + " GROUP BY v.IdUsuario, u.Nombre, u.Apellido ORDER BY total DESC",
                (rs, rn) -> new VentaReporteVendedorDTO(rs.getInt("usuarioId"), rs.getString("vendedor"), rs.getLong("cantidad"), rs.getBigDecimal("total")),
                ws.params.toArray());

        return new VentaReporteResumenDTO(rango.desde(), rango.hasta(), totalVendido, cantidadVentas, ticket, cantidadAnuladas, totalAnulado, porDia, porMedio, porVendedor);
    }

    public ReportePageResponse<VentaReporteDetalleDTO> detalle(String periodo, String desde, String hasta, String estado, Integer usuarioId,
                                                              Integer clienteId, String medioPago, Integer productoId, Integer varianteId,
                                                              Integer categoriaId, Integer marcaId, Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("fecha", "total", "idVenta", "estado"), "fecha desc, idVenta desc");
        orderBy = orderBy.replace("fecha", "v.Fecha").replace("total", "v.Total").replace("idVenta", "v.IdVenta").replace("estado", "v.Estado");

        Where w = baseWhere(rango, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, "v");

        String countSql = "SELECT COUNT(DISTINCT v.IdVenta) FROM Venta v " + w.join + " WHERE " + w.where;
        long total = toLong(jdbcTemplate.queryForObject(countSql, Long.class, w.params.toArray()));

        String sql = "SELECT v.IdVenta, v.Fecha, v.Estado, v.IdCliente, " +
                "CASE WHEN c.IdCliente IS NULL THEN 'Consumidor Final' ELSE CONCAT(c.Nombre,' ',c.Apellido) END AS clienteNombre, " +
                "v.IdUsuario, CONCAT(u.Nombre,' ',u.Apellido) AS vendedor, v.MedioPago, v.Total, " +
                "COALESCE((SELECT COUNT(*) FROM DetalleVenta dv2 WHERE dv2.IdVenta=v.IdVenta),0) AS cantidadItems " +
                "FROM Venta v LEFT JOIN Cliente c ON c.IdCliente=v.IdCliente JOIN Usuario u ON u.IdUsuario=v.IdUsuario " + w.joinNoVentaUser() +
                " WHERE " + w.where + " GROUP BY v.IdVenta,v.Fecha,v.Estado,v.IdCliente,c.IdCliente,c.Nombre,c.Apellido,v.IdUsuario,u.Nombre,u.Apellido,v.MedioPago,v.Total " +
                " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";

        List<Object> params = new ArrayList<>(w.params);
        params.add(ReportePagingUtil.offset(p, s));
        params.add(s);

        List<VentaReporteDetalleDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new VentaReporteDetalleDTO(
                rs.getInt("IdVenta"),
                rs.getTimestamp("Fecha").toLocalDateTime(),
                rs.getString("Estado"),
                (Integer) rs.getObject("IdCliente"),
                rs.getString("clienteNombre"),
                rs.getInt("IdUsuario"),
                rs.getString("vendedor"),
                rs.getString("MedioPago"),
                rs.getBigDecimal("Total"),
                rs.getLong("cantidadItems")
        ), params.toArray());

        return ReportePageResponse.of(content, p, s, total);
    }

    public ReportePageResponse<VentaReporteProductoDTO> productos(String periodo, String desde, String hasta, String estado, Integer usuarioId,
                                                                 Integer clienteId, String medioPago, Integer productoId, Integer varianteId,
                                                                 Integer categoriaId, Integer marcaId, Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("unidadesVendidas", "importeVendido", "productoNombre"), "unidadesVendidas desc");
        orderBy = orderBy.replace("unidadesVendidas", "unidadesVendidas").replace("importeVendido", "importeVendido").replace("productoNombre", "p.Nombre");

        String estadoEf = (estado == null || estado.isBlank()) ? "CONFIRMADA" : estado.trim().toUpperCase();
        Where w = baseWhere(rango, estadoEf, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, "v");
        // ensure detail/product joins for grouping
        String join = w.join;
        if (!join.contains("JOIN DetalleVenta dv")) join += " JOIN DetalleVenta dv ON dv.IdVenta=v.IdVenta ";
        if (!join.contains("JOIN VarianteProducto vp")) join += " JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante ";
        if (!join.contains("JOIN Producto p")) join += " JOIN Producto p ON p.IdProducto=vp.IdProducto ";
        if (!join.contains("JOIN Categoria cat")) join += " LEFT JOIN Categoria cat ON cat.IdCategoria=p.IdCategoria ";
        if (!join.contains("JOIN Marca m")) join += " LEFT JOIN Marca m ON m.IdMarca=p.IdMarca ";
        if (!join.contains("JOIN Segmento sg")) join += " LEFT JOIN Segmento sg ON sg.IdSegmento=vp.IdSegmento ";
        if (!join.contains("JOIN Talle t")) join += " LEFT JOIN Talle t ON t.IdTalle=vp.IdTalle ";
        if (!join.contains("JOIN Color col")) join += " LEFT JOIN Color col ON col.IdColor=vp.IdColor ";

        String groupBy = "p.IdProducto,p.Nombre,vp.IdVariante,vp.SKU,t.Descripcion,col.Nombre,sg.Nombre,cat.Nombre,m.Nombre";
        String select = "SELECT p.IdProducto AS productoId,p.Nombre AS productoNombre,vp.IdVariante AS varianteId,vp.SKU AS sku," +
                "t.Descripcion AS talle,col.Nombre AS color,sg.Nombre AS segmento,cat.Nombre AS categoria,m.Nombre AS marca," +
                "COALESCE(SUM(dv.Cantidad),0) AS unidadesVendidas, COALESCE(SUM(CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento),0) AS importeVendido " +
                "FROM Venta v " + join + " WHERE " + w.where + " GROUP BY " + groupBy;

        String countSql = "SELECT COUNT(*) FROM (" + select + ") x";
        long total = toLong(jdbcTemplate.queryForObject(countSql, Long.class, w.params.toArray()));

        String sql = select + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> params = new ArrayList<>(w.params);
        params.add(ReportePagingUtil.offset(p, s));
        params.add(s);
        List<VentaReporteProductoDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new VentaReporteProductoDTO(
                rs.getInt("productoId"), rs.getString("productoNombre"), rs.getInt("varianteId"), rs.getString("sku"),
                rs.getString("talle"), rs.getString("color"), rs.getString("segmento"), rs.getString("categoria"), rs.getString("marca"),
                rs.getLong("unidadesVendidas"), rs.getBigDecimal("importeVendido")
        ), params.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    private String baseFromVentas() { return "FROM Venta v "; }

    private Where baseWhere(ReporteFechaResolver.Rango rango, String estado, Integer usuarioId, Integer clienteId, String medioPago,
                            Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId, String alias) {
        StringBuilder join = new StringBuilder();
        List<Object> params = new ArrayList<>();
        List<String> conds = new ArrayList<>();
        conds.add(alias + ".Fecha >= ?");
        conds.add(alias + ".Fecha < ?");
        params.add(Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde())));
        params.add(Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta())));

        if (estado != null && !estado.isBlank()) { conds.add(alias + ".Estado = ?"); params.add(estado.trim().toUpperCase()); }
        if (usuarioId != null) { conds.add(alias + ".IdUsuario = ?"); params.add(usuarioId); }
        if (clienteId != null) { conds.add(alias + ".IdCliente = ?"); params.add(clienteId); }
        if (medioPago != null && !medioPago.isBlank()) { conds.add(alias + ".MedioPago = ?"); params.add(medioPago.trim().toUpperCase()); }

        boolean needDetail = productoId != null || varianteId != null || categoriaId != null || marcaId != null;
        if (needDetail) {
            StringBuilder exists = new StringBuilder("EXISTS (SELECT 1 FROM DetalleVenta dv JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto WHERE dv.IdVenta=")
                    .append(alias).append(".IdVenta");
            if (productoId != null) { exists.append(" AND p.IdProducto = ?"); params.add(productoId); }
            if (varianteId != null) { exists.append(" AND dv.IdVariante = ?"); params.add(varianteId); }
            if (categoriaId != null) { exists.append(" AND p.IdCategoria = ?"); params.add(categoriaId); }
            if (marcaId != null) { exists.append(" AND p.IdMarca = ?"); params.add(marcaId); }
            exists.append(")");
            conds.add(exists.toString());
        }
        return new Where(join.toString(), String.join(" AND ", conds), params);
    }

    private record Where(String join, String where, List<Object> params) {
        String joinNoVentaUser() {
            // join already may contain detail/product joins; no extra
            return join;
        }
    }

    private BigDecimal toBD(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal bd) return bd;
        return new BigDecimal(o.toString());
    }

    private long toLong(Object o) {
        if (o == null) return 0L;
        if (o instanceof Number n) return n.longValue();
        return Long.parseLong(o.toString());
    }
}
