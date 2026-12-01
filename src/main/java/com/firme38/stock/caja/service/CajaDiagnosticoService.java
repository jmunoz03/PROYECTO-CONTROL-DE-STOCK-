package com.firme38.stock.caja.service;

import com.firme38.stock.caja.dto.CajaCompraAgrupadaDTO;
import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.dto.CajaVentaAgrupadaDTO;
import com.firme38.stock.caja.util.CajaCalculadora;
import com.firme38.stock.report.util.ReporteFechaResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

/**
 * Servicio de solo lectura para el diagnóstico de caja.
 * Únicamente ejecuta SELECT sobre Venta y Compra.
 */
@Service
@Transactional(readOnly = true)
public class CajaDiagnosticoService {

    private static final String SQL_VENTAS =
            "SELECT v.MedioPago AS medioPago, v.Estado AS estado, COUNT(*) AS cantidad, COALESCE(SUM(v.Total),0) AS importe " +
            "FROM Venta v " +
            "WHERE v.Fecha >= ? AND v.Fecha < ? " +
            "GROUP BY v.MedioPago, v.Estado " +
            "ORDER BY v.MedioPago, v.Estado";

    private static final String SQL_COMPRAS =
            "SELECT c.Estado AS estado, COUNT(*) AS cantidad, COALESCE(SUM(c.Total),0) AS importe " +
            "FROM Compra c " +
            "WHERE c.Fecha >= ? AND c.Fecha < ? " +
            "GROUP BY c.Estado " +
            "ORDER BY c.Estado";

    private final JdbcTemplate jdbcTemplate;

    public CajaDiagnosticoService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public CajaDiagnosticoDTO obtener(String periodo, String desde, String hasta) {
        ReporteFechaResolver.Rango rango = ReporteFechaResolver.resolver(periodo, desde, hasta);
        Timestamp inicio = Timestamp.valueOf(ReporteFechaResolver.inicioDia(rango.desde()));
        Timestamp finExclusivo = Timestamp.valueOf(ReporteFechaResolver.finDiaExclusivo(rango.hasta()));

        List<CajaVentaAgrupadaDTO> ventas = jdbcTemplate.query(
                SQL_VENTAS,
                (rs, rowNum) -> new CajaVentaAgrupadaDTO(
                        rs.getString("medioPago"),
                        rs.getString("estado"),
                        rs.getLong("cantidad"),
                        valorSeguro(rs.getBigDecimal("importe"))
                ),
                inicio,
                finExclusivo
        );

        List<CajaCompraAgrupadaDTO> compras = jdbcTemplate.query(
                SQL_COMPRAS,
                (rs, rowNum) -> new CajaCompraAgrupadaDTO(
                        rs.getString("estado"),
                        rs.getLong("cantidad"),
                        valorSeguro(rs.getBigDecimal("importe"))
                ),
                inicio,
                finExclusivo
        );

        return CajaCalculadora.calcular(rango.desde(), rango.hasta(), ventas, compras);
    }

    private static BigDecimal valorSeguro(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
