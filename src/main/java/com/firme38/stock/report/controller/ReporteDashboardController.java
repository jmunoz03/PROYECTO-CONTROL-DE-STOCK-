package com.firme38.stock.report.controller;

import com.firme38.stock.report.dto.dashboard.DashboardKpisDTO;
import com.firme38.stock.report.service.ReporteDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reportes/dashboard")
public class ReporteDashboardController {

    private final ReporteDashboardService service;

    public ReporteDashboardController(ReporteDashboardService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public DashboardKpisDTO obtener(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta) {
        return service.obtener(periodo, desde, hasta);
    }
}
