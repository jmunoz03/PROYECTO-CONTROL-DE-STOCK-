package com.firme38.stock.report.dto.stock;

public record StockReporteResumenDTO(
        long stockTotal,
        long variantesConStock,
        long variantesSinStock,
        long variantesStockBajo,
        long variantesStockCritico
) {}
