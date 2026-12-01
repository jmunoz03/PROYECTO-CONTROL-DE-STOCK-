package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VentaReporteResumenDTO(
        LocalDate desde,
        LocalDate hasta,
        BigDecimal totalVendido,
        long cantidadVentas,
        BigDecimal ticketPromedio,
        long cantidadAnuladas,
        BigDecimal totalAnulado,
        List<VentaReporteDiaDTO> porDia,
        List<VentaReporteMedioPagoDTO> porMedioPago,
        List<VentaReporteVendedorDTO> porVendedor
) {}
