package com.firme38.stock.finanzas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Contratos de salida de la Etapa 10.4.
 */
public final class FinanzasDtos {

    private FinanzasDtos() {
    }

    public record OperacionResponse(String entidad, Long id, String mensaje, String estado) {
    }

    public record PageResponse<T>(List<T> items, int page, int size, long total, int totalPages) {
        public static <T> PageResponse<T> of(List<T> items, int page, int size, long total) {
            int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) total / size);
            return new PageResponse<>(items, page, size, total, totalPages);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Catalogos compartidos                                              */
    /* ------------------------------------------------------------------ */

    public record CuentaResumenDTO(
            Integer id,
            String nombre,
            String tipo,
            String entidad,
            String moneda,
            String estado,
            BigDecimal saldo
    ) {
    }

    public record MedioPagoResumenDTO(Integer id, String codigo, String nombre, String tipoCuenta) {
    }

    public record ProveedorResumenDTO(Integer id, String razonSocial, String cuit, String telefono,
                                      String email, boolean activo) {
    }

    /* ------------------------------------------------------------------ */
    /* 10.4.1 Conciliacion                                                */
    /* ------------------------------------------------------------------ */

    public record ConciliacionDTO(
            Integer id,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            BigDecimal saldoInicialInformado,
            BigDecimal saldoFinalInformado,
            BigDecimal saldoEsperado,
            BigDecimal diferencia,
            String estado,
            String observaciones,
            Integer idUsuario,
            LocalDateTime fechaCreacion,
            LocalDateTime fechaConfirmacion,
            LocalDateTime fechaAnulacion,
            Integer idUsuarioAnulacion,
            String motivoAnulacion,
            String claveAnulacion,
            long totalItems,
            long conciliados,
            long pendientes,
            long revisados
    ) {
    }

    public record MovimientoInternoDTO(
            Long id,
            String tipoMovimiento,
            Integer signo,
            BigDecimal importe,
            LocalDateTime fecha,
            String origen,
            String observacion
    ) {
    }

    public record MovimientoExternoDTO(
            Long id,
            LocalDate fecha,
            BigDecimal importe,
            Integer signo,
            String tipo,
            String descripcion,
            String referencia,
            String estado
    ) {
    }

    public record ConciliacionItemEventoDTO(
            Long id,
            String tipoEvento,
            String estadoAnterior,
            String estadoNuevo,
            Long idMovimientoFinanciero,
            Long idExtractoMovimiento,
            Integer idUsuario,
            LocalDateTime fecha,
            String motivo,
            String detalle
    ) {
    }

    public record ConciliacionItemDTO(
            Long id,
            String estado,
            BigDecimal diferencia,
            String motivo,
            LocalDateTime fechaActualizacion,
            boolean vigente,
            LocalDateTime fechaBaja,
            Integer idUsuarioBaja,
            String motivoBaja,
            MovimientoInternoDTO interno,
            MovimientoExternoDTO externo,
            List<ConciliacionItemEventoDTO> eventos
    ) {
    }

    public record ConciliacionDetalleDTO(ConciliacionDTO cabecera, List<ConciliacionItemDTO> items) {
    }

    public record ConciliacionRefreshDTO(
            Integer idConciliacion,
            int insertadosInternos,
            int insertadosExternos,
            BigDecimal saldoEsperado,
            BigDecimal diferencia,
            String mensaje
    ) {
    }

    public record ExtractoImportacionDTO(
            Integer id,
            Integer idCuentaFinanciera,
            String cuentaNombre,
            String nombreArchivo,
            String hashArchivo,
            int filasTotal,
            int filasValidas,
            int filasError,
            int filasOmitidas,
            String estado,
            LocalDateTime fechaImportacion,
            String observacion,
            LocalDateTime fechaAnulacion,
            Integer idUsuarioAnulacion,
            String motivoAnulacion,
            String claveAnulacion
    ) {
    }

    public record ExtractoMovimientoDTO(
            Long id,
            Integer nroFila,
            LocalDate fecha,
            BigDecimal importe,
            Integer signo,
            String tipo,
            String descripcion,
            String referencia,
            String idExterno,
            String estado
    ) {
    }

    public record ExtractoImportacionDetalleDTO(ExtractoImportacionDTO cabecera, List<ExtractoMovimientoDTO> movimientos) {
    }

    public record ExtractoFilaPreviewDTO(
            int nroFila,
            LocalDate fecha,
            BigDecimal importe,
            Integer signo,
            String tipo,
            String descripcion,
            String referencia,
            String idExterno,
            String claveUnica
    ) {
    }

    public record ExtractoErrorDTO(int nroFila, String mensaje) {
    }

    public record ExtractoPreviewDTO(
            String token,
            LocalDateTime fechaVencimiento,
            String nombreArchivo,
            String hashArchivo,
            int filasTotal,
            int filasValidas,
            int filasError,
            int duplicadas,
            List<ExtractoFilaPreviewDTO> filas,
            List<ExtractoErrorDTO> errores
    ) {
    }

    public record ImportacionResultDTO(Integer idImportacion, int insertadas, int omitidas, int filasError, String mensaje) {
    }

    /* ------------------------------------------------------------------ */
    /* 10.4.3 Cuentas por pagar                                           */
    /* ------------------------------------------------------------------ */

    public record ObligacionDTO(
            Integer id,
            Integer idProveedor,
            String proveedor,
            String cuit,
            Integer idCompra,
            LocalDate fechaEmision,
            LocalDate fechaVencimiento,
            BigDecimal importeOriginal,
            BigDecimal totalPagado,
            BigDecimal saldoPendiente,
            String estado,
            long diasAtraso,
            String descripcion,
            String referencia,
            LocalDateTime fechaCreacion
    ) {
    }

