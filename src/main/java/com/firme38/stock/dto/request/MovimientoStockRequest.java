
package com.firme38.stock.dto.request;

import com.firme38.stock.model.enums.TipoMovimiento;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MovimientoStockRequest(

        @NotNull(message = "La variante de producto es obligatoria")
        Integer varianteProductoId,

        @NotNull(message = "El tipo de movimiento es obligatorio")
        TipoMovimiento tipo,

        @NotNull(message = "La cantidad es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser mayor a cero")
        Integer cantidad,

        @Size(max = 255, message = "La observación no puede superar los 255 caracteres")
        String observacion

) {
}
