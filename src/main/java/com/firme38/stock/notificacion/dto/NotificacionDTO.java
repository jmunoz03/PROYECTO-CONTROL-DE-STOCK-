package com.firme38.stock.notificacion.dto;

import java.time.LocalDateTime;

public record NotificacionDTO(
        String clave,
        String tipo,
        String prioridad,
        String titulo,
        String descripcion,
        LocalDateTime fecha,
        String ruta,
        Integer referenciaId
) {
}
