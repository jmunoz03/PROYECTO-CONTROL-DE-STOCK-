package com.firme38.stock.notificacion.dto;

public record NotificacionResumenDTO(
        int pendientes,
        int stockBajo,
        int sinStock,
        int criticasInventario,
        int comprasPendientes
) {
}
