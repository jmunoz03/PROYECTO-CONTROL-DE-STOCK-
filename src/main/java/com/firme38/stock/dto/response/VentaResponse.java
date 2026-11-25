package com.firme38.stock.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record VentaResponse(
        Integer id,
        LocalDateTime fecha,
        Integer clienteId,
        String clienteNombre,
        Integer usuarioId,
        String usuarioNombre,
        String medioPago,
        BigDecimal total,
        String estado,
        List<DetalleVentaResponse> detalles
) {
}