package com.firme38.stock.dto.response;

public record MarcaResponse(
        Integer id,
        String nombre,
        Integer activo,
        Long cantidadProductos
) {
}