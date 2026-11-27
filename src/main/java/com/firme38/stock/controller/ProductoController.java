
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
    public List<ProductoResponse> listar() {
        return productoRepository.findAll()
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/categoria/{categoriaId}")
    public List<ProductoResponse> listarPorCategoria(
            @PathVariable Integer categoriaId) {

        return productoRepository.findByCategoriaId(categoriaId)
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/marca/{marcaId}")
    public List<ProductoResponse> listarPorMarca(
            @PathVariable Integer marcaId) {

        return productoRepository.findByMarcaId(marcaId)
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @GetMapping("/activos")
    public List<ProductoResponse> listarActivos() {
        return productoRepository.findByActivoTrue()
                .stream()
                .map(productoMapper::toResponse)
                .toList();
    }

    @PostMapping
    public ResponseEntity<ProductoResponse> crear(@Valid @RequestBody ProductoRequest request) {
        Producto creado = productoService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(productoMapper.toResponse(creado));
    }
}
