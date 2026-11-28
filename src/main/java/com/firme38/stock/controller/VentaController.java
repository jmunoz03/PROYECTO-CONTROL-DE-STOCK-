package com.firme38.stock.controller;

import com.firme38.stock.dto.request.AnularVentaRequest;
import com.firme38.stock.dto.request.RegistrarVentaRequest;
import com.firme38.stock.dto.response.VentaResponse;
import com.firme38.stock.service.VentaService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ventas")
public class VentaController {

    private final VentaService ventaService;

    public VentaController(VentaService ventaService) {
        this.ventaService = ventaService;
    }

    @PostMapping("/registrar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    public ResponseEntity<String> registrarVenta(
            @RequestBody RegistrarVentaRequest request) {

        ventaService.registrarVenta(request);

        return ResponseEntity.ok("Venta registrada correctamente");
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<String> anularVenta(
            @PathVariable Integer id,
            @RequestBody AnularVentaRequest request) {

        Integer usuarioId = request != null ? request.usuarioId() : null;
        ventaService.anularVenta(id, usuarioId);

        return ResponseEntity.ok("Venta anulada correctamente");
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<List<VentaResponse>> listarVentas() {
        return ResponseEntity.ok(ventaService.listarVentas());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CONSULTA')")
    public ResponseEntity<VentaResponse> obtenerPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(ventaService.obtenerPorId(id));
    }
}