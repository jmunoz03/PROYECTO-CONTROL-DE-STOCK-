package com.firme38.stock.report.dto.compras;

import java.math.BigDecimal;

public record CompraReporteProveedorDTO(Integer proveedorId, String proveedor, long cantidad, BigDecimal total) {}
