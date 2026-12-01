package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.movimientos.MovimientoReporteDTO;
import com.firme38.stock.report.util.ReporteFechaResolver;
import com.firme38.stock.report.util.ReportePagingUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReporteMovimientoService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteMovimientoService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ReportePageResponse<MovimientoReporteDTO> listar(String periodo, String desde, String hasta, String tipoMovimiento,
                                                            Integer usuarioId, Integer productoId, Integer varianteId,
                                                            Integer compraId, Integer ventaId, Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("fecha", "idMovimiento", "tipoMovimiento", "cantidad"), "fecha desc, idMovimiento desc");
        orderBy = orderBy.replace("fecha", "ms.Fecha").replace("idMovimiento", "ms.IdMovimiento").replace("tipoMovimiento", "ms.TipoMovimiento").replace("cantidad", "ms.Cantidad");

        List<String> conds = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        conds.add("ms.Fecha >= ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde())));
        conds.add("ms.Fecha < ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta())));
        if (tipoMovimiento != null && !tipoMovimiento.isBlank()) { conds.add("ms.TipoMovimiento = ?"); params.add(tipoMovimiento.trim().toUpperCase()); }
        if (usuarioId != null) { conds.add("ms.IdUsuario = ?"); params.add(usuarioId); }
        if (productoId != null) { conds.add("p.IdProducto = ?"); params.add(productoId); }
        if (varianteId != null) { conds.add("ms.IdVariante = ?"); params.add(varianteId); }
        if (compraId != null) { conds.add("ms.IdCompra = ?"); params.add(compraId); }
        if (ventaId != null) { conds.add("ms.IdVenta = ?"); params.add(ventaId); }
        String where = String.join(" AND ", conds);

        String base = "FROM MovimientoStock ms JOIN VarianteProducto v ON v.IdVariante=ms.IdVariante JOIN Producto p ON p.IdProducto=v.IdProducto " +
                "LEFT JOIN Talle t ON t.IdTalle=v.IdTalle LEFT JOIN Color col ON col.IdColor=v.IdColor LEFT JOIN Segmento sg ON sg.IdSegmento=v.IdSegmento " +
                "JOIN Usuario u ON u.IdUsuario=ms.IdUsuario WHERE " + where;
        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) " + base, Long.class, params.toArray()));
        String sql = "SELECT ms.IdMovimiento,ms.Fecha,ms.TipoMovimiento,ms.Cantidad,v.IdVariante,p.IdProducto,p.Nombre AS productoNombre,v.SKU,t.Descripcion AS talle,col.Nombre AS color,sg.Nombre AS segmento,ms.IdUsuario,CONCAT(u.Nombre,' ',u.Apellido) AS usuarioNombre,ms.IdCompra,ms.IdVenta,ms.Observacion " +
                base + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> q = new ArrayList<>(params);
        q.add(ReportePagingUtil.offset(p, s));
        q.add(s);
        List<MovimientoReporteDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new MovimientoReporteDTO(
                rs.getInt("IdMovimiento"), rs.getTimestamp("Fecha").toLocalDateTime(), rs.getString("TipoMovimiento"), rs.getInt("Cantidad"),
                rs.getInt("IdVariante"), rs.getInt("IdProducto"), rs.getString("productoNombre"), rs.getString("SKU"),
                rs.getString("talle"), rs.getString("color"), rs.getString("segmento"),
                rs.getInt("IdUsuario"), rs.getString("usuarioNombre"),
                (Integer) rs.getObject("IdCompra"), (Integer) rs.getObject("IdVenta"), rs.getString("Observacion")
        ), q.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
