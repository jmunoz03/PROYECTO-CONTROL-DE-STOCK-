package com.firme38.stock.dto.request;
import jakarta.validation.constraints.*; import lombok.*;
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ClienteRequest {
    @NotBlank(message = "El nombre es obligatorio") @Size(max=50, message="El nombre no puede superar los 50 caracteres") private String nombre;
    @NotBlank(message = "El apellido es obligatorio") @Size(max=50, message="El apellido no puede superar los 50 caracteres") private String apellido;
    @NotBlank(message = "El DNI es obligatorio") @Size(max=10, message="El DNI no puede superar los 10 caracteres") private String dni;
    @Size(max=100, message="El email no puede superar los 100 caracteres") private String email;
    @Size(max=20, message="El teléfono no puede superar los 20 caracteres") private String telefono;
    @Size(max=150, message="La dirección no puede superar los 150 caracteres") private String direccion;
}
