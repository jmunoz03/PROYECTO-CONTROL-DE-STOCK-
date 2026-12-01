package com.firme38.stock.caja.service;

import com.firme38.stock.caja.dto.CajaCompraAgrupadaDTO;
import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.dto.CajaVentaAgrupadaDTO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CajaDiagnosticoServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void ejecutaSoloSelectsConLimitesDeFechaArgentina() {
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);

        List<CajaVentaAgrupadaDTO> ventas = List.of(
                new CajaVentaAgrupadaDTO("EFECTIVO", "CONFIRMADA", 5, new BigDecimal("117000.00")),
                new CajaVentaAgrupadaDTO("TRANSFERENCIA", "CONFIRMADA", 1, new BigDecimal("96000.00")),
                new CajaVentaAgrupadaDTO("CREDITO", "CONFIRMADA", 1, new BigDecimal("25000.00")),
                new CajaVentaAgrupadaDTO("EFECTIVO", "ANULADA", 2, new BigDecimal("48000.00")),
                new CajaVentaAgrupadaDTO("CREDITO", "ANULADA", 1, new BigDecimal("15000.00")),
                new CajaVentaAgrupadaDTO("DEBITO", "ANULADA", 1, new BigDecimal("30000.00"))
        );
        List<CajaCompraAgrupadaDTO> compras = List.of(
                new CajaCompraAgrupadaDTO("RECIBIDA", 4, new BigDecimal("76246.90"))
        );

        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            String upper = sql.trim().toUpperCase();
            assertTrue(upper.startsWith("SELECT"), "La consulta debe ser SELECT");
            assertFalse(upper.contains("INSERT"));
            assertFalse(upper.contains("UPDATE"));
            assertFalse(upper.contains("DELETE"));
            assertFalse(upper.contains("MERGE"));
            return upper.contains("FROM VENTA") ? ventas : compras;
        });

        CajaDiagnosticoService service = new CajaDiagnosticoService(jdbc);
        CajaDiagnosticoDTO dto = service.obtener("PERSONALIZADO", "2026-11-01", "2026-11-30");

        assertEquals(7L, dto.resumen().cantidadVentasConfirmadas());
        assertEquals(0, new BigDecimal("238000.00").compareTo(dto.resumen().importeVentasConfirmadas()));
        assertEquals(4L, dto.resumen().cantidadVentasAnuladas());
        assertEquals(0, new BigDecimal("93000.00").compareTo(dto.resumen().importeVentasAnuladas()));
        assertEquals(5L, dto.efectivoTeorico().cantidadVentasConfirmadas());
        assertEquals(0, new BigDecimal("117000.00").compareTo(dto.efectivoTeorico().importe()));
        assertEquals(4L, dto.resumen().comprasRecibidas());

        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(2)).query(anyString(), any(RowMapper.class), params.capture());

        Timestamp inicioEsperado = Timestamp.valueOf(LocalDateTime.of(2026, 11, 1, 0, 0));
        Timestamp finExclusivoEsperado = Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 0, 0));
        for (Object[] p : params.getAllValues()) {
            assertEquals(inicioEsperado, p[0]);
            assertEquals(finExclusivoEsperado, p[1]);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void propagaErrorDeValidacionDeFechasSinConsultar() {
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);
        CajaDiagnosticoService service = new CajaDiagnosticoService(jdbc);

        IllegalArgumentException ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> service.obtener("PERSONALIZADO", "2026-12-10", "2026-12-01")
        );
        assertTrue(ex.getMessage().contains("desde"));
        verify(jdbc, times(0)).query(anyString(), any(RowMapper.class), any(Object[].class));
    }
}
