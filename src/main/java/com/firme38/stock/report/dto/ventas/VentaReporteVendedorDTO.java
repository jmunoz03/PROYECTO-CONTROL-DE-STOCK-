package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;

public record VentaReporteVendedorDTO(Integer usuarioId, String vendedor, long cantidad, BigDecimal total) {}
