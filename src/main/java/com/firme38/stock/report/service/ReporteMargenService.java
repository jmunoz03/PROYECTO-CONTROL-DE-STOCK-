package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.margenes.*;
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
public class ReporteMargenService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteMargenService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final String ULTIMO_COSTO = "OUTER APPLY (SELECT TOP 1 dc.CostoUnitario FROM DetalleCompra dc JOIN Compra c ON c.IdCompra=dc.IdCompra WHERE dc.IdVariante=dv.IdVariante AND c.Estado='RECIBIDA' ORDER BY c.Fecha DESC, c.IdCompra DESC, dc.NroLinea DESC) uc ";

    public MargenResumenDTO resumen(String periodo, String desde, String hasta, Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        List<Object> params = new ArrayList<>();
        String where = where(rango, categoriaId, marcaId, productoId, varianteId, params);
        String sql = "SELECT " +
                "COALESCE(SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento ELSE 0 END),0) AS ingresoConCosto, " +
                "COALESCE(SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN CAST(dv.Cantidad AS decimal(18,2))*uc.CostoUnitario ELSE 0 END),0) AS costoEstimado, " +
                "COALESCE(SUM(CASE WHEN uc.CostoUnitario IS NULL THEN CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento ELSE 0 END),0) AS importeSinCosto, " +
                "COALESCE(COUNT(DISTINCT CASE WHEN uc.CostoUnitario IS NOT NULL THEN v.IdVenta END),0) AS ventasConCosto, " +
                "COALESCE(COUNT(DISTINCT CASE WHEN uc.CostoUnitario IS NULL THEN v.IdVenta END),0) AS ventasSinCosto " +
                "FROM DetalleVenta dv JOIN Venta v ON v.IdVenta=dv.IdVenta JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto " + ULTIMO_COSTO + " WHERE " + where;
        Map<String, Object> m = jdbcTemplate.queryForMap(sql, params.toArray());
        BigDecimal ingreso = toBD(m.get("ingresoConCosto"));
        BigDecimal costo = toBD(m.get("costoEstimado"));
        BigDecimal margen = ingreso.subtract(costo);
        BigDecimal pct = ingreso.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO : margen.multiply(BigDecimal.valueOf(100)).divide(ingreso, 2, RoundingMode.HALF_UP);
        return new MargenResumenDTO(rango.desde(), rango.hasta(), ingreso, costo, margen, pct, toLong(m.get("ventasConCosto")), toLong(m.get("ventasSinCosto")), toBD(m.get("importeSinCosto")), MargenResumenDTO.ADVERTENCIA);
    }

    public ReportePageResponse<MargenDetalleDTO> detalle(String periodo, String desde, String hasta, Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("fecha", "margenBrutoEstimado", "ingresoNeto"), "fecha desc");
        orderBy = orderBy.replace("fecha", "Fecha");
        List<Object> params = new ArrayList<>();
        String where = where(rango, categoriaId, marcaId, productoId, varianteId, params);
        String base = "FROM (SELECT v.IdVenta, MAX(v.Fecha) AS Fecha, MAX(CASE WHEN c.IdCliente IS NULL THEN 'Consumidor Final' ELSE CONCAT(c.Nombre,' ',c.Apellido) END) AS cliente, MAX(CONCAT(u.Nombre,' ',u.Apellido)) AS vendedor, " +
                "COALESCE(SUM(CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento),0) AS ingresoNeto, " +
                "COALESCE(SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN CAST(dv.Cantidad AS decimal(18,2))*uc.CostoUnitario ELSE 0 END),0) AS costoEstimado, " +
                "CASE WHEN COUNT(*)=SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN 1 ELSE 0 END) THEN 1 ELSE 0 END AS tieneCosto " +
                "FROM DetalleVenta dv JOIN Venta v ON v.IdVenta=dv.IdVenta LEFT JOIN Cliente c ON c.IdCliente=v.IdCliente JOIN Usuario u ON u.IdUsuario=v.IdUsuario " +
                "JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto " + ULTIMO_COSTO + " WHERE " + where + " GROUP BY v.IdVenta) x ";
        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) " + base, Long.class, params.toArray()));
        String sql = "SELECT IdVenta, Fecha, cliente, vendedor, ingresoNeto, costoEstimado, (ingresoNeto-costoEstimado) AS margenBrutoEstimado, " +
                "CASE WHEN ingresoNeto=0 THEN 0 ELSE CAST(((ingresoNeto-costoEstimado)*100.0/ingresoNeto) AS decimal(18,2)) END AS margenPorcentual, tieneCosto " +
                base + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> q = new ArrayList<>(params);
        q.add(ReportePagingUtil.offset(p, s)); q.add(s);
        List<MargenDetalleDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new MargenDetalleDTO(
                rs.getInt("IdVenta"), rs.getTimestamp("Fecha").toLocalDateTime(), rs.getString("cliente"), rs.getString("vendedor"),
                rs.getBigDecimal("ingresoNeto"), rs.getBigDecimal("costoEstimado"), rs.getBigDecimal("margenBrutoEstimado"),
                rs.getBigDecimal("margenPorcentual"), rs.getInt("tieneCosto") == 1
        ), q.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    public ReportePageResponse<MargenProductoDTO> productos(String periodo, String desde, String hasta, Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer page, Integer size, String sort) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        int p = ReportePagingUtil.page(page);
        int s = ReportePagingUtil.size(size);
        String orderBy = ReportePagingUtil.sort(sort, Set.of("margenBrutoEstimado", "ingresoNeto", "unidadesVendidas"), "margenBrutoEstimado desc");
        List<Object> params = new ArrayList<>();
        String where = where(rango, categoriaId, marcaId, productoId, varianteId, params);
        String base = "FROM (SELECT p.IdProducto,p.Nombre AS productoNombre,vp.IdVariante,vp.SKU,cat.Nombre AS categoria,m.Nombre AS marca,COALESCE(SUM(dv.Cantidad),0) AS unidadesVendidas," +
                "COALESCE(SUM(CAST(dv.Cantidad AS decimal(18,2))*dv.PrecioUnitario-dv.Descuento),0) AS ingresoNeto," +
                "COALESCE(SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN CAST(dv.Cantidad AS decimal(18,2))*uc.CostoUnitario ELSE 0 END),0) AS costoEstimado," +
                "CASE WHEN COUNT(*)=SUM(CASE WHEN uc.CostoUnitario IS NOT NULL THEN 1 ELSE 0 END) THEN 1 ELSE 0 END AS tieneCosto " +
                "FROM DetalleVenta dv JOIN Venta v ON v.IdVenta=dv.IdVenta JOIN VarianteProducto vp ON vp.IdVariante=dv.IdVariante JOIN Producto p ON p.IdProducto=vp.IdProducto " +
                "LEFT JOIN Categoria cat ON cat.IdCategoria=p.IdCategoria LEFT JOIN Marca m ON m.IdMarca=p.IdMarca " + ULTIMO_COSTO + " WHERE " + where + " GROUP BY p.IdProducto,p.Nombre,vp.IdVariante,vp.SKU,cat.Nombre,m.Nombre) x ";
        long total = toLong(jdbcTemplate.queryForObject("SELECT COUNT(*) " + base, Long.class, params.toArray()));
        String sql = "SELECT IdProducto,productoNombre,IdVariante,SKU,categoria,marca,unidadesVendidas,ingresoNeto,costoEstimado,(ingresoNeto-costoEstimado) AS margenBrutoEstimado," +
                "CASE WHEN ingresoNeto=0 THEN 0 ELSE CAST(((ingresoNeto-costoEstimado)*100.0/ingresoNeto) AS decimal(18,2)) END AS margenPorcentual,tieneCosto " +
                base + " ORDER BY " + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> q = new ArrayList<>(params);
        q.add(ReportePagingUtil.offset(p, s)); q.add(s);
        List<MargenProductoDTO> content = jdbcTemplate.query(sql, (rs, rn) -> new MargenProductoDTO(
                rs.getInt("IdProducto"), rs.getString("productoNombre"), rs.getInt("IdVariante"), rs.getString("SKU"), rs.getString("categoria"), rs.getString("marca"),
                rs.getLong("unidadesVendidas"), rs.getBigDecimal("ingresoNeto"), rs.getBigDecimal("costoEstimado"), rs.getBigDecimal("margenBrutoEstimado"),
                rs.getBigDecimal("margenPorcentual"), rs.getInt("tieneCosto") == 1
        ), q.toArray());
        return ReportePageResponse.of(content, p, s, total);
    }

    private String where(ReporteFechaResolver.Rango rango, Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, List<Object> params) {
        List<String> conds = new ArrayList<>();
        conds.add("v.Estado='CONFIRMADA'");
        conds.add("v.Fecha >= ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde())));
        conds.add("v.Fecha < ?"); params.add(Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta())));
        if (categoriaId != null) { conds.add("p.IdCategoria = ?"); params.add(categoriaId); }
        if (marcaId != null) { conds.add("p.IdMarca = ?"); params.add(marcaId); }
        if (productoId != null) { conds.add("p.IdProducto = ?"); params.add(productoId); }
        if (varianteId != null) { conds.add("dv.IdVariante = ?"); params.add(varianteId); }
        return String.join(" AND ", conds);
    }

    private BigDecimal toBD(Object o) { if (o == null) return BigDecimal.ZERO; if (o instanceof BigDecimal bd) return bd; return new BigDecimal(o.toString()); }
    private long toLong(Object o) { if (o == null) return 0L; if (o instanceof Number n) return n.longValue(); return Long.parseLong(o.toString()); }
}
