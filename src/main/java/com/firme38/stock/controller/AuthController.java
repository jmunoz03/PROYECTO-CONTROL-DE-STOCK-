package com.firme38.stock.controller;

import com.firme38.stock.dto.request.CambiarContrasenaRequest;
import com.firme38.stock.dto.request.LoginRequest;
import com.firme38.stock.dto.response.AuthResponse;
import com.firme38.stock.security.UserPrincipal;
import com.firme38.stock.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(authorization);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<AuthResponse> me(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(authService.me(user));
    }

    @PostMapping("/cambiar-contrasena")
    public ResponseEntity<Void> cambiarContrasena(@AuthenticationPrincipal UserPrincipal user,
                                                  @Valid @RequestBody CambiarContrasenaRequest request) {
        authService.cambiarContrasenaPropia(user, request);
        return ResponseEntity.noContent().build();
    }
}
