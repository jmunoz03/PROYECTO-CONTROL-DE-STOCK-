package com.firme38.stock.caja.dto;

import java.math.BigDecimal;

/**
 * Ventas agrupadas por medio de pago declarado en la venta.
 * El medio declarado no prueba que exista un cobro real.
 */
public record CajaMedioPagoDTO(
        String medioPago,
        long confirmadasCantidad,
        BigDecimal confirmadasImporte,
        long anuladasCantidad,
        BigDecimal anuladasImporte
) {
}
