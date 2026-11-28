package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.model.Marca;
import org.springframework.stereotype.Component;

@Component
public class MarcaMapper {
    public MarcaResponse toResponse(Marca marca) {
        return new MarcaResponse(marca.getId(), marca.getNombre(), marca.getActivo(), null);
    }
    public MarcaResponse toResponse(Marca marca, Long cantidadProductos) {
        return new MarcaResponse(marca.getId(), marca.getNombre(), marca.getActivo(), cantidadProductos);
    }
}