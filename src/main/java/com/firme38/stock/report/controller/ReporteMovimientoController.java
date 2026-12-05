package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.movimientos.MovimientoReporteDTO;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteMovimientoService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/reportes/movimientos")
public class ReporteMovimientoController {

    private final ReporteMovimientoService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public ReporteMovimientoController(ReporteMovimientoService service, ReporteExportService exportService, ConfiguracionNegocioService configService) {
        this.service = service; this.exportService = exportService; this.configService = configService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ReportePageResponse<MovimientoReporteDTO> listar(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                                            @RequestParam(required = false) String tipoMovimiento, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer productoId,
                                                            @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer compraId, @RequestParam(required = false) Integer ventaId,
                                                            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return service.listar(periodo, desde, hasta, tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId, page, size, sort);
    }

    @GetMapping("/export/excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                              @RequestParam(required = false) String tipoMovimiento, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer productoId,
                                              @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer compraId, @RequestParam(required = false) Integer ventaId, @RequestParam(required = false) String sort) {
        var all = fetchAll(periodo, desde, hasta, tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId, sort);
        var meta = meta("Reporte de Movimientos de Stock", periodo, desde, hasta, filtros(tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId));
        var headers = List.of("ID", "Fecha", "Producto", "SKU", "Talle", "Color", "Tipo", "Cantidad", "Usuario", "Compra", "Venta", "Observación");
        List<List<Object>> rows = new ArrayList<>();
        // Arrays.asList tolera columnas opcionales nulas (compra/venta/talle/color/observacion).
        for (var m : all) rows.add(Arrays.asList(m.idMovimiento(), m.fecha(), m.productoNombre(), m.sku(), m.talle(), m.color(), m.tipoMovimiento(), m.cantidad(), m.usuarioNombre(), m.idCompra(), m.idVenta(), m.observacion()));
        return ReporteExportUtil.excelResponse(exportService.excel(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_movimientos.xlsx");
    }

    @GetMapping("/export/pdf")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<byte[]> exportPdf(@RequestParam(required = false) String periodo, @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                            @RequestParam(required = false) String tipoMovimiento, @RequestParam(required = false) Integer usuarioId, @RequestParam(required = false) Integer productoId,
                                            @RequestParam(required = false) Integer varianteId, @RequestParam(required = false) Integer compraId, @RequestParam(required = false) Integer ventaId, @RequestParam(required = false) String sort) {
        var all = fetchAll(periodo, desde, hasta, tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId, sort);
        var meta = meta("Reporte de Movimientos de Stock", periodo, desde, hasta, filtros(tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId));
        var headers = List.of("Fecha", "Producto", "SKU", "Tipo", "Cant.", "Usuario", "Obs.");
        List<List<Object>> rows = new ArrayList<>();
        for (var m : all) rows.add(Arrays.asList(m.fecha(), m.productoNombre(), m.sku(), m.tipoMovimiento(), m.cantidad(), m.usuarioNombre(), m.observacion()));
        return ReporteExportUtil.pdfResponse(exportService.pdf(meta, headers, rows, List.of("Total registros"), List.of(all.size())), "reporte_movimientos.pdf");
    }

    private List<MovimientoReporteDTO> fetchAll(String periodo, String desde, String hasta, String tipoMovimiento, Integer usuarioId, Integer productoId, Integer varianteId, Integer compraId, Integer ventaId, String sort) {
        List<MovimientoReporteDTO> all = new ArrayList<>(); int page = 0, size = 100;
        while (true) { var r = service.listar(periodo, desde, hasta, tipoMovimiento, usuarioId, productoId, varianteId, compraId, ventaId, page, size, sort); all.addAll(r.content()); if (r.totalElements() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros."); if (r.last()) break; page++; }
        if (all.size() > 5000) throw new IllegalArgumentException("La exportación supera el límite de 5000 filas. Reduzca los filtros.");
        return all;
    }
    private ReporteExportService.ExportMeta meta(String nombreReporte, String periodo, String desde, String hasta, String filtros) {
        String nc = "Firme38"; try { nc = configService.obtenerActual().nombreComercial(); } catch (Exception ignored) {}
        String per = periodo != null && !periodo.isBlank() ? periodo : ((desde != null ? desde : "") + " a " + (hasta != null ? hasta : ""));
        return new ReporteExportService.ExportMeta(nc, nombreReporte, per, filtros, ReporteExportUtil.usuarioActual());
    }
    private String filtros(String tipoMovimiento, Integer usuarioId, Integer productoId, Integer varianteId, Integer compraId, Integer ventaId) {
        List<String> f = new ArrayList<>();
        if (tipoMovimiento != null && !tipoMovimiento.isBlank()) f.add("tipoMovimiento=" + tipoMovimiento);
        if (usuarioId != null) f.add("usuarioId=" + usuarioId); if (productoId != null) f.add("productoId=" + productoId);
        if (varianteId != null) f.add("varianteId=" + varianteId); if (compraId != null) f.add("compraId=" + compraId); if (ventaId != null) f.add("ventaId=" + ventaId);
        return f.isEmpty() ? "Sin filtros" : String.join(", ", f);
    }
}
