package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DashboardVentaRecienteDTO(Integer id, LocalDateTime fecha, String cliente, String vendedor, BigDecimal total, String estado) {}