    public record PagoObligacionDTO(
            Integer id,
            Integer idPagoCompra,
            Long idMovimientoFinanciero,
            BigDecimal importe,
            LocalDateTime fechaPago,
            String medioPago,
            Integer idCuentaFinanciera,
            String cuenta,
            String referencia,
            String observacion,
            String estado,
            Integer idUsuario,
            String usuario
    ) {
    }

    public record ObligacionDetalleDTO(ObligacionDTO cabecera, List<PagoObligacionDTO> pagos) {
    }

    public record ProveedorFinancieroDTO(
            Integer idProveedor,
            String razonSocial,
            String cuit,
            BigDecimal deudaTotal,
            BigDecimal deudaVencida,
            long obligacionesPendientes,
            long obligacionesVencidas,
            List<ObligacionDTO> proximosVencimientos
    ) {
    }

    public record ProveedorObligacionesDTO(ProveedorFinancieroDTO resumen, List<ObligacionDTO> obligaciones) {
    }

    public record ResumenCuentasPorPagarDTO(
            BigDecimal deudaTotal,
            BigDecimal deudaVencida,
            BigDecimal deudaProximos7Dias,
            long obligacionesPendientes,
            long obligacionesVencidas
    ) {
    }

    /* ------------------------------------------------------------------ */
    /* 10.4.2 Reportes financieros                                        */
    /* ------------------------------------------------------------------ */

    public record PeriodoDTO(LocalDate desde, LocalDate hasta, LocalDate desdeAnterior, LocalDate hastaAnterior) {
    }

    public record SaldoCuentaDTO(
            Integer idCuentaFinanciera,
            String cuenta,
            String tipo,
            BigDecimal saldo,
            BigDecimal saldoAnterior,
            BigDecimal variacion
    ) {
    }

    public record ResumenFinancieroDTO(
            PeriodoDTO periodo,
            BigDecimal ingresosVentas,
            BigDecimal ingresosCobros,
            BigDecimal otrosIngresos,
            BigDecimal egresosGastos,
            BigDecimal egresosCompras,
            BigDecimal egresosObligaciones,
            BigDecimal otrosEgresos,
            BigDecimal transferencias,
            BigDecimal ajustes,
            BigDecimal totalIngresos,
            BigDecimal totalEgresos,
            BigDecimal resultado,
            BigDecimal resultadoAnterior,
            BigDecimal variacionPorcentual,
            List<SaldoCuentaDTO> saldosCuenta
    ) {
    }

    public record FlujoCajaDiaDTO(
            LocalDate fecha,
            BigDecimal ingresos,
            BigDecimal egresos,
            BigDecimal gastos,
            BigDecimal cobros,
            BigDecimal pagos,
            BigDecimal traspasos,
            BigDecimal saldoAcumulado
    ) {
    }

    public record FlujoCajaDTO(
            PeriodoDTO periodo,
            List<FlujoCajaDiaDTO> dias,
            BigDecimal totalIngresos,
            BigDecimal totalEgresos,
            BigDecimal totalGastos,
            BigDecimal totalCobros,
            BigDecimal totalPagos,
            BigDecimal totalTraspasos,
            BigDecimal saldoFinal
    ) {
    }

    public record VentaPeriodoDTO(LocalDate fecha, long cantidad, BigDecimal total) {
    }

    public record VentaMedioPagoDTO(String medioPago, long cantidad, BigDecimal total) {
    }

    public record VentasReporteDTO(
            PeriodoDTO periodo,
            long operaciones,
            BigDecimal importeTotal,
            long anuladas,
            BigDecimal importeAnulado,
            List<VentaPeriodoDTO> evolucion,
            List<VentaMedioPagoDTO> mediosPago,
            BigDecimal variacionPorcentual
    ) {
    }

    public record GastoCategoriaDTO(String categoria, long cantidad, BigDecimal total) {
    }

    public record GastoPeriodoDTO(LocalDate fecha, long cantidad, BigDecimal total) {
    }

    public record GastoMedioPagoDTO(String medioPago, long cantidad, BigDecimal total) {
    }

    public record GastosReporteDTO(
            PeriodoDTO periodo,
            long cantidad,
            BigDecimal total,
            List<GastoCategoriaDTO> categorias,
            List<GastoPeriodoDTO> evolucion,
            List<GastoMedioPagoDTO> mediosPago,
            BigDecimal variacionPorcentual
    ) {
    }

    public record CompraProveedorDTO(
            Integer idProveedor,
            String proveedor,
            long compras,
            BigDecimal totalCompras,
            BigDecimal totalPagado,
            BigDecimal saldoPendiente
    ) {
    }

    public record ComprasReporteDTO(
            PeriodoDTO periodo,
            long comprasRegistradas,
            long comprasRecibidas,
            long comprasAnuladas,
            BigDecimal importeTotal,
            BigDecimal totalPagado,
            BigDecimal saldoPendiente,
            List<CompraProveedorDTO> porProveedor
    ) {
    }

    /* ------------------------------------------------------------------ */
    /* 10.4.4 Alertas                                                     */
    /* ------------------------------------------------------------------ */

    public record AlertaDTO(
            Long id,
            String tipo,
            String prioridad,
            String entidad,
            String idEntidad,
            String titulo,
            String detalle,
            String estado,
            String claveUnica,
            LocalDateTime fechaCreacion,
            Integer idUsuarioRevision,
            LocalDateTime fechaRevision,
            String observacionRevision
    ) {
    }

    public record AlertasResumenDTO(
            long nuevas,
            long criticas,
            long advertencias,
            long informativas,
            long revisadas,
            PageResponse<AlertaDTO> pagina
    ) {
    }
}
