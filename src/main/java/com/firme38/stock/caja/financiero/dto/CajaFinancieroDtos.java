package com.firme38.stock.caja.financiero.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Contratos de salida de la infraestructura financiera de la Subetapa 10.2.
 */
public final class CajaFinancieroDtos {

    private CajaFinancieroDtos() {
    }

    public record OperacionResponse(String entidad, Long id, String mensaje) {
    }

    public record CierreSesionResponse(
            Integer idSesionCaja,
            BigDecimal importeEsperado,
            BigDecimal importeContado,
            BigDecimal diferencia,
            String estado
    ) {
    }

    public record CajaDTO(
            Integer id,
            String nombre,
            String descripcion,
            String estado,
            LocalDateTime fechaCreacion
    ) {
    }

    public record CuentaFinancieraDTO(
            Integer id,
            String nombre,
            String tipo,
            Integer idCaja,
            String entidad,
            String moneda,
            String estado,
            BigDecimal saldo
    ) {
    }

    public record MedioPagoDTO(
            Integer id,
            String codigo,
            String nombre,
            String tipoCuenta,
            boolean requiereLiquidacion,
            boolean activo,
            int orden
    ) {
    }

    public record CategoriaGastoDTO(
            Integer id,
            String nombre,
            String descripcion,
            boolean activo
    ) {
    }

    public record SesionCajaDTO(
            Integer id,
            Integer idCaja,
            String cajaNombre,
            Integer idUsuarioApertura,
            String usuarioApertura,
            LocalDateTime fechaApertura,
            BigDecimal importeInicial,
            String estado,
            LocalDateTime fechaCierre,
            Integer idUsuarioCierre,
            BigDecimal importeEsperado,
            BigDecimal importeContado,
            BigDecimal diferencia,
            String observaciones,
            BigDecimal efectivoActual
    ) {
    }

    public record MovimientoFinancieroDTO(
            Long id,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            Integer idSesionCaja,
            String tipoMovimiento,
            Integer signo,
            BigDecimal importe,
            LocalDateTime fecha,
            Integer idUsuario,
            String origen,
            Long idOrigen,
            String estado,
            String observacion,
            String claveIdempotencia,
            Long idMovimientoReversado,
            Integer idCaja,
            String cajaNombre,
            String tipoCuenta,
            String usuario
    ) {
    }

    public record PagoVentaDTO(
            Integer id,
            Integer idVenta,
            Integer idMedioPago,
            String medioPago,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            Integer idSesionCaja,
            BigDecimal importeAplicado,
            BigDecimal importeRecibido,
            BigDecimal vuelto,
            LocalDateTime fecha,
            Integer idUsuario,
            String estado,
            String observacion,
            String claveIdempotencia
    ) {
    }

    public record PagoCompraDTO(
            Integer id,
            Integer idCompra,
            Integer idMedioPago,
            String medioPago,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            Integer idSesionCaja,
            BigDecimal importe,
            LocalDateTime fecha,
            Integer idUsuario,
            String estado,
            String observacion,
            String claveIdempotencia
    ) {
    }

    public record GastoDTO(
            Integer id,
            Integer idCategoriaGasto,
            String categoria,
            String concepto,
            BigDecimal importe,
            Integer idMedioPago,
            String medioPago,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            Integer idSesionCaja,
            LocalDateTime fecha,
            Integer idUsuario,
            String comprobante,
            String observaciones,
            String estado,
            String claveIdempotencia
    ) {
    }

    public record ArqueoDetalleDTO(
            Integer id,
            Integer nroLinea,
            BigDecimal denominacion,
            Integer cantidad,
            String tipo,
            BigDecimal subtotal
    ) {
    }

    public record ArqueoDTO(
            Integer id,
            Integer idSesionCaja,
            Integer idUsuario,
            LocalDateTime fecha,
            BigDecimal efectivoEsperado,
            BigDecimal efectivoContado,
            BigDecimal diferencia,
            String observacion,
            String estado,
            String claveIdempotencia,
            List<ArqueoDetalleDTO> detalles
    ) {
    }

    public record TraspasoDTO(
            Integer id,
            Integer idCaja,
            String cajaNombre,
            Integer idSesionOrigen,
            Integer idSesionDestino,
            Integer idUsuarioSaliente,
            String usuarioSaliente,
            Integer idUsuarioEntrante,
            String usuarioEntrante,
            BigDecimal importe,
            LocalDateTime fechaHora,
            String estado,
            boolean confirmacionSaliente,
            boolean confirmacionEntrante,
            LocalDateTime fechaConfirmacionSaliente,
            LocalDateTime fechaConfirmacionEntrante,
            String observacion,
            String claveIdempotencia
    ) {
    }

    public record PendienteVentaDTO(
            Integer idVenta,
            BigDecimal total,
            BigDecimal pagado,
            BigDecimal pendiente
    ) {
    }

