package com.firme38.stock.report.dto.compras;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CompraReporteDetalleDTO(
        Integer idCompra,
        LocalDateTime fecha,
        String estado,
        Integer proveedorId,
        String proveedorNombre,
        Integer usuarioId,
        String usuarioNombre,
        String nroComprobante,
        BigDecimal total,
        long cantidadItems
) {}
