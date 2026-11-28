package com.firme38.stock.dto.request;
import jakarta.validation.constraints.*;
public record UsuarioRequest(
    @NotBlank(message="El nombre de usuario es obligatorio") @Size(max=50) String nombreUsuario,
    @NotBlank(message="El email es obligatorio") @Email(message="El email no es válido") @Size(max=100) String email,
    @NotBlank(message="El nombre es obligatorio") @Size(max=50) String nombre,
    @NotBlank(message="El apellido es obligatorio") @Size(max=50) String apellido,
    @NotNull(message="El rol es obligatorio") Integer idRol,
    @Size(min=8, max=72, message="La contraseña debe tener entre 8 y 72 caracteres") String contrasena
) {}
