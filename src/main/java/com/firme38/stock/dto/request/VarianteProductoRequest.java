
package com.firme38.stock.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record VarianteProductoRequest(

        @NotNull(message = "El producto es obligatorio")
        Integer productoId,

        @NotNull(message = "El segmento es obligatorio")
        Integer segmentoId,

        @NotNull(message = "El talle es obligatorio")
        Integer talleId,

        @NotNull(message = "El color es obligatorio")
        Integer colorId,

        @NotBlank(message = "El SKU es obligatorio")
        @Size(max = 30, message = "El SKU no puede superar los 30 caracteres")
        String sku,

        @NotNull(message = "El precio de venta es obligatorio")
        @DecimalMin(value = "0.00", inclusive = true, message = "El precio de venta debe ser mayor o igual a 0")
        @Digits(integer = 10, fraction = 2, message = "El precio de venta debe tener hasta 10 enteros y 2 decimales")
        BigDecimal precioVenta,

        @NotNull(message = "El stock mínimo es obligatorio")
        @Min(value = 0, message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo

) {
}
