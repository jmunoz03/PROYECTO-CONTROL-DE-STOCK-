
package com.firme38.stock.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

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

        @NotNull(message = "El SKU es obligatorio")
        String sku,

        @NotNull(message = "El precio de venta es obligatorio")
        @Min(value = 0, message = "El precio no puede ser negativo")
        BigDecimal precioVenta,

        @Min(value = 0, message = "El stock no puede ser negativo")
        Integer stockActual,

        @Min(value = 0, message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo

) {
}
