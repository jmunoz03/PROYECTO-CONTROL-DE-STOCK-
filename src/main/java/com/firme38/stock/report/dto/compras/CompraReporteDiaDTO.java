package com.firme38.stock.report.dto.compras;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CompraReporteDiaDTO(LocalDate fecha, long cantidad, BigDecimal total) {}
