package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.ventas.VentaReporteProductoDTO;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteRankingService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/reportes")
public class ReporteRankingController {

    private final ReporteRankingService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteRankingController(ReporteRankingService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service; this.exportService = exportService; this.configService = configService;
    }

    @GetMapping("/productos-mas-vendidos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ReportePageResponse<VentaReporteProductoDTO> productosMasVendidos(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                                             @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer segmentoId,
                                                                             @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                                             @RequestParam(required = false) Integer top, @RequestParam(required = false) String ordenPor,
                                                                             @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return service.productosMasVendidos(periodo, desde, hasta, categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor, page, size);
    }

    @GetMapping("/productos-mas-vendidos/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                              @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer segmentoId,
                                              @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                              @RequestParam(required = false) Integer top, @RequestParam(required = false) String ordenPor) {
        var all = fetchAll(periodo, desde, hasta, categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor);
        var meta = meta("Reporte de Productos Más Vendidos", periodo, desde, hasta, filtros(categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Segmento", "Categoría", "Marca", "Unidades", "Importe");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.productoNombre(), v.sku(), v.talle(), v.color(), v.segmento(), v.categoria(), v.marca(), v.unidadesVendidas(), v.importeVendido()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ranking_productos.xlsx");
    }

    @GetMapping("/productos-mas-vendidos/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportPdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                            @RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer segmentoId,
                                            @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                            @RequestParam(required = false) Integer top, @RequestParam(required = false) String ordenPor) {
        var all = fetchAll(periodo, desde, hasta, categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor);
        var meta = meta("Reporte de Productos Más Vendidos", periodo, desde, hasta, filtros(categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor));
        var headers = List.of("Producto", "SKU", "Talle", "Color", "Categoría", "Marca", "Unidades", "Importe");
        List<List<Object>> rows = new ArrayList<>();
        for (var v : all) rows.add(List.of(v.productoNombre(), v.sku(), v.talle(), v.color(), v.categoria(), v.marca(), v.unidadesVendidas(), v.importeVendido()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_ranking_productos.pdf");
    }

    private List<VentaReporteProductoDTO> fetchAll(String periodo, String desde, String hasta, Integer categoriaId, Integer marcaId, Integer segmentoId, Integer productoId, Integer varianteId, Integer top, String ordenPor) {
        List<VentaReporteProductoDTO> all = new ArrayList<>(); int page = 0, size = 100;
        while (true) { var r = service.productosMasVendidos(periodo, desde, hasta, categoriaId, marcaId, segmentoId, productoId, varianteId, top, ordenPor, page, size); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private ReporteExportService.ExportMeta meta(String nombreReporte, String periodo, String desde, String hasta, String filtros) {
        String nc = "Firme38"; try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        String per = periodo != null && !periodo.isBlank() ? periodo : ((desde != null ? desde : "") + " a " + (hasta != null ? hasta : ""));
        return new ReporteExportService.ExportMeta(nc, nombreReporte, per, filtros, ReporteExportUtil.usuarioActual());
    }
    private String filtros(Integer categoriaId, Integer marcaId, Integer segmentoId, Integer productoId, Integer varianteId, Integer top, String ordenPor) {
        List<String> f = new ArrayList<>();
        if (categoriaId != null) f.add("categoriaId=" + categoriaId); if (marcaId != null) f.add("marcaId=" + marcaId);
        if (segmentoId != null) f.add("segmentoId=" + segmentoId); if (productoId != null) f.add("productoId=" + productoId);
        if (varianteId != null) f.add("varianteId=" + varianteId); if (top != null) f.add("top=" + top);
        if (ordenPor != null && !ordenPor.isBlank()) f.add("ordenPor=" + ordenPor);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
