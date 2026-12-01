package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;

public record VentaReporteMedioPagoDTO(String medioPago, long cantidad, BigDecimal total) {}
