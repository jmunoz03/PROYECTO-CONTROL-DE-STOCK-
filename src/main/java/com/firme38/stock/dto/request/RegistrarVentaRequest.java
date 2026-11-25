package com.firme38.stock.dto.request;

import java.math.BigDecimal;

public record RegistrarVentaRequest(
        Integer clienteId,
        Integer usuarioId,
        String medioPago,
        Integer varianteId,
        Integer cantidad,
        BigDecimal descuento
) {
}