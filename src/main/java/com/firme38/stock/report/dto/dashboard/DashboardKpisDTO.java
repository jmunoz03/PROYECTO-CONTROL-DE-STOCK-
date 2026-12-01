package com.firme38.stock.report.dto.dashboard;

import java.math.BigDecimal;
import java.util.List;

public record DashboardKpisDTO(
        BigDecimal ventasHoy,
        BigDecimal ventasMes,
        long cantidadOperacionesMes,
        BigDecimal ticketPromedioMes,
        BigDecimal comprasRecibidasMes,
        long productosActivos,
        long cantidadVariantes,
        long stockTotal,
        long variantesStockBajo,
        long variantesSinStock,
        List<DashboardSerieDTO> ventasPorDia,
        List<DashboardMedioPagoDTO> ventasPorMedioPago,
        List<DashboardVendedorDTO> ventasPorVendedor,
        List<DashboardTopProductoDTO> productosMasVendidos,
        List<DashboardStockCategoriaDTO> stockPorCategoria,
        List<DashboardCompraDiaDTO> comprasPorPeriodo,
        List<DashboardVentaRecienteDTO> ventasRecientes,
        List<DashboardMovimientoRecienteDTO> movimientosRecientes,
        List<DashboardAlertaStockDTO> alertasStock
) {}
