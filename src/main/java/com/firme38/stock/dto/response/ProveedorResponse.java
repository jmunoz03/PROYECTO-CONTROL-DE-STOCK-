package com.firme38.stock.dto.response;

public record ProveedorResponse(
        Integer id,
        String razonSocial,
        String cuit,
        String telefono,
        String email,
        String direccion,
        Integer activo,
        Long cantidadCompras
) {
}
