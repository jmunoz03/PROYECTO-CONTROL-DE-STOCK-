package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.margenes.*;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteMargenService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/reportes/ganancias")
public class ReporteMargenController {

    private final ReporteMargenService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteMargenController(ReporteMargenService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service; this.exportService = exportService; this.configService = configService;
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public MargenResumenDTO resumen(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                    @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId) {
        return service.resumen(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId);
    }

    @GetMapping("/detalle")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ReportePageResponse<MargenDetalleDTO> detalle(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                         @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                         @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.detalle(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId, page, size, sort);
    }

    @GetMapping("/productos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ReportePageResponse<MargenProductoDTO> productos(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                            @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.productos(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId, page, size, sort);
    }

    @GetMapping("/detalle/export/excel")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<byte[]> exportDetalleExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                     @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId, sort);
        var meta = meta("Reporte de Ganancias Estimadas - Detalle", periodo, desde, hasta, filtros(categoriaId, marcaId, productoId, varianteId));
        var headers = List.of("Venta", "Fecha", "Cliente", "Vendedor", "Ingreso Neto", "Costo Estimado", "Margen Bruto Est.", "Margen %", "Costo Ref.");
        List<List<Object>> rows = new ArrayList<>();
        for (var m : all) rows.add(List.of(m.ventaId(), m.fecha(), m.cliente(), m.vendedor(), m.ingresoNeto(), m.costoEstimado(), m.margenBrutoEstimado(), m.margenPorcentual(), m.tieneCostoReferencia() ? "Sí" : "Sin costo de referencia"));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Advertencia"), List.of(MargenResumenDTO.ADVERTENCIA)), "reporte_ganancias_detalle.xlsx");
    }

    @GetMapping("/detalle/export/pdf")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<byte[]> exportDetallePdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                   @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId, sort);
        var meta = meta("Reporte de Ganancias Estimadas - Detalle", periodo, desde, hasta, filtros(categoriaId, marcaId, productoId, varianteId));
        var headers = List.of("Venta", "Fecha", "Cliente", "Ingreso", "Costo Est.", "Margen", "%", "Costo Ref.");
        List<List<Object>> rows = new ArrayList<>();
        for (var m : all) rows.add(List.of(m.ventaId(), m.fecha(), m.cliente(), m.ingresoNeto(), m.costoEstimado(), m.margenBrutoEstimado(), m.margenPorcentual(), m.tieneCostoReferencia() ? "Sí" : "No"));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Advertencia"), List.of(MargenResumenDTO.ADVERTENCIA)), "reporte_ganancias_detalle.pdf");
    }

    private List<MargenDetalleDTO> fetchAllDetalle(String periodo, String desde, String hasta, Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, String sort) {
        List<MargenDetalleDTO> all = new ArrayList<>(); int page = 0, size = 100;
        while (true) { var r = service.detalle(periodo, desde, hasta, categoriaId, marcaId, productoId, varianteId, page, size, sort); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private ReporteExportService.ExportMeta meta(String nombreReporte, String periodo, String desde, String hasta, String filtros) {
        String nc = "Firme38"; try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        String per = periodo != null && !periodo.isBlank() ? periodo : ((desde != null ? desde : "") + " a " + (hasta != null ? hasta : ""));
        return new ReporteExportService.ExportMeta(nc, nombreReporte, per, filtros + " | " + MargenResumenDTO.ADVERTENCIA, ReporteExportUtil.usuarioActual());
    }
    private String filtros(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId) {
        List<String> f = new ArrayList<>();
        if (categoriaId != null) f.add("categoriaId=" + categoriaId); if (marcaId != null) f.add("marcaId=" + marcaId);
        if (productoId != null) f.add("productoId=" + productoId); if (varianteId != null) f.add("varianteId=" + varianteId);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
