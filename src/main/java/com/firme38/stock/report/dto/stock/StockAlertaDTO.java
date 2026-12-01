package com.firme38.stock.report.dto.stock;

import java.time.LocalDateTime;

public record StockAlertaDTO(
        Integer idAlerta,
        Integer varianteId,
        String productoNombre,
        String sku,
        Integer stockActual,
        Integer stockMinimo,
        LocalDateTime fecha,
        Integer atendida,
        String tipo  // HISTORICA / ACTUAL
) {}
