package com.firme38.stock.report.dto.stock;

import java.math.BigDecimal;

public record StockReporteDetalleDTO(
        Integer varianteId,
        Integer productoId,
        String productoNombre,
        String sku,
        String categoria,
        String marca,
        String segmento,
        String talle,
        String color,
        BigDecimal precioVenta,
        Integer stockActual,
        Integer stockMinimo,
        String estadoStock
) {}
