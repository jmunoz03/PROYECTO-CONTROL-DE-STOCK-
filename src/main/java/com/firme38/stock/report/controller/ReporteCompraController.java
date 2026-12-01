package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.compras.*;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteCompraService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/reportes/compras")
public class ReporteCompraController {

    private final ReporteCompraService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteCompraController(ReporteCompraService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service; this.exportService = exportService; this.configService = configService;
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public CompraReporteResumenDTO resumen(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                           @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                           @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId) {
        return service.resumen(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId);
    }

    @GetMapping("/detalle")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ReportePageResponse<CompraReporteDetalleDTO> detalle(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                                @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                                @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId,
                                                                @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.detalle(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, page, size, sort);
    }

    @GetMapping("/productos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ReportePageResponse<CompraReporteProductoDTO> productos(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                                   @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                                   @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId,
                                                                   @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.productos(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, page, size, sort);
    }

    @GetMapping("/detalle/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportDetalleExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                     @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                     @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Compras - Detalle", periodo, desde, hasta, filtros(estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("ID Compra", "Fecha", "Estado", "Proveedor", "Usuario", "Comprobante", "Items", "Total");
        List<List<Object>> rows = new ArrayList<>();
        for (var c : all) rows.add(List.of(c.idCompra(), c.fecha(), c.estado(), c.proveedorNombre(), c.usuarioNombre(), c.nroComprobante(), c.cantidadItems(), c.total()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_compras_detalle.xlsx");
    }

    @GetMapping("/detalle/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportDetallePdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                   @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                   @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Compras - Detalle", periodo, desde, hasta, filtros(estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("ID", "Fecha", "Estado", "Proveedor", "Usuario", "Comprobante", "Items", "Total");
        List<List<Object>> rows = new ArrayList<>();
        for (var c : all) rows.add(List.of(c.idCompra(), c.fecha(), c.estado(), c.proveedorNombre(), c.usuarioNombre(), c.nroComprobante(), c.cantidadItems(), c.total()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_compras_detalle.pdf");
    }

    @GetMapping("/productos/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportProductosExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                       @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                       @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllProductos(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Compras - Productos", periodo, desde, hasta, filtros(estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Categoría", "Marca", "Unidades", "Costo Total", "Costo Promedio");
        List<List<Object>> rows = new ArrayList<>();
        for (var c : all) rows.add(List.of(c.productoNombre(), c.sku(), c.talle(), c.color(), c.categoria(), c.marca(), c.unidadesCompradas(), c.costoTotal(), c.costoPromedio()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_compras_productos.xlsx");
    }

    @GetMapping("/productos/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportProductosPdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                     @RequestParam(required = false) String estado, @RequestParam(required = false) Integer proveedorId, @RequestParam(required = false) Integer usuarioId,
                                                     @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllProductos(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Compras - Productos", periodo, desde, hasta, filtros(estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Categoría", "Marca", "Unidades", "Costo Total", "Costo Prom.");
        List<List<Object>> rows = new ArrayList<>();
        for (var c : all) rows.add(List.of(c.productoNombre(), c.sku(), c.talle(), c.color(), c.categoria(), c.marca(), c.unidadesCompradas(), c.costoTotal(), c.costoPromedio()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_compras_productos.pdf");
    }

    private List<CompraReporteDetalleDTO> fetchAllDetalle(String periodo, String desde, String hasta, String estado, Integer proveedorId, Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId, String sort) {
        List<CompraReporteDetalleDTO> all = new ArrayList<>(); int page = 0; int size = 100;
        while (true) { var r = service.detalle(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, page, size, sort); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private List<CompraReporteProductoDTO> fetchAllProductos(String periodo, String desde, String hasta, String estado, Integer proveedorId, Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId, String sort) {
        List<CompraReporteProductoDTO> all = new ArrayList<>(); int page = 0; int size = 100;
        while (true) { var r = service.productos(periodo, desde, hasta, estado, proveedorId, usuarioId, productoId, varianteId, categoriaId, marcaId, page, size, sort); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private ReporteExportService.ExportMeta meta(String nombreReporte, String periodo, String desde, String hasta, String filtros) {
        String nc = "Firme38"; try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        String per = periodo != null && !periodo.isBlank() ? periodo : ((desde != null ? desde : "") + " a " + (hasta != null ? hasta : ""));
        return new ReporteExportService.ExportMeta(nc, nombreReporte, per, filtros, ReporteExportUtil.usuarioActual());
    }
    private String filtros(String estado, Integer proveedorId, Integer usuarioId, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId) {
        List<String> f = new ArrayList<>();
        if (estado != null && !estado.isBlank()) f.add("estado=" + estado);
        if (proveedorId != null) f.add("proveedorId=" + proveedorId);
        if (usuarioId != null) f.add("usuarioId=" + usuarioId);
        if (productoId != null) f.add("productoId=" + productoId);
        if (varianteId != null) f.add("varianteId=" + varianteId);
        if (categoriaId != null) f.add("categoriaId=" + categoriaId);
        if (marcaId != null) f.add("marcaId=" + marcaId);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
