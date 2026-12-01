package com.firme38.stock.caja.dto;

import java.math.BigDecimal;

/**
 * Resumen del período para el diagnóstico de caja.
 * Solo lectura: no representa saldos reales ni movimientos de caja.
 */
public record CajaResumenPeriodoDTO(
        long cantidadVentasConfirmadas,
        BigDecimal importeVentasConfirmadas,
        long cantidadVentasAnuladas,
        BigDecimal importeVentasAnuladas,
        long comprasRecibidas,
        BigDecimal importeComprasRecibidas,
        long comprasPendientes,
        BigDecimal importeComprasPendientes,
        long comprasAnuladas,
        BigDecimal importeComprasAnuladas
) {
}
