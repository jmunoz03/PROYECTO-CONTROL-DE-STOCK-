package com.firme38.stock.controller;

import com.firme38.stock.dto.response.ColorResponse;
import com.firme38.stock.repository.ColorRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/colores")
public class ColorController {

    private final ColorRepository colorRepository;

    public ColorController(ColorRepository colorRepository) {
        this.colorRepository = colorRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<ColorResponse> listar() {
        return colorRepository.findAll().stream()
                .map(c -> new ColorResponse(c.getId(), c.getNombre()))
                .toList();
    }
}
