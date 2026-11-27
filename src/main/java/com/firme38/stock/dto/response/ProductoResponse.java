package com.firme38.stock.dto.response;

import java.math.BigDecimal;

public record ProductoResponse(
        Integer id,
        String nombre,
        String descripcion,
        BigDecimal precioBase,
        Integer categoriaId,
        String categoriaNombre,
        Integer marcaId,
        String marcaNombre,
        Integer activo
) {}