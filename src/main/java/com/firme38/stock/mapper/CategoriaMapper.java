package com.firme38.stock.mapper;

import com.firme38.stock.dto.request.CategoriaRequest;
import com.firme38.stock.dto.response.CategoriaResponse;
import com.firme38.stock.model.Categoria;
import org.springframework.stereotype.Component;

@Component
public class CategoriaMapper {

    public Categoria toEntity(CategoriaRequest request) {
        return Categoria.builder()
                .nombre(request.getNombre())
                .descripcion(request.getDescripcion())
                .activo(1)
                .build();
    }

    public CategoriaResponse toResponse(Categoria categoria) {
        return toResponse(categoria, null);
    }

    public CategoriaResponse toResponse(Categoria categoria, Long cantidadProductos) {
        return CategoriaResponse.builder()
                .id(categoria.getId())
                .nombre(categoria.getNombre())
                .descripcion(categoria.getDescripcion())
                .activo(categoria.getActivo())
                .cantidadProductos(cantidadProductos)
                .build();
    }
}