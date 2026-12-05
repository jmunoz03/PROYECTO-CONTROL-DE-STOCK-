package com.firme38.stock.finanzas.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.ExtractoPreviewDTO;
import com.firme38.stock.finanzas.dto.FinanzasRequests.PreviewExtractoRequest;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas del parser de extractos (Etapa 10.4.1).
 * No tocan la base: validan delimitadores, fechas, importes, signos y claves.
 */
class ExtractoParserServiceTest {

    /* ------------------------------------------------------------------ */
    /* Delimitadores y separacion de campos                               */
    /* ------------------------------------------------------------------ */

    @Test
    void detectaPuntoYComaCuandoEsPredominante() {
        List<String> lineas = List.of(
                "fecha;descripcion;importe",
                "01/01/2026;Pago;100,00",
                "02/01/2026;Cobro;200,00");
        assertEquals(';', ExtractoParserService.detectarDelimitador(lineas));
    }

    @Test
    void detectaTabuladorCuandoEsPredominante() {
        List<String> lineas = List.of(
                "fecha\tdescripcion\timporte",
                "01/01/2026\tPago\t100,00");
        assertEquals('\t', ExtractoParserService.detectarDelimitador(lineas));
    }

    @Test
    void detectaComaPorDefectoCuandoNoHayDelimitadores() {
        assertEquals(',', ExtractoParserService.detectarDelimitador(List.of("solo-una-columna")));
    }

    @Test
    void ignoraDelimitadoresDentroDeComillas() {
        List<String> celdas = ExtractoParserService.separar("\"a;b\";c", ';');
        assertEquals(List.of("a;b", "c"), celdas);
    }

    @Test
    void soportaComillasEscapadas() {
        List<String> celdas = ExtractoParserService.separar("\"Di \"\"hola\"\"\";10", ';');
        assertEquals(List.of("Di \"hola\"", "10"), celdas);
    }

    /* ------------------------------------------------------------------ */
    /* Fechas                                                             */
    /* ------------------------------------------------------------------ */

    @Test
    void parseaFormatosDeFechaHabituales() {
        assertEquals(LocalDate.of(2026, 1, 15), ExtractoParserService.parsearFecha("15/01/2026"));
        assertEquals(LocalDate.of(2026, 1, 15), ExtractoParserService.parsearFecha("15-01-2026"));
        assertEquals(LocalDate.of(2026, 1, 15), ExtractoParserService.parsearFecha("2026-01-15"));
        assertEquals(LocalDate.of(2026, 1, 15), ExtractoParserService.parsearFecha("20260115"));
    }

    @Test
    void descartaHoraAlParsearFecha() {
        assertEquals(LocalDate.of(2026, 1, 15), ExtractoParserService.parsearFecha("15/01/2026 13:45:00"));
    }

    @Test
    void fechaInvalidaDevuelveNull() {
        assertNull(ExtractoParserService.parsearFecha("no-es-fecha"));
        assertNull(ExtractoParserService.parsearFecha(""));
        assertNull(ExtractoParserService.parsearFecha(null));
    }

    /* ------------------------------------------------------------------ */
    /* Importes                                                           */
    /* ------------------------------------------------------------------ */

    @Test
    void parseaImportesConDistintosSeparadores() {
        assertEquals(0, new BigDecimal("1234.56").compareTo(ExtractoParserService.parsearImporte("1.234,56")));
        assertEquals(0, new BigDecimal("1234.56").compareTo(ExtractoParserService.parsearImporte("1,234.56")));
        assertEquals(0, new BigDecimal("1234.56").compareTo(ExtractoParserService.parsearImporte("1234,56")));
        assertEquals(0, new BigDecimal("1234.56").compareTo(ExtractoParserService.parsearImporte("1234.56")));
    }

    @Test
    void parseaImportesNegativosYEntreParentesis() {
        assertEquals(0, new BigDecimal("-50.00").compareTo(ExtractoParserService.parsearImporte("-50.00")));
        assertEquals(0, new BigDecimal("-50.00").compareTo(ExtractoParserService.parsearImporte("(50,00)")));
    }

    @Test
    void limpiaSimbolosDeMonedaYEspacios() {
        assertEquals(0, new BigDecimal("1500.00").compareTo(ExtractoParserService.parsearImporte("$ 1.500,00")));
        assertEquals(0, new BigDecimal("1500.00").compareTo(ExtractoParserService.parsearImporte("ARS 1500.00")));
    }

    @Test
    void importeVacioDevuelveNull() {
        assertNull(ExtractoParserService.parsearImporte(""));
        assertNull(ExtractoParserService.parsearImporte("--"));
        assertNull(ExtractoParserService.parsearImporte(null));
    }

