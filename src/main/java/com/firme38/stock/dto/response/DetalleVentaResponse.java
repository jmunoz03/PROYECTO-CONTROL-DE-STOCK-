package com.firme38.stock.dto.response;

import java.math.BigDecimal;

public record DetalleVentaResponse(
        Integer nroLinea,
        Integer varianteId,
        String productoNombre,
        String sku,
        String talle,
        String color,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal descuento
) {
}