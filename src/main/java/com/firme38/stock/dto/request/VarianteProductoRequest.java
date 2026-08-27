package com.firme38.stock.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VarianteProductoRequest(

        @NotNull(message = "El producto es obligatorio")
        Long productoId,

        @NotBlank(message = "El talle es obligatorio")
        @Size(max = 50, message = "El talle no puede superar los 50 caracteres")
        String talle,

        @Size(max = 50, message = "El color no puede superar los 50 caracteres")
        String color,

        @Min(value = 0, message = "El stock no puede ser negativo")
        Integer stockActual,

        @Min(value = 0, message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo,

        Boolean activo
) {
}