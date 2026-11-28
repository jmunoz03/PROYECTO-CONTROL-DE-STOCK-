package com.firme38.stock.dto.request;
import jakarta.validation.constraints.*; import lombok.*;
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProveedorEstadoRequest {
    @NotNull(message = "El estado activo es obligatorio")
    @Min(value=0, message="El estado debe ser 0 o 1") @Max(value=1, message="El estado debe ser 0 o 1")
    private Integer activo;
}
