package com.firme38.stock.report.dto.compras;

import java.math.BigDecimal;

public record CompraReporteProductoDTO(
        Integer productoId,
        String productoNombre,
        Integer varianteId,
        String sku,
        String talle,
        String color,
        String segmento,
        String categoria,
        String marca,
        long unidadesCompradas,
        BigDecimal costoTotal,
        BigDecimal costoPromedio
) {}
