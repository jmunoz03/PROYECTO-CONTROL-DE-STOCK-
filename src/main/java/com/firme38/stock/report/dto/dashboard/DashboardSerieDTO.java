package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DashboardSerieDTO(LocalDate fecha, BigDecimal total, long cantidad) {}
