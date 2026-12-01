package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VentaReporteDiaDTO(LocalDate fecha, long cantidad, BigDecimal total) {}
