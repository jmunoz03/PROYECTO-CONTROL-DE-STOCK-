package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.*;
import com.firme38.stock.finanzas.service.CuentasPorPagarService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Cuentas por pagar a proveedores (Etapa 10.4.3).
 * Lectura Administrador/EncargadoStock/Consulta; alta Administrador/EncargadoStock;
 * pago y anulacion exclusivos del Administrador.
 */
@RestController
@RequestMapping("/api/finanzas/cuentas-por-pagar")
public class CuentasPorPagarController {

    private static final String ADMIN = "hasRole('ADMINISTRADOR')";
    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')";
    private static final String CREAR = "hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')";

    private final CuentasPorPagarService service;

    public CuentasPorPagarController(CuentasPorPagarService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(LECTURA)
    public PageResponse<ObligacionDTO> listar(
            @RequestParam(required = false) Integer idProveedor,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer idCompra,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listar(idProveedor, estado, idCompra, desde, hasta, page, size);
    }

    @GetMapping("/resumen")
    @PreAuthorize(LECTURA)
    public ResumenCuentasPorPagarDTO resumen() {
        return service.resumen();
    }

    @GetMapping("/proveedores")
    @PreAuthorize(LECTURA)
    public List<ProveedorFinancieroDTO> proveedores() {
        return service.listarProveedores();
    }

    @GetMapping("/proveedores/{idProveedor}")
    @PreAuthorize(LECTURA)
    public ProveedorObligacionesDTO proveedor(@PathVariable Integer idProveedor) {
        return service.obtenerProveedor(idProveedor);
    }

    @GetMapping("/{id}")
    @PreAuthorize(LECTURA)
    public ObligacionDetalleDTO obtener(@PathVariable Integer id) {
        return service.obtener(id);
    }

    @PostMapping
    @PreAuthorize(CREAR)
    public ResponseEntity<OperacionResponse> crear(
            @Valid @RequestBody CrearObligacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.crear(request, user.getId()));
    }

    @PostMapping("/{id}/pagar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> pagar(
            @PathVariable Integer id,
            @Valid @RequestBody PagarObligacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.pagar(id, request, user.getId()));
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> anular(
            @PathVariable Integer id,
            @Valid @RequestBody AnularObligacionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.anular(id, request, user.getId()));
    }
}
