package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.model.MovimientoStock;
import org.springframework.stereotype.Component;

@Component
public class MovimientoStockMapper {

    public MovimientoStockResponse toResponse(
            MovimientoStock movimiento) {

        return new MovimientoStockResponse(
                movimiento.getId(),
                movimiento.getVarianteProducto().getId(),
                movimiento.getVarianteProducto()
                        .getProducto()
                        .getNombre(),
                movimiento.getVarianteProducto().getTalle(),
                movimiento.getTipo(),
                movimiento.getCantidad(),
                movimiento.getObservacion(),
                movimiento.getFecha()
        );
    }
}