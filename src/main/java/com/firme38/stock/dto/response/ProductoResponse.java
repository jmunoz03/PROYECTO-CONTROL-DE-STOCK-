package com.firme38.stock.dto.response;

public record ProductoResponse(
        Long id,
        String nombre,
        String descripcion,
        Long categoriaId,
        String categoriaNombre,
        Long marcaId,
        String marcaNombre,
        Boolean activo
) {
}