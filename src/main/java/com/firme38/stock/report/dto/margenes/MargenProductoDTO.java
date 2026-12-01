package com.firme38.stock.report.dto.margenes;

import java.math.BigDecimal;

public record MargenProductoDTO(
        Integer productoId,
        String productoNombre,
        Integer varianteId,
        String sku,
        String categoria,
        String marca,
        long unidadesVendidas,
        BigDecimal ingresoNeto,
        BigDecimal costoEstimado,
        BigDecimal margenBrutoEstimado,
        BigDecimal margenPorcentual,
        boolean tieneCostoReferencia
) {}
