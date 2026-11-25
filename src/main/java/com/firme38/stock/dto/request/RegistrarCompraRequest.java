package com.firme38.stock.dto.request;

import java.util.List;

public record RegistrarCompraRequest(
        Integer proveedorId,
        Integer usuarioId,
        String nroComprobante,
        List<DetalleCompraRequest> detalles
) {
}
