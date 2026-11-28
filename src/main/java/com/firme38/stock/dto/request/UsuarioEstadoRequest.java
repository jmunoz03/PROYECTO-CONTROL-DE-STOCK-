package com.firme38.stock.dto.request;
import jakarta.validation.constraints.*;
public record UsuarioEstadoRequest(
    @NotNull(message="El estado es obligatorio") @Min(0) @Max(1) Integer activo
) {}
