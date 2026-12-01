package com.firme38.stock.caja.dto;

import java.math.BigDecimal;

/**
 * Efectivo teórico declarado: únicamente ventas CONFIRMADAS con medio declarado EFECTIVO.
 * Nunca debe interpretarse como efectivo real, dinero contado o saldo disponible.
 */
public record CajaEfectivoTeoricoDTO(
        String nombre,
        String medioPago,
        long cantidadVentasConfirmadas,
        BigDecimal importe,
        String aclaracion
) {
}
