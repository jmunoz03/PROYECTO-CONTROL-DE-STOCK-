package com.firme38.stock.controller;

import com.firme38.stock.dto.request.ResetContrasenaRequest;
import com.firme38.stock.dto.request.UsuarioEstadoRequest;
import com.firme38.stock.dto.request.UsuarioRequest;
import com.firme38.stock.dto.response.RolResponse;
import com.firme38.stock.dto.response.UsuarioResponse;
import com.firme38.stock.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping
    public ResponseEntity<List<UsuarioResponse>> listar(@RequestParam(required = false) String q,
                                                        @RequestParam(required = false) Boolean soloActivos) {
        return ResponseEntity.ok(usuarioService.listar(q, soloActivos));
    }

    @GetMapping("/roles")
    public ResponseEntity<List<RolResponse>> roles() {
        return ResponseEntity.ok(usuarioService.listarRoles());
    }

    @GetMapping("/{id}")
    public ResponseEntity<UsuarioResponse> buscarPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(usuarioService.buscarPorId(id));
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> crear(@Valid @RequestBody UsuarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.crear(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UsuarioResponse> actualizar(@PathVariable Integer id, @Valid @RequestBody UsuarioRequest request) {
        return ResponseEntity.ok(usuarioService.actualizar(id, request));
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<UsuarioResponse> cambiarEstado(@PathVariable Integer id, @Valid @RequestBody UsuarioEstadoRequest request) {
        return ResponseEntity.ok(usuarioService.cambiarEstado(id, request));
    }

    @PatchMapping("/{id}/contrasena")
    public ResponseEntity<Void> resetContrasena(@PathVariable Integer id, @Valid @RequestBody ResetContrasenaRequest request) {
        usuarioService.resetContrasena(id, request);
        return ResponseEntity.noContent().build();
    }
}
