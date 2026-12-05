package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.*;
import com.firme38.stock.finanzas.service.ConciliacionService;
import com.firme38.stock.finanzas.service.FinanzasExportService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Conciliacion financiera (Etapa 10.4.1).
 * Lectura Administrador/Consulta; escritura exclusiva del Administrador.
 */
@RestController
@RequestMapping("/api/finanzas/conciliaciones")
public class ConciliacionController {

    private static final String ADMIN = "hasRole('ADMINISTRADOR')";
    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','CONSULTA')";

    private final ConciliacionService service;

    public ConciliacionController(ConciliacionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(LECTURA)
    public PageResponse<ConciliacionDTO> listar(
            @RequestParam(required = false) Integer idCuenta,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listar(idCuenta, estado, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize(LECTURA)
    public ConciliacionDetalleDTO obtener(@PathVariable Integer id) {
        return service.obtener(id);
    }

    @PostMapping
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> crear(
            @Valid @RequestBody CrearConciliacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.crear(request, user.getId()));
    }

    @PostMapping("/{id}/confirmar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> confirmar(
            @PathVariable Integer id,
            @Valid @RequestBody ConfirmarConciliacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.confirmar(id, request, user.getId()));
    }

    @PostMapping("/{id}/items/{idItem}/asociar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> asociar(
            @PathVariable Integer id,
            @PathVariable Long idItem,
            @Valid @RequestBody AsociarItemRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.asociar(id, idItem, request, user.getId()));
    }

    @PostMapping("/{id}/items/{idItem}/desasociar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> desasociar(
            @PathVariable Integer id,
            @PathVariable Long idItem,
            @Valid @RequestBody DesasociarItemRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.desasociar(id, idItem, request, user.getId()));
    }

    @PostMapping("/{id}/items/{idItem}/revisar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> revisar(
            @PathVariable Integer id,
            @PathVariable Long idItem,
            @Valid @RequestBody RevisarItemRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.revisar(id, idItem, request, user.getId()));
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> anular(
            @PathVariable Integer id,
            @Valid @RequestBody AnularConciliacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.anular(id, request, user.getId()));
    }

    @PostMapping("/{id}/refrescar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<ConciliacionRefreshDTO> refrescar(
            @PathVariable Integer id,
            @Valid @RequestBody RefrescarConciliacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.refrescar(id, request, user.getId()));
    }
}
