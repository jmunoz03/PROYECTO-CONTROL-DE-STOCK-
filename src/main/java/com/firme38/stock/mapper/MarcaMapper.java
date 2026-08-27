package com.firme38.stock.mapper;

import com.firme38.stock.dto.request.MarcaRequest;
import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.model.Marca;
import org.springframework.stereotype.Component;

@Component
public class MarcaMapper {

    public Marca toEntity(MarcaRequest request) {
        return Marca.builder()
                .nombre(request.nombre())
                .descripcion(request.descripcion())
                .activo(request.activo() != null ? request.activo() : true)
                .build();
    }

    public MarcaResponse toResponse(Marca marca) {
        return new MarcaResponse(
                marca.getId(),
                marca.getNombre(),
                marca.getDescripcion(),
                marca.getActivo()
        );
    }
}