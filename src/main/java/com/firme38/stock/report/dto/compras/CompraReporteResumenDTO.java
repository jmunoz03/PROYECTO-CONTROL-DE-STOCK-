package com.firme38.stock.report.dto.compras;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CompraReporteResumenDTO(
        LocalDate desde,
        LocalDate hasta,
        BigDecimal totalRecibido,
        long cantidadRecibidas,
        BigDecimal totalPendiente,
        long cantidadPendientes,
        BigDecimal totalAnulado,
        long cantidadAnuladas,
        List<CompraReporteProveedorDTO> porProveedor,
        List<CompraReporteDiaDTO> porDia
) {}
