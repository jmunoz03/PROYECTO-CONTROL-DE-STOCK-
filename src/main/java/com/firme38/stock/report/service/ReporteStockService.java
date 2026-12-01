package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.stock.*;
import com.firme38.stock.report.util.ReportePagingUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteStockService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteStockService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public StockReporteResumenDTO resumen(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer segmentoId) {
        Where w = where(categoriaId, marcaId, productoId, varianteId, segmentoId, null, null);
        String sql = "SELECT COALESCE(SUM(v.StockActual),0) AS stockTotal, " +
                "COALESCE(SUM(CASE WHEN v.StockActual > 0 THEN 1 ELSE 0 END),0) AS conStock, " +
                "COALESCE(SUM(CASE WHEN v.StockActual = 0 THEN 1 ELSE 0 END),0) AS sinStock, " +
                "COALESCE(SUM(CASE WHEN v.StockActual <= v.StockMinimo THEN 1 ELSE 0 END),0) AS stockBajo, " +
                "COALESCE(SUM(CASE WHEN v.StockActual = 0 THEN 1 ELSE 0 END),0) AS critico " +
                "FROM VarianteProducto v JOIN Producto p ON p.IdProducto=v.IdProducto " + w.join + " WHERE " + w.where;
        Map<String, Object> m = jdbcTemplate.queryForMap(sql, w.params.toArray());
        return new StockReporteResumenDTO(toLong(m.get("stockTotal")), toLong(m.get("conStock")), toLong(m.get("sinStock")), toLong(m.get("stockBajo")), toLong(m.get("critico")));
    }

    public ReportePageResponse<StockReporteDetalleDTO> detalle(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId,
                                                               Integer segmentoId, Integer talleId, Integer colorId, String estadoStock,
                                                               Integer page, Integer size, String sort) {
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("stockActual", "stockMinimo", "productoNombre", "sku"), "stockActual asc, productoNombre asc");
        orderBy = orderBy.replace("stockActual", "v.StockActual").replace("stockMinimo", "v.StockMinimo").replace("productoNombre", "p.Nombre").replace("sku", "v.SKU");
        Where w = where(categoriaId, marcaId, productoId, varianteId, segmentoId, talleId, colorId);
        List<String> conds = new ArrayList<>();
        conds.add(w.where);
        List<Object> params = new ArrayList<>(w.params);
        if (estadoStock != null && !estadoStock.isBlank()) {
            switch (estadoStock.trim().toUpperCase()) {
                case "SIN_STOCK" -> conds.add("v.StockActual = 0");
                case "STOCK_BAJO" -> conds.add("v.StockActual <= v.StockMinimo AND v.StockActual > 0");
                case "STOCK_CRITICO" -> conds.add("v.StockActual = 0");
                case "STOCK_SUFICIENTE" -> conds.add("v.StockActual > v.StockMinimo");
                default -> throw new IllegalArgumentException("Estado de stock no vÃ¡lido: " + estadoStock);
            }
        }
        String where = String.join(" AND ", conds);
        String base = "FROM VarianteProducto v JOIN Producto p ON p.IdProducto=v.IdProducto " +
                "LEFT JOIN Categoria cat ON cat.IdCategoria=p.IdCategoria LEFT JOIN Marca m ON m.IdMarca=p.IdMarca " +
                "LEFT JOIN Segmento sg ON sg.IdSegmento=v.IdSegmento LEFT JOIN Talle t ON t.IdTalle=v.IdTalle LEFT JOIN Color col ON col.IdColor=v.IdColor " + w.join;
        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) " + base + " WHERE " + where, Long.class, params.toArray()));
        String sql = "SELECT v.IdVariante,p.IdProducto,p.Nombre AS productoNombre,v.SKU,cat.Nombre AS categoria,m.Nombre AS marca,sg.Nombre AS segmento,t.Descripcion AS talle,col.Nombre AS color,v.PrecioVenta,v.StockActual,v.StockMinimo," +
                "CASE WHEN v.StockActual = 0 THEN 'SIN_STOCK' WHEN v.StockActual <= v.StockMinimo THEN 'STOCK_BAJO' ELSE 'STOCK_SUFICIENTE' END AS estadoStock " +
                base + " WHERE " + where + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> qparams = new ArrayList<>(params);
        qparams.add(ReportePagingUtil.offset(p, s));
        qparams.add(s);
        List<StockReporteDetalleDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new StockReporteDetalleDTO(
                rs.getInt("IdVariante"), rs.getInt("IdProducto"), rs.getString("productoNombre"), rs.getString("SKU"),
                rs.getString("categoria"), rs.getString("marca"), rs.getString("segmento"), rs.getString("talle"), rs.getString("color"),
                rs.getBigDecimal("PrecioVenta"), rs.getInt("StockActual"), rs.getInt("StockMinimo"), rs.getString("estadoStock")
        ), qparams.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    public List<StockCategoriaDTO> porCategoria() {
        String sql = "SELECT cat.IdCategoria, cat.Nombre AS categoria, COALESCE(SUM(v.StockActual),0) AS stockTotal, COUNT(v.IdVariante) AS variantes, " +
                "COALESCE(SUM(CASE WHEN v.StockActual=0 THEN 1 ELSE 0 END),0) AS sinStock, COALESCE(SUM(CASE WHEN v.StockActual<=v.StockMinimo THEN 1 ELSE 0 END),0) AS stockBajo " +
                "FROM Categoria cat LEFT JOIN Producto p ON p.IdCategoria=cat.IdCategoria LEFT JOIN VarianteProducto v ON v.IdProducto=p.IdProducto " +
                "GROUP BY cat.IdCategoria, cat.Nombre ORDER BY cat.Nombre";
        return jdbcTemplate.query(sql, (rs, rn) -> new StockCategoriaDTO(rs.getInt("IdCategoria"), rs.getString("categoria"), rs.getLong("stockTotal"), rs.getLong("variantes"), rs.getLong("sinStock"), rs.getLong("stockBajo")));
    }

    public List<StockMarcaDTO> porMarca() {
        String sql = "SELECT m.IdMarca, m.Nombre AS marca, COALESCE(SUM(v.StockActual),0) AS stockTotal, COUNT(v.IdVariante) AS variantes, " +
                "COALESCE(SUM(CASE WHEN v.StockActual=0 THEN 1 ELSE 0 END),0) AS sinStock, COALESCE(SUM(CASE WHEN v.StockActual<=v.StockMinimo THEN 1 ELSE 0 END),0) AS stockBajo " +
                "FROM Marca m LEFT JOIN Producto p ON p.IdMarca=m.IdMarca LEFT JOIN VarianteProducto v ON v.IdProducto=p.IdProducto " +
                "GROUP BY m.IdMarca, m.Nombre ORDER BY m.Nombre";
        return jdbcTemplate.query(sql, (rs, rn) -> new StockMarcaDTO(rs.getInt("IdMarca"), rs.getString("marca"), rs.getLong("stockTotal"), rs.getLong("variantes"), rs.getLong("sinStock"), rs.getLong("stockBajo")));
    }

    public List<StockAlertaDTO> alertas(Integer page, Integer size) {
        // Current state alerts (actuales) + historical
        String actuales = "SELECT NULL AS idAlerta, v.IdVariante, p.Nombre AS productoNombre, v.SKU, v.StockActual, v.StockMinimo, GETDATE() AS fecha, 0 AS atendida, 'ACTUAL' AS tipo " +
                "FROM VarianteProducto v JOIN Producto p ON p.IdProducto=v.IdProducto WHERE v.StockActual <= v.StockMinimo";
        String historicas = "SELECT a.IdAlerta, a.IdVariante, p.Nombre AS productoNombre, v.SKU, a.StockActual, a.StockMinimo, a.Fecha, a.Atendida, 'HISTORICA' AS tipo " +
                "FROM AlertaStock a JOIN VarianteProducto v ON v.IdVariante=a.IdVariante JOIN Producto p ON p.IdProducto=v.IdProducto";
        String sql = "SELECT idAlerta, IdVariante, productoNombre, SKU, StockActual, StockMinimo, fecha, atendida, tipo FROM (" + actuales + " UNION ALL " + historicas + ") x ORDER BY tipo ASC, fecha DESC";
        // simple limit for safety
        int s = ReportePagingUtil.size(size);
        int p = ReportePagingUtil.page(page);
        String paged = sql + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        return jdbcTemplate.query(paged, (rs, rn) -> new StockAlertaDTO(
                (Integer) rs.getObject("idAlerta"), rs.getInt("IdVariante"), rs.getString("productoNombre"), rs.getString("SKU"),
                rs.getInt("StockActual"), rs.getInt("StockMinimo"), rs.getTimestamp("fecha").toLocalDateTime(), rs.getInt("atendida"), rs.getString("tipo")
        ), ReportePagingUtil.offset(p, s), s);
    }

    private Where where(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer segmentoId, Integer talleId, Integer colorId) {
        List<String> conds = new ArrayList<>();
        conds.add("1=1");
        List<Object> params = new ArrayList<>();
        if (categoriaId != null) { conds.add("p.IdCategoria = ?"); params.add(categoriaId); }
        if (marcaId != null) { conds.add("p.IdMarca = ?"); params.add(marcaId); }
        if (productoId != null) { conds.add("p.IdProducto = ?"); params.add(productoId); }
        if (varianteId != null) { conds.add("v.IdVariante = ?"); params.add(varianteId); }
        if (segmentoId != null) { conds.add("v.IdSegmento = ?"); params.add(segmentoId); }
        if (talleId != null) { conds.add("v.IdTalle = ?"); params.add(talleId); }
        if (colorId != null) { conds.add("v.IdColor = ?"); params.add(colorId); }
        return new Where("", String.join(" AND ", conds), params);
    }

    private record Where(String join, String where, List<Object> params) {}
    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
