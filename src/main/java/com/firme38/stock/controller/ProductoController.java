
package com.firme38.stock.controller;

import com.firme38.stock.dto.request.ProductoRequest;
import com.firme38.stock.dto.response.ProductoResponse;
import com.firme38.stock.mapper.ProductoMapper;
import com.firme38.stock.model.Producto;
import com.firme38.stock.repository.ProductoRepository;
import com.firme38.stock.service.ProductoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/productos")
public class ProductoController {

    private final ProductoRepository productoRepository;
    private final ProductoMapper productoMapper;
    private final ProductoService productoService;

    public ProductoController(
            ProductoRepository productoRepository,
            ProductoMapper productoMapper,
            ProductoService productoService) {

        this.productoRepository = productoRepository;
        this.productoMapper = productoMapper;
        this.productoService = productoService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<ProductoResponse> listar() {
        return productoRepository.findAll()
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/categoria/{categoriaId}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<ProductoResponse> listarPorCategoria(
            @PathVariable Integer categoriaId) {

        return productoRepository.findByCategoriaId(categoriaId)
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/marca/{marcaId}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<ProductoResponse> listarPorMarca(
            @PathVariable Integer marcaId) {

        return productoRepository.findByMarcaId(marcaId)
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/activos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<ProductoResponse> listarActivos() {
        return productoRepository.findByActivoTrue()
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<ProductoResponse> crear(@Valid @RequestBody ProductoRequest request) {
        Producto creado = productoService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(productoMapper.toResponse(creado));
    }
}
