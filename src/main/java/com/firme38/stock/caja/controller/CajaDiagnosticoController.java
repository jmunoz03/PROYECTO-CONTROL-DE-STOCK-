package com.firme38.stock.caja.controller;

import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.dto.CajaMedioPagoDTO;
import com.firme38.stock.caja.dto.CajaResumenPeriodoDTO;
import com.firme38.stock.caja.service.CajaDiagnosticoService;
import com.firme38.stock.caja.util.CajaDiagnosticoConstantes;
import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Endpoints de solo lectura para la Caja en modo diagnóstico.
 * No expone operaciones de escritura ni datos financieros sensibles más allá de totales.
 */
@RestController
@RequestMapping("/api/caja")
public class CajaDiagnosticoController {

    private static final String ROLES = "hasAnyRole('ADMINISTRADOR','CONSULTA')";

    private final CajaDiagnosticoService service;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configService;

    public CajaDiagnosticoController(CajaDiagnosticoService service,
                                     ReporteExportService exportService,
                                     ConfiguracionNegocioService configService) {
        this.service = service;
        this.exportService = exportService;
        this.configService = configService;
    }

    @GetMapping("/diagnostico")
    @PreAuthorize(ROLES)
    public CajaDiagnosticoDTO diagnostico(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.obtener(periodo, desde, hasta);
    }

    @GetMapping("/diagnostico/export/excel")
    @PreAuthorize(ROLES)
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        CajaDiagnosticoDTO diag = service.obtener(periodo, desde, hasta);
        var meta = meta(periodo, diag);
        return ReporteExportUtil.excelResponse(
                exportService.excel(meta, headers(), filas(diag), totalesLabels(), totalesValores(diag)),
                "caja_diagnostico_teorico.xlsx");
    }

    @GetMapping("/diagnostico/export/pdf")
    @PreAuthorize(ROLES)
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        CajaDiagnosticoDTO diag = service.obtener(periodo, desde, hasta);
        var meta = meta(periodo, diag);
        return ReporteExportUtil.pdfResponse(
                exportService.pdf(meta, headers(), filas(diag), totalesLabels(), totalesValores(diag)),
                "caja_diagnostico_teorico.pdf");
    }

    private ReporteExportService.ExportMeta meta(String periodo, CajaDiagnosticoDTO diag) {
        String nc = "Firme38";
        try {
            nc = configService.obtenerActual().nombreComercial();
        } catch (Exception ignored) {
            // La configuración puede no estar disponible; no es un dato financiero.
        }
        String rango = diag.desde() + " a " + diag.hasta();
        if (periodo != null && !periodo.isBlank()) {
            rango = periodo.trim().toUpperCase() + " (" + rango + ")";
        }
        return new ReporteExportService.ExportMeta(
                nc,
                "CAJA — DIAGNÓSTICO (datos teóricos y declarados)",
                rango,
                CajaDiagnosticoConstantes.ADVERTENCIA_LEGADO,
                ReporteExportUtil.usuarioActual()
        );
    }

    private List<String> headers() {
        return List.of("Concepto", "Cantidad", "Importe");
    }

    private List<List<Object>> filas(CajaDiagnosticoDTO diag) {
        CajaResumenPeriodoDTO r = diag.resumen();
        List<List<Object>> rows = new ArrayList<>();
        rows.add(List.of("Ventas confirmadas", r.cantidadVentasConfirmadas(), r.importeVentasConfirmadas()));
        rows.add(List.of("Ventas anuladas", r.cantidadVentasAnuladas(), r.importeVentasAnuladas()));
        rows.add(List.of("Efectivo teórico declarado", diag.efectivoTeorico().cantidadVentasConfirmadas(), diag.efectivoTeorico().importe()));
        rows.add(List.of("Compras recibidas", r.comprasRecibidas(), r.importeComprasRecibidas()));
        rows.add(List.of("Compras pendientes", r.comprasPendientes(), r.importeComprasPendientes()));
        rows.add(List.of("Compras anuladas", r.comprasAnuladas(), r.importeComprasAnuladas()));
        for (CajaMedioPagoDTO m : diag.ventasPorMedio()) {
            rows.add(List.of("Confirmadas " + m.medioPago(), m.confirmadasCantidad(), m.confirmadasImporte()));
            rows.add(List.of("Anuladas " + m.medioPago(), m.anuladasCantidad(), m.anuladasImporte()));
        }
        return rows;
    }

    private List<String> totalesLabels() {
        return List.of("Modo", "Efectivo teórico declarado", "Advertencia");
    }

    private List<Object> totalesValores(CajaDiagnosticoDTO diag) {
        return List.of(
                "DIAGNÓSTICO — datos teóricos y declarados, no dinero real",
                valor(diag.efectivoTeorico().importe()),
                CajaDiagnosticoConstantes.ADVERTENCIA_LEGADO
        );
    }

    private BigDecimal valor(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
