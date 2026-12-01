package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;

public record VentaReporteProductoDTO(
        Integer productoId,
        String productoNombre,
        Integer varianteId,
        String sku,
        String talle,
        String color,
        String segmento,
        String categoria,
        String marca,
        long unidadesVendidas,
        BigDecimal importeVendido
) {}
