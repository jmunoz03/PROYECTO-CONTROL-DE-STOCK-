package com.firme38.stock.dto.response;

public record MarcaResponse(
        Long id,
        String nombre,
        String descripcion,
        Boolean activo
) {
}