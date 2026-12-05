package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.service.FinanzasExportService;
import com.firme38.stock.finanzas.service.FinanzasReporteService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Reportes financieros (Etapa 10.4.2).
 * Lectura Administrador/Consulta. Exportacion Excel/PDF con los mismos filtros.
 */
@RestController
@RequestMapping("/api/finanzas/reportes")
public class ReporteFinancieroController {

    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','CONSULTA')";

    private final FinanzasReporteService service;
    private final FinanzasExportService exportService;

    public ReporteFinancieroController(FinanzasReporteService service, FinanzasExportService exportService) {
        this.service = service;
        this.exportService = exportService;
    }

    @GetMapping("/resumen")
    @PreAuthorize(LECTURA)
    public ResumenFinancieroDTO resumen(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.resumen(periodo, desde, hasta);
    }

    @GetMapping("/flujo-caja")
    @PreAuthorize(LECTURA)
    public FlujoCajaDTO flujoCaja(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.flujoCaja(periodo, desde, hasta);
    }

    @GetMapping("/ventas")
    @PreAuthorize(LECTURA)
    public VentasReporteDTO ventas(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.ventas(periodo, desde, hasta);
    }

    @GetMapping("/gastos")
    @PreAuthorize(LECTURA)
    public GastosReporteDTO gastos(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.gastos(periodo, desde, hasta);
    }

    @GetMapping("/compras")
    @PreAuthorize(LECTURA)
    public ComprasReporteDTO compras(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.compras(periodo, desde, hasta);
    }

    @GetMapping("/{tipo}/exportar")
    @PreAuthorize(LECTURA)
    public ResponseEntity<byte[]> exportar(
            @PathVariable String tipo,
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(defaultValue = "xlsx") String formato) {
        return exportService.exportar(tipo, periodo, desde, hasta, formato);
    }
}
