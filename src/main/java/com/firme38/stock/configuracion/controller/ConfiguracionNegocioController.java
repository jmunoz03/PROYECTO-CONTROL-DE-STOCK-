package com.firme38.stock.configuracion.controller;

import com.firme38.stock.configuracion.dto.ConfiguracionNegocioDTO;
import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/configuracion")
public class ConfiguracionNegocioController {

    private final ConfiguracionNegocioService service;

    public ConfiguracionNegocioController(ConfiguracionNegocioService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ConfiguracionNegocioDTO obtener() {
        return service.obtenerActual();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ConfiguracionNegocioDTO guardar(@Valid @RequestBody ConfiguracionNegocioDTO dto, Authentication authentication) {
        Integer userId = extraerUserId(authentication);
        return service.guardar(dto, userId);
    }

    private Integer extraerUserId(Authentication authentication) {
        if (authentication == null) return null;
        Object principal = authentication.getPrincipal();
        if (principal instanceof UserPrincipal up) return up.getId();
        return null;
    }
}
