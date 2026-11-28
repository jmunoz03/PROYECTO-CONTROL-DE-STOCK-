package com.firme38.stock.controller;

import com.firme38.stock.dto.response.TalleResponse;
import com.firme38.stock.repository.TalleRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/talles")
public class TalleController {

    private final TalleRepository talleRepository;

    public TalleController(TalleRepository talleRepository) {
        this.talleRepository = talleRepository;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public List<TalleResponse> listar() {
        return talleRepository.findAll().stream()
                .map(t -> new TalleResponse(t.getId(), t.getDescripcion()))
                .toList();
    }
}
