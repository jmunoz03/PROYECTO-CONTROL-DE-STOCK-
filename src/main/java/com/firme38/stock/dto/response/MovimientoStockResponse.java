package com.firme38.stock.dto.response;

import com.firme38.stock.model.enums.TipoMovimiento;

import java.time.LocalDateTime;

public record MovimientoStockResponse(
        Integer id,
        Integer varianteProductoId,
        String productoNombre,
        String talle,
        TipoMovimiento tipo,
        Integer cantidad,
        String observacion,
        LocalDateTime fecha
) {
}