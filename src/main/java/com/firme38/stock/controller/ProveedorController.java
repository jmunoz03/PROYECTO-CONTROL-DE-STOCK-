package com.firme38.stock.controller;

import com.firme38.stock.dto.request.ProveedorEstadoRequest;
import com.firme38.stock.dto.request.ProveedorRequest;
import com.firme38.stock.dto.response.ProveedorResponse;
import com.firme38.stock.service.ProveedorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/proveedores")
public class ProveedorController {
    private final ProveedorService proveedorService;
    public ProveedorController(ProveedorService proveedorService) { this.proveedorService = proveedorService; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<ProveedorResponse>> listar(@RequestParam(required = false) String q,
                                                          @RequestParam(required = false) Boolean soloActivos) {
        return ResponseEntity.ok(proveedorService.listar(q, soloActivos));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<ProveedorResponse> buscarPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(proveedorService.buscarPorId(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<ProveedorResponse> crear(@Valid @RequestBody ProveedorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(proveedorService.crear(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<ProveedorResponse> actualizar(@PathVariable Integer id, @Valid @RequestBody ProveedorRequest request) {
        return ResponseEntity.ok(proveedorService.actualizar(id, request));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<ProveedorResponse> cambiarEstado(@PathVariable Integer id, @Valid @RequestBody ProveedorEstadoRequest request) {
        return ResponseEntity.ok(proveedorService.cambiarEstado(id, request));
    }
}