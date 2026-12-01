package com.firme38.stock.caja.dto;

import java.math.BigDecimal;

/**
 * Fila cruda leída de Compra, agrupada por estado.
 */
public record CajaCompraAgrupadaDTO(
        String estado,
        long cantidad,
        BigDecimal importe
) {
}
