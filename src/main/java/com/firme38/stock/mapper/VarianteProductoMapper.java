package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.VarianteProductoResponse;
import com.firme38.stock.model.VarianteProducto;
import org.springframework.stereotype.Component;

@Component
public class piVarianteProductoMapper {

    public VarianteProductoResponse toResponse(
            VarianteProducto variante) {

        return new VarianteProductoResponse(
                variante.getId(),
                variante.getProducto().getId(),
                variante.getProducto().getNombre(),
                variante.getTalle(),
                variante.getStockActual(),
                variante.getStockMinimo(),
                variante.getActivo()
        );
    }
}