package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.RevisarAlertaRequest;
import com.firme38.stock.finanzas.service.AlertaService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Alertas y control de inconsistencias (Etapa 10.4.4).
 * Lectura Administrador/Consulta; generacion y revision exclusivas del Administrador.
 */
@RestController
@RequestMapping("/api/finanzas/alertas")
public class AlertaController {

    private static final String ADMIN = "hasRole('ADMINISTRADOR')";
    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','CONSULTA')";

    private final AlertaService service;

    public AlertaController(AlertaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(LECTURA)
    public AlertasResumenDTO listar(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String prioridad,
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listar(estado, prioridad, tipo, page, size);
    }

    @PostMapping("/generar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> generar(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.generar(user.getId()));
    }

    @PostMapping("/{id}/revisar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> revisar(
            @PathVariable Long id,
            @Valid @RequestBody RevisarAlertaRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.revisar(id, request, user.getId()));
    }
}
