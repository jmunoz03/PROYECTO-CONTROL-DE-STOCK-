package com.firme38.stock.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductoRequest(

        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
        String nombre,

        @Size(max = 500, message = "La descripción no puede superar los 500 caracteres")
        String descripcion,

        @NotNull(message = "La categoría es obligatoria")
        Integer categoriaId,

        @NotNull(message = "La marca es obligatoria")
        Integer marcaId,

        @NotNull(message = "El precio base es obligatorio")
        @DecimalMin(value = "0.00", inclusive = true, message = "El precio base debe ser mayor o igual a 0")
        @Digits(integer = 10, fraction = 2, message = "El precio base debe tener hasta 10 enteros y 2 decimales")
        BigDecimal precioBase,

        Boolean activo
) {
}