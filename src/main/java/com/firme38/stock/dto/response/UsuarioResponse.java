package com.firme38.stock.dto.response;
public record UsuarioResponse(
        Integer id,
        String nombreUsuario,
        String nombre,
        String apellido,
        String email,
        String rol,
        Integer idRol,
        Integer activo
) {
}
