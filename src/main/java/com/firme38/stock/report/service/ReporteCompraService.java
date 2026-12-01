package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.compras.*;
import com.firme38.stock.report.util.ReporteFechaResolver;
import com.firme38.stock.report.util.ReportePagingUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteCompraService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteCompraService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public CompraReporteResumenDTO resumen(String periodo, String desde, String hasta, String estado, Integer proveedorId,
                                           Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        Where w = baseWhere(rango, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId);

        String kpiSql = "SELECT " +
                "COALESCE(SUM(CASE WHEN c.Estado='RECIBIDA' THEN c.Total ELSE 0 END),0) AS totalRecibido, " +
                "COALESCE(SUM(CASE WHEN c.Estado='RECIBIDA' THEN 1 ELSE 0 END),0) AS cantidadRecibidas, " +
                "COALESCE(SUM(CASE WHEN c.Estado='PENDIENTE' THEN c.Total ELSE 0 END),0) AS totalPendiente, " +
                "COALESCE(SUM(CASE WHEN c.Estado='PENDIENTE' THEN 1 ELSE 0 END),0) AS cantidadPendientes, " +
                "COALESCE(SUM(CASE WHEN c.Estado='ANULADA' THEN c.Total ELSE 0 END),0) AS totalAnulado, " +
                "COALESCE(SUM(CASE WHEN c.Estado='ANULADA' THEN 1 ELSE 0 END),0) AS cantidadAnuladas " +
                "FROM Compra c " + w.join + " WHERE " + w.where;
        Map<String, Object> kpi = jdbcTemplate.queryForMap(kpiSql, w.params.toArray());

        String estadoEf = (estado == null || estado.isBlank()) ? "RECIBIDA" : estado.trim().toUpperCase();
        Where ws = baseWhere(rango, estadoEf, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId);

        List<CompraReporteProveedorDTO> porProveedor = jdbcTemplate.query(
                "SELECT c.IdProveedor AS proveedorId, p.RazonSocial AS proveedor, COUNT(DISTINCT c.IdCompra) AS cantidad, COALESCE(SUM(c.Total),0) AS total " +
                        "FROM Compra c JOIN Proveedor p ON p.IdProveedor=c.IdProveedor " + ws.join + " WHERE " + ws.where +
                        " GROUP BY c.IdProveedor,p.RazonSocial ORDER BY total DESC",
                (rs, rn) -> new CompraReporteProveedorDTO(rs.getInt("proveedorId"), rs.getString("proveedor"), rs.getLong("cantidad"), rs.getBigDecimal("total")),
                ws.params.toArray());

        List<CompraReporteDiaDTO> porDia = jdbcTemplate.query(
                "SELECT CAST(c.Fecha AS date) AS fecha, COUNT(DISTINCT c.IdCompra) AS cantidad, COALESCE(SUM(c.Total),0) AS total " +
                        "FROM Compra c " + ws.join + " WHERE " + ws.where + " GROUP BY CAST(c.Fecha AS date) ORDER BY fecha",
                (rs, rn) -> new CompraReporteDiaDTO(rs.getDate("fecha").toLocalDate(), rs.getLong("cantidad"), rs.getBigDecimal("total")),
                ws.params.toArray());

        return new CompraReporteResumenDTO(rango.desde(), rango.hasta(),
                toBD(kpi.get("totalRecibido")), toLong(kpi.get("cantidadRecibidas")),
                toBD(kpi.get("totalPendiente")), toLong(kpi.get("cantidadPendientes")),
                toBD(kpi.get("totalAnulado")), toLong(kpi.get("cantidadAnuladas")),
                porProveedor, porDia);
    }

    public ReportePageResponse<CompraReporteDetalleDTO> detalle(String periodo, String desde, String hasta, String estado, Integer proveedorId,
                                                               Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId,
                                                               Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("fecha", "total", "idCompra", "estado"), "fecha desc, idCompra desc");
        orderBy = orderBy.replace("fecha", "c.Fecha").replace("total", "c.Total").replace("idCompra", "c.IdCompra").replace("estado", "c.Estado");
        Where w = baseWhere(rango, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId);

        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT c.IdCompra) FROM Compra c " + w.join + " WHERE " + w.where, Long.class, w.params.toArray()));
        String sql = "SELECT c.IdCompra,c.Fecha,c.Estado,c.IdProveedor,pr.RazonSocial AS proveedorNombre,c.IdUsuario,CONCAT(u.Nombre,' ',u.Apellido) AS usuarioNombre,c.NroComprobante,c.Total," +
                "COALESCE((SELECT COUNT(*) FROM DetalleCompra dc2 WHERE dc2.IdCompra=c.IdCompra),0) AS cantidadItems " +
                "FROM Compra c JOIN Proveedor pr ON pr.IdProveedor=c.IdProveedor JOIN Usuario u ON u.IdUsuario=c.IdUsuario " + w.join +
                " WHERE " + w.where + " GROUP BY c.IdCompra,c.Fecha,c.Estado,c.IdProveedor,pr.RazonSocial,c.IdUsuario,u.Nombre,u.Apellido,c.NroComprobante,c.Total " +
                " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> params = new ArrayList<>(w.params);
        params.add(ReportePagingUtil.offset(p, s));
        params.add(s);
        List<CompraReporteDetalleDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new CompraReporteDetalleDTO(
                rs.getInt("IdCompra"), rs.getTimestamp("Fecha").toLocalDateTime(), rs.getString("Estado"),
                rs.getInt("IdProveedor"), rs.getString("proveedorNombre"), rs.getInt("IdUsuario"), rs.getString("usuarioNombre"),
                rs.getString("NroComprobante"), rs.getBigDecimal("Total"), rs.getLong("cantidadItems")
        ), params.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    public ReportePageResponse<CompraReporteProductoDTO> productos(String periodo, String desde, String hasta, String estado, Integer proveedorId,
                                                                  Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId,
                                                                  Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("unidadesCompradas", "costoTotal", "productoNombre"), "unidadesCompradas desc");
        orderBy = orderBy.replace("productoNombre", "p.Nombre");

        String estadoEf = (estado == null || estado.isBlank()) ? "RECIBIDA" : estado.trim().toUpperCase();
        Where w = baseWhere(rango, estadoEf, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId);
        String join = w.join + " JOIN DetalleCompra dc ON dc.IdCompra=c.IdCompra JOIN VarianteProducto vp ON vp.IdVariante=dc.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto " +
                "LEFT JOIN Categoria cat ON cat.IdCategoria=p.IdCategoria LEFT JOIN Marca m ON m.IdMarca=p.IdMarca LEFT JOIN Segmento sg ON sg.IdSegmento=vp.IdSegmento " +
                "LEFT JOIN Talle t ON t.IdTalle=vp.IdTalle LEFT JOIN Color col ON col.IdColor=vp.IdColor ";

        String groupBy = "p.IdProducto,p.Nombre,vp.IdVariante,vp.SKU,t.Descripcion,col.Nombre,sg.Nombre,cat.Nombre,m.Nombre";
        String select = "SELECT p.IdProducto AS productoId,p.Nombre AS productoNombre,vp.IdVariante AS varianteId,vp.SKU AS sku,t.Descripcion AS talle,col.Nombre AS color,sg.Nombre AS segmento,cat.Nombre AS categoria,m.Nombre AS marca," +
                "COALESCE(SUM(dc.Cantidad),0) AS unidadesCompradas, COALESCE(SUM(CAST(dc.Cantidad AS decimal(18,2))*dc.CostoUnitario),0) AS costoTotal, " +
                "CASE WHEN COALESCE(SUM(dc.Cantidad),0)=0 THEN 0 ELSE COALESCE(SUM(CAST(dc.Cantidad AS decimal(18,2))*dc.CostoUnitario),0)/SUM(dc.Cantidad) END AS costoPromedio " +
                "FROM Compra c " + join + " WHERE " + w.where + " GROUP BY " + groupBy;
        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM (" + select + ") x", Long.class, w.params.toArray()));
        String sql = select + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> params = new ArrayList<>(w.params);
        params.add(ReportePagingUtil.offset(p, s));
        params.add(s);
        List<CompraReporteProductoDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new CompraReporteProductoDTO(
                rs.getInt("productoId"), rs.getString("productoNombre"), rs.getInt("varianteId"), rs.getString("sku"),
                rs.getString("talle"), rs.getString("color"), rs.getString("segmento"), rs.getString("categoria"), rs.getString("marca"),
                rs.getLong("unidadesCompradas"), rs.getBigDecimal("costoTotal"), rs.getBigDecimal("costoPromedio")
        ), params.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    private Where baseWhere(ReporteFechaResolver.Rango rango, String estado, Integer proveedorId, Integer usuarioId,
                            Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId) {
        StringBuilder join = new StringBuilder();
        List<Object> params = new ArrayList<>();
        List<String> conds = new ArrayList<>();
        conds.add("c.Fecha >= ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde())));
        conds.add("c.Fecha < ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta())));
        if (estado != null && !estado.isBlank()) { conds.add("c.Estado = ?"); params.add(estado.trim().toUpperCase()); }
        if (proveedorId != null) { conds.add("c.IdProveedor = ?"); params.add(proveedorId); }
        if (usuarioId != null) { conds.add("c.IdUsuario = ?"); params.add(usuarioId); }
        boolean needDetail = productoId != null || varianteId != null || categoriaId != null || marcaId != null;
        if (needDetail) {
            StringBuilder exists = new StringBuilder("EXISTS (SELECT 1 FROM DetalleCompra dc JOIN VarianteProducto vp ON vp.IdVariante=dc.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto WHERE dc.IdCompra=c.IdCompra");
            if (productoId != null) { exists.append(" AND p.IdProducto = ?"); params.add(productoId); }
            if (varianteId != null) { exists.append(" AND dc.IdVariante = ?"); params.add(varianteId); }
            if (categoriaId != null) { exists.append(" AND p.IdCategoria = ?"); params.add(categoriaId); }
            if (marcaId != null) { exists.append(" AND p.IdMarca = ?"); params.add(marcaId); }
            exists.append(")");
            conds.add(exists.toString());
        }
        return new Where(join.toString(), String.join(" AND ", conds), params);
    }

    private record Where(String join, String where, List<Object> params) {}

    private BigDecimal toBD(Object o) { if (o == null) return BigDecimal.ZERO; if (o instanceof BigDecimal bd) return bd; return new BigDecimal(o.toString()); }
    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
