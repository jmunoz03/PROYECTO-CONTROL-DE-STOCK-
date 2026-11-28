package com.firme38.stock.dto.response;

public record ClienteResponse(
        Integer id,
        String nombre,
        String apellido,
        String dni,
        String email,
        String telefono,
        String direccion,
        Integer activo
) {
}