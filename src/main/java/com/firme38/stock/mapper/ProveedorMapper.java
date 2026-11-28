package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.ProveedorResponse;
import com.firme38.stock.model.Proveedor;
import org.springframework.stereotype.Component;

@Component
public class ProveedorMapper {
    public ProveedorResponse toResponse(Proveedor p) {
        return new ProveedorResponse(p.getId(), p.getRazonSocial(), p.getCuit(), p.getTelefono(), p.getEmail(), p.getDireccion(), p.getActivo(), null);
    }
}