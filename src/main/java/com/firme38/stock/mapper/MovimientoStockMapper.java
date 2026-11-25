package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.model.MovimientoStock;
import com.firme38.stock.model.VarianteProducto;
import org.springframework.stereotype.Component;

@Component
public class MovimientoStockMapper {

    public MovimientoStockResponse toResponse(
            MovimientoStock movimiento) {

        VarianteProducto variante = movimiento.getVarianteProducto();

        return new MovimientoStockResponse(
                movimiento.getId(),
                variante.getId(),
                variante.getProducto().getNombre(),
                variante.getTalle().getDescripcion(),
                movimiento.getTipo(),
                movimiento.getCantidad(),
                movimiento.getObservacion(),
                movimiento.getFecha()
        );
    }
}