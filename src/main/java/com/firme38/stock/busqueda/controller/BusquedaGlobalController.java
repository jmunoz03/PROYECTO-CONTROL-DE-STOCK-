package com.firme38.stock.busqueda.controller;

import com.firme38.stock.busqueda.dto.BusquedaGlobalResponseDTO;
import com.firme38.stock.busqueda.service.BusquedaGlobalService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/busqueda")
public class BusquedaGlobalController {

    private final BusquedaGlobalService busquedaGlobalService;

    public BusquedaGlobalController(BusquedaGlobalService busquedaGlobalService) {
        this.busquedaGlobalService = busquedaGlobalService;
    }

    @GetMapping("/global")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<BusquedaGlobalResponseDTO> buscar(
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "limitePorGrupo", required = false) Integer limitePorGrupo
    ) {
        return ResponseEntity.ok(busquedaGlobalService.buscar(q, limitePorGrupo));
    }
}
