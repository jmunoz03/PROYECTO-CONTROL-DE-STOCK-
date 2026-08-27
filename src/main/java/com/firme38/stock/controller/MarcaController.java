package com.firme38.stock.controller;

import com.firme38.stock.dto.request.MarcaRequest;
import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.mapper.MarcaMapper;
import com.firme38.stock.model.Marca;
import com.firme38.stock.service.MarcaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
            @PathVariable Long id) {

        Marca marca = marcaService.buscarPorId(id);

        return ResponseEntity.ok(
                marcaMapper.toResponse(marca)
        );
    }

    @PostMapping
    public ResponseEntity<MarcaResponse> crear(
            @Valid @RequestBody MarcaRequest request) {

        Marca marca = Marca.builder()
                .nombre(request.nombre())
                .descripcion(request.descripcion())
                .activo(request.activo() != null
                        ? request.activo()
                        : true)
                .build();

        Marca creada = marcaService.crear(marca);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(marcaMapper.toResponse(creada));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MarcaResponse> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody MarcaRequest request) {

        Marca datos = Marca.builder()
                .nombre(request.nombre())
                .descripcion(request.descripcion())
                .activo(request.activo() != null
                        ? request.activo()
                        : true)
                .build();

        Marca actualizada =
                marcaService.actualizar(id, datos);

        return ResponseEntity.ok(
                marcaMapper.toResponse(actualizada)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(
            @PathVariable Long id) {

        marcaService.eliminar(id);

        return ResponseEntity.noContent().build();
    }
}