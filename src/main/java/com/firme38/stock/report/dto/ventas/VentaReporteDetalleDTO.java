package com.firme38.stock.report.dto.ventas;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VentaReporteDetalleDTO(
        Integer idVenta,
        LocalDateTime fecha,
        String estado,
        Integer clienteId,
        String clienteNombre,
        Integer usuarioId,
        String vendedor,
        String medioPago,
        BigDecimal total,
        long cantidadItems
) {}
