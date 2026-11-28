package com.firme38.stock.controller;

import com.firme38.stock.dto.request.MarcaEstadoRequest;
import com.firme38.stock.dto.request.MarcaRequest;
import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.service.MarcaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/marcas")
public class MarcaController {
    private final MarcaService marcaService;
    public MarcaController(MarcaService marcaService) { this.marcaService = marcaService; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<MarcaResponse>> listar(@RequestParam(required = false) String q,
                                                      @RequestParam(required = false) Boolean soloActivas) {
        return ResponseEntity.ok(marcaService.listar(q, soloActivas));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<MarcaResponse> buscarPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(marcaService.buscarPorId(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<MarcaResponse> crear(@Valid @RequestBody MarcaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marcaService.crear(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<MarcaResponse> actualizar(@PathVariable Integer id, @Valid @RequestBody MarcaRequest request) {
        return ResponseEntity.ok(marcaService.actualizar(id, request));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<MarcaResponse> cambiarEstado(@PathVariable Integer id, @Valid @RequestBody MarcaEstadoRequest request) {
        return ResponseEntity.ok(marcaService.cambiarEstado(id, request));
    }
}