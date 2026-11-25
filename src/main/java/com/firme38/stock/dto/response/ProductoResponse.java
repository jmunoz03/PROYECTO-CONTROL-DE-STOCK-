package com.firme38.stock.dto.response;

public record ProductoResponse(
        Integer id,
        String nombre,
        String descripcion,
        Integer categoriaId,
        String categoriaNombre,
        Integer marcaId,
        String marcaNombre,
        Integer activo
) {}