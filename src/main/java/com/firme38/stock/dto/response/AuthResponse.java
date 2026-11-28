package com.firme38.stock.dto.response;
public record AuthResponse(
    String token,
    String tipo,
    Integer id,
    String nombreUsuario,
    String nombre,
    String apellido,
    String email,
    String rol,
    Integer idRol
) {}
