package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;

public record DashboardMedioPagoDTO(String medioPago, long cantidad, BigDecimal total) {}
