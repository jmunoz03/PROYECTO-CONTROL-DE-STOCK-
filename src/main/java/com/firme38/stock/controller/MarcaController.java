package com.firme38.stock.controller;

import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.mapper.MarcaMapper;
import com.firme38.stock.model.Marca;
import com.firme38.stock.service.MarcaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/marcas")
public class MarcaController {

    private final MarcaService marcaService;
    private final MarcaMapper marcaMapper;

    public MarcaController(
            MarcaService marcaService,
            MarcaMapper marcaMapper) {

        this.marcaService = marcaService;
        this.marcaMapper = marcaMapper;
    }

    @GetMapping
    public ResponseEntity<List<MarcaResponse>> listarTodas() {

        List<MarcaResponse> marcas =
                marcaService.listarTodas()
                        .stream()
                        .map(marcaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(marcas);
    }

    @GetMapping("/{id}")
    public ResponseEntity<MarcaResponse> buscarPorId(
            @PathVariable Integer id) {

        Marca marca = marcaService.buscarPorId(id);

        return ResponseEntity.ok(
                marcaMapper.toResponse(marca)
        );
    }
}