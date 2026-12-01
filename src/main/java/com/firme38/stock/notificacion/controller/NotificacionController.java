package com.firme38.stock.notificacion.controller;

import com.firme38.stock.notificacion.dto.NotificacionDTO;
import com.firme38.stock.notificacion.dto.NotificacionResumenDTO;
import com.firme38.stock.notificacion.service.NotificacionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionService notificacionService;

    public NotificacionController(NotificacionService notificacionService) {
        this.notificacionService = notificacionService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<List<NotificacionDTO>> listar(@RequestParam(required = false) Integer limite) {
        return ResponseEntity.ok(notificacionService.listar(limite));
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','ENCARGADOSTOCK','CONSULTA')")
    public ResponseEntity<NotificacionResumenDTO> resumen() {
        return ResponseEntity.ok(notificacionService.resumen());
    }
}
