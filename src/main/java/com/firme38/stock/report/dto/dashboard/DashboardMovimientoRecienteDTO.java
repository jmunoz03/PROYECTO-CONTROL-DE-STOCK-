package com.firme38.stock.report.dto.dashboard;

import java.time.LocalDateTime;

public record DashboardMovimientoRecienteDTO(Integer id, LocalDateTime fecha, String producto, String sku, String tipo, Integer cantidad, String usuario) {}
