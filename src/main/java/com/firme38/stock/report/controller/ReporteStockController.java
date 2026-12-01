package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.stock.*;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteStockService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/reportes/stock")
public class ReporteStockController {

    private final ReporteStockService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteStockController(ReporteStockService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service; this.exportService = exportService; this.configService = configService;
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public StockReporteResumenDTO resumen(@RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer segmentoId) {
        return service.resumen(categoriaId, marcaId, productoId, varianteId, segmentoId);
    }

    @GetMapping("/detalle")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ReportePageResponse<StockReporteDetalleDTO> detalle(@RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                               @RequestParam(required = false) Integer segmentoId, @RequestParam(required = false) Integer talleId, @RequestParam(required = false) Integer colorId,
                                                               @RequestParam(required = false) String estadoStock, @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.detalle(categoriaId, marcaId, productoId, varianteId, segmentoId, talleId, colorId, estadoStock, page, size, sort);
    }

    @GetMapping("/detalle/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportDetalleExcel(@RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                     @RequestParam(required = false) Integer segmentoId, @RequestParam(required = false) Integer talleId, @RequestParam(required = false) Integer colorId,
                                                     @RequestParam(required = false) String estadoStock, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(categoriaId, marcaId, productoId, varianteId, segmentoId, talleId, colorId, estadoStock, sort);
        var meta = meta("Reporte de Stock - Detalle", filtros(categoriaId, marcaId, productoId, varianteId, segmentoId, estadoStock));
        var headers = List.of("Producto", "SKU", "Categoría", "Marca", "Segmento", "Talle", "Color", "Precio Venta", "Stock Actual", "Stock Mínimo", "Estado");
        List<List<Object>> rows = new ArrayList<>();
        for (var s : all) rows.add(List.of(s.productoNombre(), s.sku(), s.categoria(), s.marca(), s.segmento(), s.talle(), s.color(), s.precioVenta(), s.stockActual(), s.stockMinimo(), s.estadoStock()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_stock_detalle.xlsx");
    }

    @GetMapping("/detalle/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportDetallePdf(@RequestParam(required = false) Integer categoriaId, @RequestParam(required = false) Integer marcaId, @RequestParam(required = false) Integer productoId, @RequestParam(required = false) Integer varianteId,
                                                   @RequestParam(required = false) Integer segmentoId, @RequestParam(required = false) Integer talleId, @RequestParam(required = false) Integer colorId,
                                                   @RequestParam(required = false) String estadoStock, @RequestParam(required = false) String sort) {
        var all = fetchAllDetalle(categoriaId, marcaId, productoId, varianteId, segmentoId, talleId, colorId, estadoStock, sort);
        var meta = meta("Reporte de Stock - Detalle", filtros(categoriaId, marcaId, productoId, varianteId, segmentoId, estadoStock));
        var headers = List.of("Producto", "SKU", "Categoría", "Marca", "Talle", "Color", "Stock", "Mín.", "Estado");
        List<List<Object>> rows = new ArrayList<>();
        for (var s : all) rows.add(List.of(s.productoNombre(), s.sku(), s.categoria(), s.marca(), s.talle(), s.color(), s.stockActual(), s.stockMinimo(), s.estadoStock()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_stock_detalle.pdf");
    }

    @GetMapping("/alertas")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<StockAlertaDTO> alertas(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) { return service.alertas(page, size); }

    @GetMapping("/categorias")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<StockCategoriaDTO> porCategoria() { return service.porCategoria(); }

    @GetMapping("/marcas")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<StockMarcaDTO> porMarca() { return service.porMarca(); }

    private List<StockReporteDetalleDTO> fetchAllDetalle(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer segmentoId, Integer talleId, Integer colorId, String estadoStock, String sort) {
        List<StockReporteDetalleDTO> all = new ArrayList<>(); int page = 0, size = 100;
        while (true) { var r = service.detalle(categoriaId, marcaId, productoId, varianteId, segmentoId, talleId, colorId, estadoStock, page, size, sort); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private ReporteExportService.ExportMeta meta(String nombreReporte, String filtros) {
        String nc = "Firme38"; try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        return new ReporteExportService.ExportMeta(nc, nombreReporte, "Actual", filtros, ReporteExportUtil.usuarioActual());
    }
    private String filtros(Integer categoriaId, Integer marcaId, Integer productoId, Integer varianteId, Integer segmentoId, String estadoStock) {
        List<String> f = new ArrayList<>();
        if (categoriaId != null) f.add("categoriaId=" + categoriaId); if (marcaId != null) f.add("marcaId=" + marcaId);
        if (productoId != null) f.add("productoId=" + productoId); if (varianteId != null) f.add("varianteId=" + varianteId);
        if (segmentoId != null) f.add("segmentoId=" + segmentoId); if (estadoStock != null && !estadoStock.isBlank()) f.add("estadoStock=" + estadoStock);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
