package com.firme38.stock.caja.financiero.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.caja.financiero.CajaFinancieroNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CajaFinancieroServiceOperativaTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private ObjectMapper objectMapper;

    private CajaFinancieroService service;

    @BeforeEach
    void setUp() {
        service = new CajaFinancieroService(jdbcTemplate, objectMapper);
    }

    @Test
    void balanceRechazaRangoInvertido() {
        LocalDate desde = LocalDate.of(2026, 2, 2);
        LocalDate hasta = LocalDate.of(2026, 2, 1);
        assertThrows(IllegalArgumentException.class, () -> service.balance(desde, hasta));
    }

    @Test
    void movimientosRechazanRangoInvertido() {
        LocalDate desde = LocalDate.of(2026, 2, 2);
        LocalDate hasta = LocalDate.of(2026, 2, 1);
        assertThrows(IllegalArgumentException.class, () -> service.listarMovimientos(
                null, null, null, null, null, desde, hasta, null, null));
    }

    @Test
    void historialRechazaRangoInvertido() {
        LocalDate desde = LocalDate.of(2026, 2, 2);
        LocalDate hasta = LocalDate.of(2026, 2, 1);
        assertThrows(IllegalArgumentException.class, () -> service.historialSesiones(
                null, null, desde, hasta));
    }

    @Test
    void resumenDeSesionInexistenteLanzaNotFound() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        assertThrows(CajaFinancieroNotFoundException.class, () -> service.sesionResumen(999));
    }

    @Test
    void detalleDeSesionInexistenteLanzaNotFound() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        assertThrows(CajaFinancieroNotFoundException.class, () -> service.sesionDetalle(999));
    }
}
