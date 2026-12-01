package com.firme38.stock.busqueda.dto;

public record BusquedaGlobalItemDTO(
        String tipo,
        Integer id,
        String titulo,
        String subtitulo,
        String ruta,
        String estado
) {
}
