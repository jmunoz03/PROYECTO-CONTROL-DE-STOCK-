
package com.firme38.stock.controller;

import com.firme38.stock.dto.response.ProductoResponse;
import com.firme38.stock.mapper.ProductoMapper;
import com.firme38.stock.repository.ProductoRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/productos")
public class ProductoController {

    private final ProductoRepository productoRepository;
    private final ProductoMapper productoMapper;

    public ProductoController(
            ProductoRepository productoRepository,
            ProductoMapper productoMapper) {

        this.productoRepository = productoRepository;
        this.productoMapper = productoMapper;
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
}
