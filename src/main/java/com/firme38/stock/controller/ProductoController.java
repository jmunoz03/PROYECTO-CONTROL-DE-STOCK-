package com.firme38.stock.controller;

import com.firme38.stock.model.Producto;
import com.firme38.stock.repository.ProductoRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/productos")
public class ProductoController {

    private final ProductoRepository productoRepository;

    public ProductoController(ProductoRepository productoRepository) {
        this.productoRepository = productoRepository;
    }

    @GetMapping
    public List<Producto> listar() {
        return productoRepository.findAll();
    }

    @PostMapping
    public ResponseEntity<Producto> crear(@RequestBody Producto producto) {
        return ResponseEntity.ok(productoRepository.save(producto));
    }

    @GetMapping("/categoria/{categoriaId}")
    public List<Producto> listarPorCategoria(@PathVariable Long categoriaId) {
        return productoRepository.findByCategoriaId(categoriaId);
    }

    @GetMapping("/marca/{marcaId}")
    public List<Producto> listarPorMarca(@PathVariable Long marcaId) {
        return productoRepository.findByMarcaId(marcaId);
    }

    @GetMapping("/activos")
    public List<Producto> listarActivos() {
        return productoRepository.findByActivoTrue();
    }
}