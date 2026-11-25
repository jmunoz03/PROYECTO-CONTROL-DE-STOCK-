package com.firme38.stock.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record CompraResponse(
        Integer id,
        Integer proveedorId,
        Integer usuarioId,
        LocalDateTime fecha,
        String nroComprobante,
        BigDecimal total,
        String estado,
        List<DetalleCompraResponse> detalles
) {
}
