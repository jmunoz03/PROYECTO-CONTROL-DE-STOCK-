package com.firme38.stock.report.dto.margenes;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MargenResumenDTO(
        LocalDate desde,
        LocalDate hasta,
        BigDecimal ingresoNeto,
        BigDecimal costoEstimado,
        BigDecimal margenBrutoEstimado,
        BigDecimal margenPorcentual,
        long ventasConCosto,
        long ventasSinCostoReferencia,
        BigDecimal importeSinCostoReferencia,
        String advertencia
) {
    public static final String ADVERTENCIA = "MARGEN ESTIMADO — CALCULADO CON EL ÚLTIMO COSTO RECIBIDO";
}
