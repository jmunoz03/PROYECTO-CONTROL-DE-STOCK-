package com.firme38.stock.controller;

import com.firme38.stock.dto.request.MovimientoStockRequest;
import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.mapper.MovimientoStockMapper;
import com.firme38.stock.model.MovimientoStock;
import com.firme38.stock.service.MovimientoStockService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/movimientos-stock")
public class MovimientoStockController {

    private final MovimientoStockService movimientoStockService;
    private final MovimientoStockMapper movimientoStockMapper;

    public MovimientoStockController(
            MovimientoStockService movimientoStockService,
            MovimientoStockMapper movimientoStockMapper) {

        this.movimientoStockService = movimientoStockService;
        this.movimientoStockMapper = movimientoStockMapper;
    }

    @GetMapping
    public ResponseEntity<List<MovimientoStockResponse>> listarTodos() {

        List<MovimientoStockResponse> movimientos =
                movimientoStockService.listarTodos()
                        .stream()
                        .map(movimientoStockMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(movimientos);
    }

    @GetMapping("/{id}")
    public ResponseEntity<MovimientoStockResponse> buscarPorId(
            @PathVariable Long id) {

        MovimientoStock movimiento =
                movimientoStockService.buscarPorId(id);

        return ResponseEntity.ok(
                movimientoStockMapper.toResponse(movimiento)
        );
    }

    @GetMapping("/variante/{varianteProductoId}")
    public ResponseEntity<List<MovimientoStockResponse>> listarPorVariante(
            @PathVariable Long varianteProductoId) {

        List<MovimientoStockResponse> movimientos =
                movimientoStockService
                        .listarPorVariante(varianteProductoId)
                        .stream()
                        .map(movimientoStockMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(movimientos);
    }

    @PostMapping
    public ResponseEntity<MovimientoStockResponse> registrarMovimiento(
            @Valid @RequestBody MovimientoStockRequest request) {

        MovimientoStock movimiento =
                movimientoStockService.registrarMovimiento(
                        request.varianteProductoId(),
                        request.tipo(),
                        request.cantidad(),
                        request.observacion()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(movimientoStockMapper.toResponse(movimiento));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(
            @PathVariable Long id) {

        movimientoStockService.eliminar(id);

        return ResponseEntity.noContent().build();
    }
}