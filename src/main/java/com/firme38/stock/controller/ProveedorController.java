package com.firme38.stock.controller;

import com.firme38.stock.dto.response.ProveedorResponse;
import com.firme38.stock.mapper.ProveedorMapper;
import com.firme38.stock.model.Proveedor;
import com.firme38.stock.service.ProveedorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/proveedores")
public class ProveedorController {

    private final ProveedorService proveedorService;
    private final ProveedorMapper proveedorMapper;

    public ProveedorController(ProveedorService proveedorService, ProveedorMapper proveedorMapper) {
        this.proveedorService = proveedorService;
        this.proveedorMapper = proveedorMapper;
    }

    @GetMapping
    public ResponseEntity<List<ProveedorResponse>> listarTodos() {
        List<ProveedorResponse> proveedores = proveedorService.listarTodos()
                .stream()
                .map(proveedorMapper::toResponse)
                .toList();
        return ResponseEntity.ok(proveedores);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProveedorResponse> buscarPorId(@PathVariable Integer id) {
        Proveedor proveedor = proveedorService.buscarPorId(id);
        return ResponseEntity.ok(proveedorMapper.toResponse(proveedor));
    }
}
