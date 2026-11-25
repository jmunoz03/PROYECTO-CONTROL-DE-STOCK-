
package com.firme38.stock.dto.request;

public record AjusteStockRequest(
        Integer varianteId,
        Integer nuevaCantidad,
        Integer usuarioId,
        String observacion
) {
}
