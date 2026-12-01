package com.firme38.stock.report.dto.dashboard;

public record DashboardAlertaStockDTO(Integer varianteId, String producto, String sku, Integer stockActual, Integer stockMinimo, String estado) {}
