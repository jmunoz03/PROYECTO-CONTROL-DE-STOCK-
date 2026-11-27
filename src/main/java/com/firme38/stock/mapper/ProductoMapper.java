package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.ProductoResponse;
import com.firme38.stock.model.Producto;
import org.springframework.stereotype.Component;

@Component
public class ProductoMapper {

    public ProductoResponse toResponse(Producto producto) {

        return new ProductoResponse(
                producto.getId(),
                producto.getNombre(),
                producto.getDescripcion(),
                producto.getPrecioBase(),
                producto.getCategoria().getId(),
                producto.getCategoria().getNombre(),
                producto.getMarca() != null
                        ? producto.getMarca().getId()
                        : null,
                producto.getMarca() != null
                        ? producto.getMarca().getNombre()
                        : null,
                producto.getActivo()
        );
    }
}
