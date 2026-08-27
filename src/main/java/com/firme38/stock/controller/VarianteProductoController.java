package com.firme38.stock.controller;

import com.firme38.stock.dto.request.VarianteProductoRequest;
import com.firme38.stock.dto.response.VarianteProductoResponse;
import com.firme38.stock.mapper.VarianteProductoMapper;
import com.firme38.stock.model.Producto;
import com.firme38.stock.model.VarianteProducto;
import com.firme38.stock.repository.ProductoRepository;
import com.firme38.stock.service.VarianteProductoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/variantes")
public class VarianteProductoController {

    private final VarianteProductoService varianteProductoService;
    private final VarianteProductoMapper varianteProductoMapper;
    private final ProductoRepository productoRepository;

    public VarianteProductoController(
            VarianteProductoService varianteProductoService,
            VarianteProductoMapper varianteProductoMapper,
            ProductoRepository productoRepository) {

        this.varianteProductoService = varianteProductoService;
        this.varianteProductoMapper = varianteProductoMapper;
        this.productoRepository = productoRepository;
    }

    @GetMapping
    public ResponseEntity<List<VarianteProductoResponse>> listarTodas() {

        List<VarianteProductoResponse> variantes =
                varianteProductoService.listarTodas()
                        .stream()
                        .map(varianteProductoMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(variantes);
    }

    @GetMapping("/{id}")
    public ResponseEntity<VarianteProductoResponse> buscarPorId(
            @PathVariable Long id) {

        VarianteProducto variante =
                varianteProductoService.buscarPorId(id);

        return ResponseEntity.ok(
                varianteProductoMapper.toResponse(variante)
        );
    }

    @GetMapping("/producto/{productoId}")
    public ResponseEntity<List<VarianteProductoResponse>> listarPorProducto(
            @PathVariable Long productoId) {

        List<VarianteProductoResponse> variantes =
                varianteProductoService
                        .listarPorProducto(productoId)
                        .stream()
                        .map(varianteProductoMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(variantes);
    }

    @PostMapping
    public ResponseEntity<VarianteProductoResponse> crear(
            @Valid @RequestBody VarianteProductoRequest request) {

        Producto producto = productoRepository
                .findById(request.productoId())
                .orElseThrow(() ->
                        new RuntimeException("Producto no encontrado"));

        VarianteProducto variante = VarianteProducto.builder()
                .producto(producto)
                .talle(request.talle())
                .color(request.color())
                .stockActual(request.stockActual() != null
                        ? request.stockActual()
                        : 0)
                .stockMinimo(request.stockMinimo() != null
                        ? request.stockMinimo()
                        : 0)
                .activo(request.activo() != null
                        ? request.activo()
                        : true)
                .build();

        VarianteProducto creada =
                varianteProductoService.crear(variante);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(varianteProductoMapper.toResponse(creada));
    }

    @PutMapping("/{id}")
    public ResponseEntity<VarianteProductoResponse> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody VarianteProductoRequest request) {

        Producto producto = productoRepository
                .findById(request.productoId())
                .orElseThrow(() ->
                        new RuntimeException("Producto no encontrado"));

        VarianteProducto datos = VarianteProducto.builder()
                .producto(producto)
                .talle(request.talle())
                .color(request.color())
                .stockActual(request.stockActual() != null
                        ? request.stockActual()
                        : 0)
                .stockMinimo(request.stockMinimo() != null
                        ? request.stockMinimo()
                        : 0)
                .activo(request.activo() != null
                        ? request.activo()
                        : true)
                .build();

        VarianteProducto actualizada =
                varianteProductoService.actualizar(id, datos);

        return ResponseEntity.ok(
                varianteProductoMapper.toResponse(actualizada)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(
            @PathVariable Long id) {

        varianteProductoService.eliminar(id);

        return ResponseEntity.noContent().build();
    }
}