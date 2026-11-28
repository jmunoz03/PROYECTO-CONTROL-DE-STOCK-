
package com.firme38.stock.controller;

import com.firme38.stock.dto.request.AjusteStockRequest;
import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.mapper.MovimientoStockMapper;
import com.firme38.stock.model.MovimientoStock;
import com.firme38.stock.service.MovimientoStockService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<MovimientoStockResponse>> listarTodos() {
        List<MovimientoStockResponse> movimientos =
                movimientoStockService.listarTodos()
                        .stream()
                        .map(movimientoStockMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(movimientos);
    }

    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<MovimientoStockResponse> buscarPorId(
            @PathVariable Integer id) {

        MovimientoStock movimiento =
                movimientoStockService.buscarPorId(id);

        return ResponseEntity.ok(
                movimientoStockMapper.toResponse(movimiento)
        );
    }

    @GetMapping("/variante/{varianteProductoId}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<MovimientoStockResponse>> listarPorVariante(
            @PathVariable Integer varianteProductoId) {

        List<MovimientoStockResponse> movimientos =
                movimientoStockService
                        .listarPorVariante(varianteProductoId)
                        .stream()
                        .map(movimientoStockMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(movimientos);
    }

    @PostMapping("/ajustar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ENCARGADOSTOCK')")
    public ResponseEntity<String> ajustarStock(
            @RequestBody AjusteStockRequest request) {

        movimientoStockService.ajustarStock(request);

        return ResponseEntity.ok(
                "Ajuste de stock realizado correctamente"
        );
    }
}
