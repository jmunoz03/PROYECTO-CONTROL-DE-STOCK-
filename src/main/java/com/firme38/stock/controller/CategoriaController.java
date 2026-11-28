package com.firme38.stock.controller;

import com.firme38.stock.dto.request.CategoriaEstadoRequest;
import com.firme38.stock.dto.request.CategoriaRequest;
import com.firme38.stock.dto.response.CategoriaResponse;
import com.firme38.stock.service.CategoriaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/categorias", "/categorias"})
public class CategoriaController {

    private final CategoriaService categoriaService;

    public CategoriaController(CategoriaService categoriaService) {
        this.categoriaService = categoriaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<CategoriaResponse>> listar(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean soloActivas) {
        return ResponseEntity.ok(categoriaService.listar(q, soloActivas));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<CategoriaResponse> buscarPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(categoriaService.buscarPorId(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<CategoriaResponse> crear(@Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoriaService.crear(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<CategoriaResponse> actualizar(@PathVariable Integer id, @Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.ok(categoriaService.actualizar(id, request));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<CategoriaResponse> cambiarEstado(@PathVariable Integer id, @Valid @RequestBody CategoriaEstadoRequest request) {
        return ResponseEntity.ok(categoriaService.cambiarEstado(id, request));
    }
}