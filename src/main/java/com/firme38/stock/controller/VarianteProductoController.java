package com.firme38.stock.controller;

import com.firme38.stock.dto.request.VarianteProductoRequest;
import com.firme38.stock.dto.response.VarianteProductoResponse;
import com.firme38.stock.mapper.VarianteProductoMapper;
import com.firme38.stock.service.VarianteProductoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/variantes")
public class VarianteProductoController {

    private final VarianteProductoService service;
    private final VarianteProductoMapper mapper;

    public VarianteProductoController(
            VarianteProductoService service,
            VarianteProductoMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<VarianteProductoResponse> listarTodas() {
        return service.listarTodas()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public VarianteProductoResponse buscarPorId(@PathVariable Integer id) {
        return mapper.toResponse(service.buscarPorId(id));
    }

    @GetMapping("/producto/{productoId}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<VarianteProductoResponse> listarPorProducto(@PathVariable Integer productoId) {
        return service.listarPorProducto(productoId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<VarianteProductoResponse> crear(@Valid @RequestBody VarianteProductoRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(mapper.toResponse(service.crear(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public VarianteProductoResponse actualizar(
            @PathVariable Integer id,
            @Valid @RequestBody VarianteProductoRequest request) {
        return mapper.toResponse(service.actualizar(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        service.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
