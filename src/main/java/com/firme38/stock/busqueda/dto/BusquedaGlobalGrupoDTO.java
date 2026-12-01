package com.firme38.stock.busqueda.dto;

import java.util.List;

public record BusquedaGlobalGrupoDTO(
        String tipo,
        String label,
        int total,
        List<BusquedaGlobalItemDTO> items
) {
}
