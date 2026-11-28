package com.firme38.stock.service;

import com.firme38.stock.dto.request.CambiarContrasenaRequest;
import com.firme38.stock.dto.request.LoginRequest;
import com.firme38.stock.dto.response.AuthResponse;
import com.firme38.stock.security.AuthUserService;
import com.firme38.stock.security.JwtService;
import com.firme38.stock.security.UserPrincipal;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.CallableStatement;
import java.util.HexFormat;

@Service
public class AuthService {

    private static final String SP_CAMBIAR_CONTRASENA = "{CALL dbo.SP_CambiarContrasenaUsuario(?, ?)}";
    private final AuthUserService authUserService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    public AuthService(AuthUserService authUserService, JwtService jwtService,
                       PasswordEncoder passwordEncoder, JdbcTemplate jdbcTemplate) {
        this.authUserService = authUserService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
    }

    public AuthResponse login(LoginRequest request) {
        String username = request.username() == null ? "" : request.username().trim();
        String password = request.password() == null ? "" : request.password();
        if (username.isEmpty() || password.isEmpty()) {
            throw new CredencialesInvalidasException("Credenciales inválidas.");
        }
        UserPrincipal user = authUserService.loadPrincipalByUsername(username);
        if (user == null || !user.isActivo()) {
            throw new CredencialesInvalidasException("Credenciales inválidas.");
        }
        if (!verificarPassword(password, user.getPassword())) {
            throw new CredencialesInvalidasException("Credenciales inválidas.");
        }
        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRol(), user.getIdRol());
        return toAuthResponse(token, user);
    }

    public void logout(String bearerToken) {
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            jwtService.blacklist(bearerToken.substring(7));
        }
    }

    public AuthResponse me(UserPrincipal user) {
        // emitir token no es necesario; devolvemos datos de sesión actuales
        return new AuthResponse(null, "Bearer", user.getId(), user.getUsername(), user.getNombre(),
                user.getApellido(), user.getEmail(), user.getRol(), user.getIdRol());
    }

    @Transactional
    public void cambiarContrasenaPropia(UserPrincipal user, CambiarContrasenaRequest request) {
        if (request == null) throw new IllegalArgumentException("Solicitud inválida.");
        String actual = request.contrasenaActual() == null ? "" : request.contrasenaActual();
        String nueva = request.nuevaContrasena() == null ? "" : request.nuevaContrasena();
        if (actual.isBlank() || nueva.isBlank()) throw new IllegalArgumentException("Las contraseñas son obligatorias.");
        if (nueva.length() < 8 || nueva.length() > 72) throw new IllegalArgumentException("La nueva contraseña debe tener entre 8 y 72 caracteres.");
        UserPrincipal actualDb = authUserService.loadPrincipalById(user.getId());
        if (actualDb == null || !actualDb.isActivo()) throw new CredencialesInvalidasException("Credenciales inválidas.");
        if (!verificarPassword(actual, actualDb.getPassword())) throw new IllegalArgumentException("La contraseña actual es incorrecta.");
        String hash = passwordEncoder.encode(nueva);
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (CallableStatement cs = con.prepareCall(SP_CAMBIAR_CONTRASENA)) {
                cs.setInt(1, user.getId());
                cs.setString(2, hash);
                cs.execute();
                return null;
            }
        });
    }

    private boolean verificarPassword(String raw, String storedHash) {
        if (storedHash == null || storedHash.isBlank()) return false;
        String s = storedHash.trim();
        if (s.startsWith("$2a$") || s.startsWith("$2b$") || s.startsWith("$2y$")) {
            try { return passwordEncoder.matches(raw, s); } catch (Exception e) { return false; }
        }
        // Legacy SHA-256 hex
        if (s.matches("(?i)^[0-9a-f]{64}$")) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
                String hex = HexFormat.of().withUpperCase().formatHex(digest);
                return hex.equalsIgnoreCase(s);
            } catch (Exception e) { return false; }
        }
        return false;
    }

    private AuthResponse toAuthResponse(String token, UserPrincipal user) {
        return new AuthResponse(token, "Bearer", user.getId(), user.getUsername(), user.getNombre(),
                user.getApellido(), user.getEmail(), user.getRol(), user.getIdRol());
    }

    public static class CredencialesInvalidasException extends RuntimeException {
        public CredencialesInvalidasException(String message) { super(message); }
    }
}
