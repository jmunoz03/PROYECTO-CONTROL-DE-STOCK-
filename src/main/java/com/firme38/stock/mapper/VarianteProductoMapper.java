
package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.VarianteProductoResponse;
import com.firme38.stock.model.VarianteProducto;
import org.springframework.stereotype.Component;

@Component
public class VarianteProductoMapper {

    public VarianteProductoResponse toResponse(
            VarianteProducto variante) {

        return new VarianteProductoResponse(
                variante.getId(),
                variante.getProducto().getId(),
                variante.getProducto().getNombre(),
                variante.getSegmento().getId(),
                variante.getSegmento().getNombre(),
                variante.getTalle().getId(),
                variante.getTalle().getDescripcion(),
                variante.getColor().getId(),
                variante.getColor().getNombre(),
                variante.getSku(),
                variante.getPrecioVenta(),
                variante.getStockActual(),
                variante.getStockMinimo()
        );
    }
}