    /* ------------------------------------------------------------------ */
    /* Clave unica                                                        */
    /* ------------------------------------------------------------------ */

    @Test
    void claveUnicaEsEstableYDe64Caracteres() {
        String a = ExtractoParserService.claveUnica(LocalDate.of(2026, 1, 15), new BigDecimal("100.00"),
                -1, "Pago proveedor", "REF-1", "OP-9");
        String b = ExtractoParserService.claveUnica(LocalDate.of(2026, 1, 15), new BigDecimal("100.00"),
                -1, "PAGO PROVEEDOR", "ref-1", "op-9");
        assertEquals(a, b, "La clave debe normalizar mayusculas y espacios");
        assertEquals(64, a.length());
        assertTrue(a.matches("[0-9a-f]{64}"));
    }

    @Test
    void claveUnicaCambiaConElSigno() {
        String debito = ExtractoParserService.claveUnica(LocalDate.of(2026, 1, 15), new BigDecimal("100.00"),
                -1, "Movimiento", null, null);
        String credito = ExtractoParserService.claveUnica(LocalDate.of(2026, 1, 15), new BigDecimal("100.00"),
                1, "Movimiento", null, null);
        assertNotEquals(debito, credito);
    }

    @Test
    void sha256Conocido() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ExtractoParserService.sha256Hex("abc"));
    }

    /* ------------------------------------------------------------------ */
    /* Previsualizacion completa con JdbcTemplate simulado                 */
    /* ------------------------------------------------------------------ */

    @Test
    void previsualizaArchivoConCabeceraYSignos() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn("ACTIVA");
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.execute(any(ConnectionCallback.class))).thenReturn(1L);

        ExtractoParserService service = new ExtractoParserService(jdbc, new ObjectMapper());
        ExtractoPreviewDTO preview = service.previsualizar(new PreviewExtractoRequest(
                1, "extracto.csv",
                "fecha;descripcion;debito;credito\n" +
                        "15/01/2026;Pago proveedor;100,00;\n" +
                        "16/01/2026;Cobro cliente;;250,50\n"), 8);

        assertEquals(2, preview.filasValidas());
        assertEquals(0, preview.filasError());
        assertEquals(2, preview.filasTotal());
        assertEquals(-1, preview.filas().get(0).signo());
        assertEquals(0, new BigDecimal("100.00").compareTo(preview.filas().get(0).importe()));
        assertEquals(1, preview.filas().get(1).signo());
        assertEquals(0, new BigDecimal("250.50").compareTo(preview.filas().get(1).importe()));
        assertNotNull(preview.token(), "La previsualizacion valida debe devolver token");
        assertEquals(64, preview.token().length());
        assertNotNull(preview.fechaVencimiento());
    }

    @Test
    void detectaFilasDuplicadasEnElArchivo() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn("ACTIVA");
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.execute(any(ConnectionCallback.class))).thenReturn(1L);

        ExtractoParserService service = new ExtractoParserService(jdbc, new ObjectMapper());
        ExtractoPreviewDTO preview = service.previsualizar(new PreviewExtractoRequest(
                1, "extracto.csv",
                "fecha,importe,descripcion\n" +
                        "15/01/2026,100.00,Pago\n" +
                        "15/01/2026,100.00,Pago\n"), 8);

        assertEquals(1, preview.filasValidas());
        assertEquals(1, preview.duplicadas());
    }

    @Test
    void reportaErrorDeFechaSinImporteValido() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn("ACTIVA");
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of());

        ExtractoParserService service = new ExtractoParserService(jdbc, new ObjectMapper());
        ExtractoPreviewDTO preview = service.previsualizar(new PreviewExtractoRequest(
                1, "extracto.csv",
                "fecha,importe,descripcion\n" +
                        "no-es-fecha,100.00,Pago\n" +
                        "15/01/2026,,Pago\n"), 8);

        assertEquals(0, preview.filasValidas());
        assertEquals(2, preview.filasError());
        assertFalse(preview.errores().isEmpty());
    }

    @Test
    void cuentaNoActivaEsRechazada() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn("INACTIVA");

        ExtractoParserService service = new ExtractoParserService(jdbc, new ObjectMapper());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.previsualizar(new PreviewExtractoRequest(1, "e.csv", "fecha,importe"), 8));
        assertTrue(ex.getMessage().toLowerCase().contains("activa"));
    }

    @Test
    void cuentaInexistenteLanzaNotFound() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn(null);

        ExtractoParserService service = new ExtractoParserService(jdbc, new ObjectMapper());
        assertThrows(FinanzasNotFoundException.class,
                () -> service.previsualizar(new PreviewExtractoRequest(999, "e.csv", "fecha,importe"), 8));
    }
}
