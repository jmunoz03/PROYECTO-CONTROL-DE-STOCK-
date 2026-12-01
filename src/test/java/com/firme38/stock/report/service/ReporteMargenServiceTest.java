package com.firme38.stock.report.service;

import com.firme38.stock.report.dto.margenes.MargenResumenDTO;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

class ReporteMargenServiceTest {

    @Test
    void resumenCalculaMargenEstimado() {
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of(
                "ingresoConCosto", new BigDecimal("1000.00"),
                "costoEstimado", new BigDecimal("600.00"),
                "importeSinCosto", new BigDecimal("200.00"),
                "ventasConCosto", 5L,
                "ventasSinCosto", 1L
        ));
        ReporteMargenService svc = new ReporteMargenService(jdbc);
        MargenResumenDTO r = svc.resumen("PERSONALIZADO", "2026-01-01", "2026-01-31", null, null, null, null);
        assertEquals(new BigDecimal("1000.00"), r.ingresoNeto());
        assertEquals(new BigDecimal("600.00"), r.costoEstimado());
        assertEquals(new BigDecimal("400.00"), r.margenBrutoEstimado());
        assertEquals(new BigDecimal("40.00"), r.margenPorcentual());
        assertEquals(MargenResumenDTO.ADVERTENCIA, r.advertencia());
        assertEquals(1L, r.ventasSinCostoReferencia());
    }

    @Test
    void resumenIngresoCeroNoDividePorCero() {
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of(
                "ingresoConCosto", BigDecimal.ZERO,
                "costoEstimado", BigDecimal.ZERO,
                "importeSinCosto", BigDecimal.ZERO,
                "ventasConCosto", 0L,
                "ventasSinCosto", 0L
        ));
        ReporteMargenService svc = new ReporteMargenService(jdbc);
        MargenResumenDTO r = svc.resumen("PERSONALIZADO", "2026-01-01", "2026-01-31", null, null, null, null);
        assertEquals(BigDecimal.ZERO, r.margenPorcentual());
    }
}
