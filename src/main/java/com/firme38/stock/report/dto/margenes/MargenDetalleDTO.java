package com.firme38.stock.report.dto.margenes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MargenDetalleDTO(
        Integer ventaId,
        LocalDateTime fecha,
        String cliente,
        String vendedor,
        BigDecimal ingresoNeto,
        BigDecimal costoEstimado,
        BigDecimal margenBrutoEstimado,
        BigDecimal margenPorcentual,
        boolean tieneCostoReferencia
) {}
