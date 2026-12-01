package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.ventas.VentaReporteProductoDTO;
import com.firme38.stock.report.util.ReporteFechaResolver;
import com.firme38.stock.report.util.ReportePagingUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteRankingService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteRankingService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ReportePageResponse<VentaReporteProductoDTO> productosMasVendidos(String periodo, String desde, String hasta,
                                                                             Integer categoriaId, Integer marcaId, Integer segmentoId,
                                                                             Integer productoId, Integer varianteId,
                                                                             Integer top, String ordenPor,
                                                                             Integer page, Integer size) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int limit = top == null ? 10 : top;
        if (!Set.of(5, 10, 20, 50, 100).contains(limit)) {
            throw new IllegalArgumentException("Top permitido: 5, 10, 20, 50, 100");
        }
        int s = size == null ? limit : Math.min(ReportePagingUtil.size(size), limit);
        String order = "unidades".equalsIgnoreCase(ordenPor) || ordenPor == null ? "unidadesVendidas DESC" : "importe".equalsIgnoreCase(ordenPor) ? "importeVendido DESC" : "unidadesVendidas DESC";

        List<String> conds = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        conds.add("v.Estado='CONFIRMADA'");
        conds.add("v.Fecha >= ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde())));
        conds.add("v.Fecha < ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta())));
        if (categoriaId != null) { conds.add("p.IdCategoria = ?"); params.add(categoriaId); }
        if (marcaId != null) { conds.add("p.IdMarca = ?"); params.add(marcaId); }
        if (segmentoId != null) { conds.add("vp.IdSegmento = ?"); params.add(segmentoId); }
        if (productoId != null) { conds.add("p.IdProducto = ?"); params.add(productoId); }
        if (varianteId != null) { conds.add("vp.IdVariante = ?"); params.add(varianteId); }
        String where = String.join(" AND ", conds);

        String base = "FROM DetalleVenta dv JOIN Venta v ON v.IdVenta=dv.IdVenta JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto " +
                "LEFT JOIN Categoria cat ON cat.IdCategoria=p.IdCategoria LEFT JOIN Marca m ON m.IdMarca=p.IdMarca LEFT JOIN Segmento sg ON sg.IdSegmento=vp.IdSegmento " +
                "LEFT JOIN Talle t ON t.IdTalle=vp.IdTalle LEFT JOIN Color col ON col.IdColor=vp.IdColor WHERE " + where +
                " GROUP BY p.IdProducto,p.Nombre,vp.IdVariante,vp.SKU,t.Descripcion,col.Nombre,sg.Nombre,cat.Nombre,m.Nombre";
        String select = "SELECT p.IdProducto AS productoId,p.Nombre AS productoNombre,vp.IdVariante AS varianteId,vp.SKU AS sku,t.Descripcion AS talle,col.Nombre AS color,sg.Nombre AS segmento,cat.Nombre AS categoria,m.Nombre AS marca," +
                "COALESCE(SUM(dv.Cantidad),0) AS unidadesVendidas, COALESCE(SUM(CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento),0) AS importeVendido " + base;

        long totalInGroup = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM (" + select + ") x", Long.class, params.toArray()));
        long total = Math.min(totalInGroup, limit);
        int effectiveSize = Math.min(s, (int) Math.max(0, total - (long) p * s));
        if (effectiveSize < 0) effectiveSize = 0;
        String orderBy = order.toLowerCase().contains("unidadesvendidas") ? order : order + ", unidadesVendidas DESC";
        String sql = select + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> q = new ArrayList<>(params);
        q.add(ReportePagingUtil.offset(p, s));
        q.add(s);
        List<VentaReporteProductoDTO> content = effectiveSize == 0 ? List.of() : jdbcTemplate.query(sql, (rs, rn) -> new VentaReporteProductoDTO(
                rs.getInt("productoId"), rs.getString("productoNombre"), rs.getInt("varianteId"), rs.getString("sku"),
                rs.getString("talle"), rs.getString("color"), rs.getString("segmento"), rs.getString("categoria"), rs.getString("marca"),
                rs.getLong("unidadesVendidas"), rs.getBigDecimal("importeVendido")
        ), q.toArray());
        // ensure we don't return more than top
        if (content.size() > limit - ReportePagingUtil.offset(p, s)) {
            content = content.subList(0, Math.max(0, limit - ReportePagingUtil.offset(p, s)));
        }
        return ReportePageResponse.of(content, p, s, total);
    }

    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
