package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;

public record DashboardTopProductoDTO(String producto, String sku, long unidades, BigDecimal importe) {}
