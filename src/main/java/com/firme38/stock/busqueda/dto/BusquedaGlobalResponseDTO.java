package com.firme38.stock.busqueda.dto;

import java.util.List;

public record BusquedaGlobalResponseDTO(
        String query,
        List<BusquedaGlobalGrupoDTO> grupos
) {
}
