package com.firme38.stock.caja.dto;

import java.math.BigDecimal;

/**
 * Fila cruda leída de Venta, agrupada por medio declarado y estado.
 */
public record CajaVentaAgrupadaDTO(
        String medioPago,
        String estado,
        long cantidad,
        BigDecimal importe
) {
}
