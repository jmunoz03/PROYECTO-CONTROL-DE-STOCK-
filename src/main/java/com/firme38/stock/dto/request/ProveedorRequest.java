package com.firme38.stock.dto.request;
import jakarta.validation.constraints.*; import lombok.*;
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProveedorRequest {
    @NotBlank(message="La razón social es obligatoria") @Size(max=100, message="La razón social no puede superar los 100 caracteres") private String razonSocial;
    @NotBlank(message="El CUIT es obligatorio") @Size(max=13, message="El CUIT no puede superar los 13 caracteres") private String cuit;
    @Size(max=20, message="El teléfono no puede superar los 20 caracteres") private String telefono;
    @Size(max=100, message="El email no puede superar los 100 caracteres") private String email;
    @Size(max=150, message="La dirección no puede superar los 150 caracteres") private String direccion;
}
