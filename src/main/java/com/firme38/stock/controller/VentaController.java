package com.firme38.stock.controller;

import com.firme38.stock.dto.request.RegistrarVentaRequest;
import com.firme38.stock.service.VentaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ventas")
public class VentaController {

    private final VentaService ventaService;

    public VentaController(VentaService ventaService) {
        this.ventaService = ventaService;
    }

    @PostMapping("/registrar")
    public ResponseEntity<String> registrarVenta(
            @RequestBody RegistrarVentaRequest request) {

        ventaService.registrarVenta(request);

        return ResponseEntity.ok("Venta registrada correctamente");
    }
}