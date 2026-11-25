package com.firme38.stock.dto.response;

import java.math.BigDecimal;

public record DetalleCompraResponse(
        Integer nroLinea,
        Integer varianteId,
        Integer cantidad,
        BigDecimal costoUnitario
) {
}
