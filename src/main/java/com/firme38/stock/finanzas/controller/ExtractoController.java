package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.*;
import com.firme38.stock.finanzas.service.ConciliacionService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Importacion de extractos externos (Etapa 10.4.1).
 * Lectura Administrador/Consulta; importacion exclusiva del Administrador.
 */
@RestController
@RequestMapping("/api/finanzas/extractos")
public class ExtractoController {

    private static final String ADMIN = "hasRole('ADMINISTRADOR')";
    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','CONSULTA')";

    private final ConciliacionService service;

    public ExtractoController(ConciliacionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(LECTURA)
    public PageResponse<ExtractoImportacionDTO> listar(
            @RequestParam(required = false) Integer idCuenta,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listarImportaciones(idCuenta, estado, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize(LECTURA)
    public ExtractoImportacionDetalleDTO obtener(@PathVariable Integer id) {
        return service.obtenerImportacion(id);
    }

    @PostMapping("/previsualizar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<ExtractoPreviewDTO> previsualizar(
            @Valid @RequestBody PreviewExtractoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.previsualizar(request, user.getId()));
    }

    @PostMapping("/importar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<ImportacionResultDTO> importar(
            @Valid @RequestBody ImportarExtractoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.importar(request, user.getId()));
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> anular(
            @PathVariable Integer id,
            @Valid @RequestBody AnularExtractoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.anularImportacion(id, request, user.getId()));
    }
}
