package com.firme38.stock.dto.response;

public record VarianteProductoResponse(
        Long id,
        Long productoId,
        String productoNombre,
        String talle,
        Integer stockActual,
        Integer stockMinimo,
        Boolean activo
) {
}