    public record PendienteCompraDTO(
            Integer idCompra,
            BigDecimal total,
            BigDecimal pagado,
            BigDecimal pendiente
    ) {
    }

    public record MovimientoCuentaClienteDTO(
            Long id,
            Integer idCliente,
            Integer idVenta,
            String tipo,
            Integer signo,
            BigDecimal importe,
            LocalDateTime fecha,
            Integer idUsuario,
            Integer idPagoVenta,
            String estado,
            String observacion,
            String claveIdempotencia
    ) {
    }

    public record CuentaClienteDTO(
            Integer idCliente,
            BigDecimal saldo,
            List<MovimientoCuentaClienteDTO> movimientos
    ) {
    }

    public record ResumenFinancieroDTO(
            BigDecimal totalEfectivo,
            BigDecimal totalBancos,
            BigDecimal totalBilleteras,
            BigDecimal totalTarjetasPendientes,
            BigDecimal totalTarjetasAcreditadas,
            List<CuentaFinancieraDTO> cuentas,
            LocalDate desde,
            LocalDate hasta,
            LocalDateTime generado
    ) {
    }

    public record LiquidacionTarjetaDTO(
            Integer id,
            Integer idPagoVenta,
            Integer idCuentaOrigen,
            Integer idCuentaDestino,
            LocalDate fechaCobro,
            LocalDate fechaEstimadaAcreditacion,
            LocalDate fechaAcreditacion,
            BigDecimal importeBruto,
            BigDecimal comision,
            BigDecimal retenciones,
            BigDecimal importeNeto,
            String estado,
            Integer idUsuario,
            String observacion,
            String claveIdempotencia
    ) {
    }

    /* ------------------------------------------------------------------ */
    /* Contratos operativos de la Caja (Etapa 10.3)                        */
    /* ------------------------------------------------------------------ */

    public record SesionResumenDTO(
            Integer idSesionCaja,
            Integer idCaja,
            String cajaNombre,
            String estado,
            String usuarioApertura,
            LocalDateTime fechaApertura,
            LocalDateTime fechaCierre,
            BigDecimal importeInicial,
            BigDecimal ingresos,
            BigDecimal egresos,
            BigDecimal efectivoEsperado,
            BigDecimal importeContado,
            BigDecimal diferencia,
            BigDecimal ventasCobradas,
            Integer cantidadCobros,
            BigDecimal gastos,
            Integer cantidadGastos,
            BigDecimal retiros,
            Integer cantidadRetiros,
            BigDecimal traspasosRecibidos,
            BigDecimal traspasosEnviados,
            Integer cantidadMovimientos,
            Integer cantidadArqueos,
            LocalDateTime ultimoArqueo
    ) {
    }

    public record HistorialSesionDTO(
            Integer idSesionCaja,
            Integer idCaja,
            String cajaNombre,
            String usuarioApertura,
            LocalDateTime fechaApertura,
            LocalDateTime fechaCierre,
            BigDecimal importeInicial,
            String estado,
            BigDecimal importeEsperado,
            BigDecimal importeContado,
            BigDecimal diferencia,
            Integer cantidadMovimientos,
            BigDecimal ingresos,
            BigDecimal egresos,
            Integer cantidadCobros,
            BigDecimal ventasCobradas,
            Integer cantidadGastos,
            BigDecimal gastos,
            Integer cantidadArqueos
    ) {
    }

    public record SesionDetalleDTO(
            SesionCajaDTO sesion,
            SesionResumenDTO resumen,
            List<MovimientoFinancieroDTO> movimientos,
            List<GastoDTO> gastos,
            List<ArqueoDTO> arqueos,
            List<PagoVentaDTO> cobros,
            List<TraspasoDTO> traspasos
    ) {
    }

    public record BalanceItemDTO(
            String clave,
            String descripcion,
            BigDecimal ingresos,
            BigDecimal egresos,
            BigDecimal neto,
            Integer cantidad
    ) {
    }

    public record BalanceDTO(
            LocalDate desde,
            LocalDate hasta,
            LocalDateTime generado,
            BigDecimal apertura,
            BigDecimal ingresos,
            BigDecimal egresos,
            BigDecimal neto,
            BigDecimal ventasCobradas,
            BigDecimal pagosCompra,
            BigDecimal gastos,
            BigDecimal retiros,
            BigDecimal traspasosRecibidos,
            BigDecimal traspasosEnviados,
            List<BalanceItemDTO> porTipoMovimiento,
            List<BalanceItemDTO> porCuenta,
            List<BalanceItemDTO> porMedioPago,
            List<BalanceItemDTO> porDia
    ) {
    }

    public record VentaCobroDTO(
            Integer idVenta,
            LocalDateTime fecha,
            Integer idCliente,
            String cliente,
            String medioPago,
            String estado,
            BigDecimal total,
            BigDecimal pagado,
            BigDecimal pendiente
    ) {
    }
}
