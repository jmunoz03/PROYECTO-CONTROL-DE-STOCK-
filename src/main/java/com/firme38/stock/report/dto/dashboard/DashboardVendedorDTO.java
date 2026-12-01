package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;

public record DashboardVendedorDTO(Integer usuarioId, String vendedor, long cantidad, BigDecimal total) {}
