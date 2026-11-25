package com.firme38.stock.mapper;

import com.firme38.stock.dto.response.ProveedorResponse;
import com.firme38.stock.model.Proveedor;
import org.springframework.stereotype.Component;

@Component
public class ProveedorMapper {

    public ProveedorResponse toResponse(Proveedor proveedor) {
        return new ProveedorResponse(
                proveedor.getId(),
                proveedor.getRazonSocial(),
                proveedor.getCuit(),
                proveedor.getTelefono(),
                proveedor.getEmail(),
                proveedor.getDireccion()
        );
    }
}
