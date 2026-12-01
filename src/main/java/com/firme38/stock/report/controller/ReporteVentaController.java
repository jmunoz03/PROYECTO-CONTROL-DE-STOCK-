package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.ventas.*;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteVentaService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/reportes/ventas")
public class ReporteVentaController {

    private final ReporteVentaService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteVentaController(ReporteVentaService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service;
        this.exportService = exportService;
        this.configService = configService;
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public VentaReporteResumenDTO resumen(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                          @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                          @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                          @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId) {
        return service.resumen(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId);
    }

    @GetMapping("/detalle")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ReportePageResponse<VentaReporteDetalleDTO> detalle(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                               @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                               @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                               @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId,
                                                               @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.detalle(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, page, size, sort);
    }

    @GetMapping("/productos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ReportePageResponse<VentaReporteProductoDTO> productos(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                                  @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                                  @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                                  @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId,
                                                                  @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.productos(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, page, size, sort);
    }

    @GetMapping("/detalle/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<byte[]> exportDetalleExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                     @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                     @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                     @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Ventas - Detalle", periodo, desde, hasta, filtros(estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("ID Venta", "Fecha", "Estado", "Cliente", "Vendedor", "Medio Pago", "Items", "Total");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.idVenta(), v.fecha(), v.estado(), v.clienteNombre(), v.vendedor(), v.medioPago(), v.cantidadItems(), v.total()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ventas_detalle.xlsx");
    }

    @GetMapping("/detalle/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<byte[]> exportDetallePdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                   @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                   @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                   @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Ventas - Detalle", periodo, desde, hasta, filtros(estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("ID", "Fecha", "Estado", "Cliente", "Vendedor", "Medio Pago", "Items", "Total");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.idVenta(), v.fecha(), v.estado(), v.clienteNombre(), v.vendedor(), v.medioPago(), v.cantidadItems(), v.total()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ventas_detalle.pdf");
    }

    @GetMapping("/productos/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<byte[]> exportProductosExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                       @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                       @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                       @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllProductos(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Ventas - Productos", periodo, desde, hasta, filtros(estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Segmento", "Categoría", "Marca", "Unidades", "Importe");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.productoNombre(), v.sku(), v.talle(), v.color(), v.segmento(), v.categoria(), v.marca(), v.unidadesVendidas(), v.importeVendido()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ventas_productos.xlsx");
    }

    @GetMapping("/productos/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<byte[]> exportProductosPdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                     @RequestParam(required = false) String estado, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer clienteId,
                                                     @RequestParam(required = false) String medioPago, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                     @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) String sort) {
        var all = fetchAllProductos(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, sort);
        var meta = meta("Reporte de Ventas - Productos", periodo, desde, hasta, filtros(estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Categoría", "Marca", "Unidades", "Importe");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.productoNombre(), v.sku(), v.talle(), v.color(), v.categoria(), v.marca(), v.unidadesVendidas(), v.importeVendido()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ventas_productos.pdf");
    }

    private List<VentaReporteDetalleDTO> fetchAllDetalle(String periodo, String desde, String hasta, String estado, Integer usuarioId, Integer clienteId, String medioPago, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId, String sort) {
        List<VentaReporteDetalleDTO> all = new ArrayList<>();
        int page = 0; int size = 100;
        while (true) {
            var r = service.detalle(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, page, size, sort);
            all.addAll(r.content());
            if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
            if (r.last()) break;
            page++;
        }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }

    private List<VentaReporteProductoDTO> fetchAllProductos(String periodo, String desde, String hasta, String estado, Integer usuarioId, Integer clienteId, String medioPago, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId, String sort) {
        List<VentaReporteProductoDTO> all = new ArrayList<>();
        int page = 0; int size = 100;
        while (true) {
            var r = service.productos(periodo, desde, hasta, estado, usuarioId, clienteId, medioPago, productoId, varianteId, categoriaId, marcaId, page, size, sort);
            all.addAll(r.content());
            if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
            if (r.last()) break;
            page++;
        }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }

    private ReporteExportService.ExportMeta meta(String nombreReporte, String periodo, String desde, String hasta, String filtros) {
        String nc = "Firme38";
        try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        String per = periodo != null && !periodo.isBlank() ? periodo : ((desde != null ? desde : "") + " a " + (hasta != null ? hasta : ""));
        return new ReporteExportService.ExportMeta(nc, nombreReporte, per, filtros, ReporteExportUtil.usuarioActual());
    }

    private String filtros(String estado, Integer usuarioId, Integer clienteId, String medioPago, Integer productoId, Integer varianteId, Integer categoriaId, Integer marcaId) {
        List<String> f = new ArrayList<>();
        if (estado != null && !estado.isBlank()) f.add("estado=" + estado);
        if (usuarioId != null) f.add("usuarioId=" + usuarioId);
        if (clienteId != null) f.add("clienteId=" + clienteId);
        if (medioPago != null && !medioPago.isBlank()) f.add("medioPago=" + medioPago);
        if (productoId != null) f.add("productoId=" + productoId);
        if (varianteId != null) f.add("varianteId=" + varianteId);
        if (categoriaId != null) f.add("categoriaId=" + categoriaId);
        if (marcaId != null) f.add("marcaId=" + marcaId);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
