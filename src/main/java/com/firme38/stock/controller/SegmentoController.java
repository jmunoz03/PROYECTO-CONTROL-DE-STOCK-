package com.firme38.stock.controller;

import com.firme38.stock.dto.response.SegmentoResponse;
import com.firme38.stock.repository.SegmentoRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/segmentos")
public class SegmentoController {

    private final SegmentoRepository segmentoRepository;

    public SegmentoController(SegmentoRepository segmentoRepository) {
        this.segmentoRepository = segmentoRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<SegmentoResponse> listar() {
        return segmentoRepository.findAll().stream()
                .map(s -> new SegmentoResponse(s.getId(), s.getNombre()))
                .toList();
    }
}
