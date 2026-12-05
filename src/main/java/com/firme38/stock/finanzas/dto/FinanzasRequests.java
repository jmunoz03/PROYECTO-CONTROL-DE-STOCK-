package com.firme38.stock.finanzas.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Contratos de entrada de la Etapa 10.4.
 * El usuario operador se obtiene del JWT; nunca viaja en el cuerpo.
 */
public final class FinanzasRequests {

    private FinanzasRequests() {
    }

    public record CrearConciliacionRequest(
            @NotNull(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            @NotNull(message = "La fecha desde es obligatoria")
            LocalDate fechaDesde,
            @NotNull(message = "La fecha hasta es obligatoria")
            LocalDate fechaHasta,
            @NotNull(message = "El saldo inicial informado es obligatorio")
            BigDecimal saldoInicialInformado,
            @NotNull(message = "El saldo final informado es obligatorio")
            BigDecimal saldoFinalInformado,
            @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
            String observaciones,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record ConfirmarConciliacionRequest(
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record AsociarItemRequest(
            Long idMovimientoFinanciero,
            Long idExtractoMovimiento,
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo
    ) {
    }

    public record DesasociarItemRequest(
            @NotBlank(message = "El motivo de la desasociacion es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo
    ) {
    }

    public record RefrescarConciliacionRequest(
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record RevisarItemRequest(
            @NotBlank(message = "El motivo de revision es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo
    ) {
    }

    public record PreviewExtractoRequest(
            @NotNull(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            @NotBlank(message = "El nombre del archivo es obligatorio")
            @Size(max = 200, message = "El nombre del archivo no puede superar 200 caracteres")
            String nombreArchivo,
            @NotBlank(message = "El contenido del archivo es obligatorio")
            @Size(max = 5_000_000, message = "El archivo supera el limite permitido")
            String contenido
    ) {
    }

    /**
     * La importacion usa exclusivamente el token de la previsualizacion registrada
     * en el servidor. El cliente no envia filas ni hash: el servidor toma las filas
     * canonicalizadas persistidas y consume la previsualizacion de forma atomica.
     */
    public record ImportarExtractoRequest(
            @NotBlank(message = "El token de previsualizacion es obligatorio")
            @Size(min = 64, max = 64, message = "El token de previsualizacion debe tener 64 caracteres")
            String token,
            @Size(max = 500, message = "La observacion no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record AnularConciliacionRequest(
            @NotBlank(message = "El motivo de anulacion es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record AnularExtractoRequest(
            @NotBlank(message = "El motivo de anulacion es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record CrearObligacionRequest(
            @NotNull(message = "El proveedor es obligatorio")
            Integer idProveedor,
            Integer idCompra,
            @NotNull(message = "La fecha de emision es obligatoria")
            LocalDate fechaEmision,
            @NotNull(message = "La fecha de vencimiento es obligatoria")
            LocalDate fechaVencimiento,
            @NotNull(message = "El importe original es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe original debe ser mayor a cero")
            BigDecimal importeOriginal,
            @Size(max = 300, message = "La descripcion no puede superar 300 caracteres")
            String descripcion,
            @Size(max = 100, message = "La referencia no puede superar 100 caracteres")
            String referencia,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record PagarObligacionRequest(
            @NotNull(message = "El medio de pago es obligatorio")
            Integer idMedioPago,
            @NotNull(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            Integer idSesionCaja,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @Size(max = 100, message = "La referencia no puede superar 100 caracteres")
            String referencia,
            @Size(max = 500, message = "La observacion no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record AnularObligacionRequest(
            @NotBlank(message = "El motivo es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 90, message = "La clave de idempotencia no puede superar 90 caracteres")
            String claveIdempotencia
    ) {
    }

    public record RevisarAlertaRequest(
            @NotBlank(message = "La observacion es obligatoria")
            @Size(max = 500, message = "La observacion no puede superar 500 caracteres")
            String observacion
    ) {
    }
}
