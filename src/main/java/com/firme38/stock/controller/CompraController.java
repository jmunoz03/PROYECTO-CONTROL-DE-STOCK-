package com.firme38.stock.controller;

import com.firme38.stock.dto.request.RecibirCompraRequest;
import com.firme38.stock.dto.request.RegistrarCompraRequest;
import com.firme38.stock.dto.response.CompraResponse;
import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.service.CompraService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/compras")
public class CompraController {

    private final CompraService compraService;

    public CompraController(CompraService compraService) {
        this.compraService = compraService;
    }

    @PostMapping("/registrar")
    public ResponseEntity<String> registrarCompra(
            @RequestBody RegistrarCompraRequest request) {

        compraService.registrarCompra(request);
        return ResponseEntity.ok("Compra registrada correctamente");
    }

    @PostMapping("/{id}/recibir")
    public ResponseEntity<String> recibirCompra(
            @PathVariable Integer id,
            @RequestBody RecibirCompraRequest request) {

        Integer usuarioId = request != null ? request.usuarioId() : null;
        compraService.recibirCompra(id, usuarioId);
        return ResponseEntity.ok("Compra recibida correctamente");
    }

    @GetMapping
    public ResponseEntity<List<CompraResponse>> listarCompras() {
        return ResponseEntity.ok(compraService.listarCompras());
    }

    @GetMapping("/{id}")
    public ResponseEntity<CompraResponse> obtenerPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(compraService.obtenerPorId(id));
    }

    @GetMapping("/{id}/movimientos")
    public ResponseEntity<List<MovimientoStockResponse>> listarMovimientos(@PathVariable Integer id) {
        return ResponseEntity.ok(compraService.listarMovimientosPorCompra(id));
    }
}
