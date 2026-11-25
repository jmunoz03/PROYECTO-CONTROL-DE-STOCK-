package com.firme38.stock.dto.request;

import java.math.BigDecimal;

public record DetalleCompraRequest(
        Integer varianteId,
        Integer cantidad,
        BigDecimal costoUnitario
) {
}
