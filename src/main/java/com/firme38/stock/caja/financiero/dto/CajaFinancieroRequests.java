package com.firme38.stock.caja.financiero.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Contratos de entrada para la infraestructura financiera de la Subetapa 10.2.
 * El usuario que opera no viaja en el cuerpo: se obtiene del token JWT.
 */
public final class CajaFinancieroRequests {

    private CajaFinancieroRequests() {
    }

    public record CrearCajaRequest(
            @NotBlank(message = "El nombre de la caja es obligatorio")
            @Size(max = 50, message = "El nombre de la caja no puede superar 50 caracteres")
            String nombre,
            @Size(max = 200, message = "La descripción no puede superar 200 caracteres")
            String descripcion
    ) {
    }

    public record CrearCuentaFinancieraRequest(
            @NotBlank(message = "El nombre de la cuenta es obligatorio")
            @Size(max = 80, message = "El nombre de la cuenta no puede superar 80 caracteres")
            String nombre,
            @NotBlank(message = "El tipo de cuenta es obligatorio")
            String tipo,
            @Size(max = 80, message = "La entidad no puede superar 80 caracteres")
            String entidad
    ) {
    }

    public record AbrirSesionRequest(
            @NotNull(message = "La caja es obligatoria")
            @Positive(message = "La caja es obligatoria")
            Integer idCaja,
            @NotNull(message = "El importe inicial es obligatorio")
            @DecimalMin(value = "0.00", message = "El importe inicial no puede ser negativo")
            BigDecimal importeInicial,
            @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
            String observaciones,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record CerrarSesionRequest(
            @NotNull(message = "El importe contado es obligatorio")
            @DecimalMin(value = "0.00", message = "El importe contado no puede ser negativo")
            BigDecimal importeContado,
            @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
            String observaciones,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record MovimientoManualRequest(
            @NotNull(message = "La cuenta financiera es obligatoria")
            @Positive(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            Integer idSesionCaja,
            @NotBlank(message = "El tipo de movimiento es obligatorio")
            String tipoMovimiento,
            @NotNull(message = "El signo es obligatorio")
            Integer signo,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record RetiroRequest(
            @NotNull(message = "La sesión de caja es obligatoria")
            @Positive(message = "La sesión de caja es obligatoria")
            Integer idSesionCaja,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record GastoRequest(
            @NotNull(message = "La categoría de gasto es obligatoria")
            @Positive(message = "La categoría de gasto es obligatoria")
            Integer idCategoriaGasto,
            @NotBlank(message = "El concepto es obligatorio")
            @Size(max = 200, message = "El concepto no puede superar 200 caracteres")
            String concepto,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @NotNull(message = "El medio de pago es obligatorio")
            @Positive(message = "El medio de pago es obligatorio")
            Integer idMedioPago,
            @NotNull(message = "La cuenta financiera es obligatoria")
            @Positive(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            Integer idSesionCaja,
            @Size(max = 100, message = "El comprobante no puede superar 100 caracteres")
            String comprobante,
            @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
            String observaciones,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record PagoVentaRequest(
            @NotNull(message = "La venta es obligatoria")
            @Positive(message = "La venta es obligatoria")
            Integer idVenta,
            @NotNull(message = "El medio de pago es obligatorio")
            @Positive(message = "El medio de pago es obligatorio")
            Integer idMedioPago,
            @NotNull(message = "La cuenta financiera es obligatoria")
            @Positive(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            Integer idSesionCaja,
            @NotNull(message = "El importe aplicado es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe aplicado debe ser mayor a cero")
            BigDecimal importeAplicado,
            @NotNull(message = "El importe recibido es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe recibido debe ser mayor a cero")
            BigDecimal importeRecibido,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record PagoCompraRequest(
            @NotNull(message = "La compra es obligatoria")
            @Positive(message = "La compra es obligatoria")
            Integer idCompra,
            @NotNull(message = "El medio de pago es obligatorio")
            @Positive(message = "El medio de pago es obligatorio")
            Integer idMedioPago,
            @NotNull(message = "La cuenta financiera es obligatoria")
            @Positive(message = "La cuenta financiera es obligatoria")
            Integer idCuentaFinanciera,
            Integer idSesionCaja,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record DetalleArqueoRequest(
            @NotNull(message = "La denominación es obligatoria")
            @DecimalMin(value = "0.01", message = "La denominación debe ser mayor a cero")
            BigDecimal denominacion,
            @NotNull(message = "La cantidad es obligatoria")
            @DecimalMin(value = "0", message = "La cantidad no puede ser negativa")
            Integer cantidad,
            @NotBlank(message = "El tipo de detalle es obligatorio")
            String tipo
    ) {
    }

    public record ArqueoRequest(
            @NotNull(message = "La sesión de caja es obligatoria")
            @Positive(message = "La sesión de caja es obligatoria")
            Integer idSesionCaja,
            @NotNull(message = "El efectivo contado es obligatorio")
            @DecimalMin(value = "0.00", message = "El efectivo contado no puede ser negativo")
            BigDecimal efectivoContado,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @Valid
            List<DetalleArqueoRequest> detalles,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record TraspasoRequest(
            @NotNull(message = "La caja de origen es obligatoria")
            @Positive(message = "La caja de origen es obligatoria")
            Integer idCaja,
            @NotNull(message = "La sesión de origen es obligatoria")
            @Positive(message = "La sesión de origen es obligatoria")
            Integer idSesionOrigen,
            @NotNull(message = "El usuario entrante es obligatorio")
            @Positive(message = "El usuario entrante es obligatorio")
            Integer idUsuarioEntrante,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record ConfirmarTraspasoRequest(
            @NotNull(message = "La sesión de destino es obligatoria")
            @Positive(message = "La sesión de destino es obligatoria")
            Integer idSesionDestino,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record RechazarTraspasoRequest(
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }

    public record ReversionRequest(
            @NotBlank(message = "El motivo es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia,
            Integer idSesionCajaReversion
    ) {
    }

    public record AnularVentaConReversionRequest(
            @NotBlank(message = "El motivo es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia,
            Integer idSesionCajaReversion
    ) {
    }

    public record ReversarTraspasoRequest(
            @NotBlank(message = "El motivo es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia,
            Integer idSesionCajaReversionOrigen,
            Integer idSesionCajaReversionDestino
    ) {
    }

    public record AnularCompraConReversionRequest(
            @NotBlank(message = "El motivo es obligatorio")
            @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
            String motivo,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia,
            Integer idSesionCajaReversion
    ) {
    }

    public record MovimientoCuentaClienteRequest(
            @NotNull(message = "El cliente es obligatorio")
            @Positive(message = "El cliente es obligatorio")
            Integer idCliente,
            Integer idVenta,
            @NotBlank(message = "El tipo es obligatorio")
            String tipo,
            @NotNull(message = "El importe es obligatorio")
            @DecimalMin(value = "0.01", message = "El importe debe ser mayor a cero")
            BigDecimal importe,
            Integer idPagoVenta,
            @Size(max = 500, message = "La observación no puede superar 500 caracteres")
            String observacion,
            @NotBlank(message = "La clave de idempotencia es obligatoria")
            @Size(max = 80, message = "La clave de idempotencia no puede superar 80 caracteres")
            String claveIdempotencia
    ) {
    }
}
