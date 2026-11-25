
package com.firme38.stock.controller;

import com.firme38.stock.dto.request.VarianteProductoRequest;
import com.firme38.stock.dto.response.VarianteProductoResponse;
import com.firme38.stock.mapper.VarianteProductoMapper;
import com.firme38.stock.model.*;
import com.firme38.stock.repository.*;
import com.firme38.stock.service.VarianteProductoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/variantes")
public class VarianteProductoController {

    private final VarianteProductoService service;
    private final VarianteProductoMapper mapper;
    private final ProductoRepository productoRepository;
    private final SegmentoRepository segmentoRepository;
    private final TalleRepository talleRepository;
    private final ColorRepository colorRepository;

    public VarianteProductoController(
            VarianteProductoService service,
            VarianteProductoMapper mapper,
            ProductoRepository productoRepository,
            SegmentoRepository segmentoRepository,
            TalleRepository talleRepository,
            ColorRepository colorRepository) {

        this.service = service;
        this.mapper = mapper;
        this.productoRepository = productoRepository;
        this.segmentoRepository = segmentoRepository;
        this.talleRepository = talleRepository;
        this.colorRepository = colorRepository;
    }

    @GetMapping
    public List<VarianteProductoResponse> listarTodas() {
        return service.listarTodas()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public VarianteProductoResponse buscarPorId(
            @PathVariable Integer id) {

        return mapper.toResponse(service.buscarPorId(id));
    }

    @GetMapping("/producto/{productoId}")
    public List<VarianteProductoResponse> listarPorProducto(
            @PathVariable Integer productoId) {

        return service.listarPorProducto(productoId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @PostMapping
    public ResponseEntity<VarianteProductoResponse> crear(
            @Valid @RequestBody VarianteProductoRequest request) {

        VarianteProducto variante = construirVariante(request);

        VarianteProducto creada = service.crear(variante);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(mapper.toResponse(creada));
    }

    @PutMapping("/{id}")
    public VarianteProductoResponse actualizar(
            @PathVariable Integer id,
            @Valid @RequestBody VarianteProductoRequest request) {

        VarianteProducto datos = construirVariante(request);

        return mapper.toResponse(service.actualizar(id, datos));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(
            @PathVariable Integer id) {

        service.eliminar(id);

        return ResponseEntity.noContent().build();
    }

    private VarianteProducto construirVariante(
            VarianteProductoRequest request) {

        Producto producto = productoRepository
                .findById(request.productoId())
                .orElseThrow(() ->
                        new RuntimeException("Producto no encontrado"));

        Segmento segmento = segmentoRepository
                .findById(request.segmentoId())
                .orElseThrow(() ->
                        new RuntimeException("Segmento no encontrado"));

        Talle talle = talleRepository
                .findById(request.talleId())
                .orElseThrow(() ->
                        new RuntimeException("Talle no encontrado"));

        Color color = colorRepository
                .findById(request.colorId())
                .orElseThrow(() ->
                        new RuntimeException("Color no encontrado"));

        return VarianteProducto.builder()
                .producto(producto)
                .segmento(segmento)
                .talle(talle)
                .color(color)
                .sku(request.sku())
                .precioVenta(request.precioVenta())
                .stockActual(request.stockActual() != null
                        ? request.stockActual() : 0)
                .stockMinimo(request.stockMinimo() != null
                        ? request.stockMinimo() : 0)
                .build();
    }
}
