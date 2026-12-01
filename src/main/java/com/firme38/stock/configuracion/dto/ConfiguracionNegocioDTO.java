package com.firme38.stock.configuracion.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

public record ConfiguracionNegocioDTO(
        Integer idConfiguracion,

        @NotBlank(message = "El nombre comercial es obligatorio")
        @Size(max = 150, message = "El nombre comercial no puede superar 150 caracteres")
        String nombreComercial,

        @Size(max = 200, message = "La razón social no puede superar 200 caracteres")
        String razonSocial,

        @Size(max = 20, message = "El CUIT no puede superar 20 caracteres")
        String cuit,

        @Size(max = 250, message = "La dirección no puede superar 250 caracteres")
        String direccion,

        @Size(max = 50, message = "El teléfono no puede superar 50 caracteres")
        String telefono,

        @Email(message = "El email comercial no es válido")
        @Size(max = 150, message = "El email comercial no puede superar 150 caracteres")
        String emailComercial,

        @Size(max = 500, message = "La URL del logo no puede superar 500 caracteres")
        String logoUrl,

        @NotBlank(message = "La moneda es obligatoria")
        @Size(max = 10, message = "La moneda no puede superar 10 caracteres")
        String moneda,

        @NotBlank(message = "La zona horaria es obligatoria")
        @Size(max = 60, message = "La zona horaria no puede superar 60 caracteres")
        String zonaHoraria,

        @Min(value = 0, message = "El umbral de stock bajo debe ser mayor o igual a 0")
        Integer umbralStockBajo,

        @Size(max = 500, message = "El texto de comprobantes no puede superar 500 caracteres")
        String textoComprobantes,

        @Size(max = 1000, message = "Las preferencias de reportes no pueden superar 1000 caracteres")
        String preferenciasReportes,

        LocalDateTime fechaCreacion,
        LocalDateTime fechaModificacion,
        Integer usuarioModificacionId,
        String usuarioModificacionNombre
) {}
