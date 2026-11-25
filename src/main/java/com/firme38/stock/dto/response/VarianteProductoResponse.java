
package com.firme38.stock.dto.response;

import java.math.BigDecimal;

public record VarianteProductoResponse(
        Integer id,
        Integer productoId,
        String productoNombre,
        Integer segmentoId,
        String segmentoNombre,
        Integer talleId,
        String talleDescripcion,
        Integer colorId,
        String colorNombre,
        String sku,
        BigDecimal precioVenta,
        Integer stockActual,
        Integer stockMinimo
) {
}
