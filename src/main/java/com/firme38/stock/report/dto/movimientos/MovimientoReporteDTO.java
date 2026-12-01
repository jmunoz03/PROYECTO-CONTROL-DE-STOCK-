package com.firme38.stock.report.dto.movimientos;

import java.time.LocalDateTime;

public record MovimientoReporteDTO(
        Integer idMovimiento,
        LocalDateTime fecha,
        String tipoMovimiento,
        Integer cantidad,
        Integer varianteId,
        Integer productoId,
        String productoNombre,
        String sku,
        String talle,
        String color,
        String segmento,
        Integer usuarioId,
        String usuarioNombre,
        Integer idCompra,
        Integer idVenta,
        String observacion
) {}
