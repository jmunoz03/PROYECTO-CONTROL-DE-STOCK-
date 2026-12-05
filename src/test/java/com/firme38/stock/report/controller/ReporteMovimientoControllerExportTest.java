package com.firme38.stock.report.controller;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.dto.ReportePageResponse;
import com.firme38.stock.report.dto.movimientos.MovimientoReporteDTO;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.service.ReporteMovimientoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Reserva 3 de 10.2.1: el export de movimientos fallaba con NPE al construir
 * filas con List.of porque columnas opcionales (compra, venta, talle, color,
 * observacion) pueden ser nulas. La correccion usa Arrays.asList.
 */
class ReporteMovimientoControllerExportTest {

    private ReporteMovimientoService service;
    private ReporteMovimientoController controller;

    @BeforeEach
    void setUp() {
        service = mock(ReporteMovimientoService.class);
        ConfiguracionNegocioService configService = mock(ConfiguracionNegocioService.class);
        // Fuerza el camino de fallback del nombre comercial; no afecta al NPE bajo prueba.
        when(configService.obtenerActual()).thenThrow(new IllegalStateException("sin configuracion"));
        controller = new ReporteMovimientoController(service, new ReporteExportService(), configService);

        MovimientoReporteDTO conNulos = new MovimientoReporteDTO(
                45, LocalDateTime.of(2026, 12, 1, 10, 30), "AJUSTE", 2,
                13, 1, "Producto TEST-CAJA-1021", "SKU-TEST", null, null, null,
                8, "TEST-CAJA-1021-adm", null, null, null);
        ReportePageResponse<MovimientoReporteDTO> page =
                ReportePageResponse.of(List.of(conNulos), 0, 100, 1);
        when(service.listar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(page);
    }

    @Test
    void excelToleraColumnasOpcionalesNulas() {
        ResponseEntity<byte[]> response = controller.exportExcel(
                null, null, null, null, null, null, null, null, null, null);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().length > 100, "El Excel debe generarse con filas nulas");
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                response.getHeaders().getContentType().toString());
    }

    @Test
    void pdfToleraColumnaObservacionNula() {
        ResponseEntity<byte[]> response = controller.exportPdf(
                null, null, null, null, null, null, null, null, null, null);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().length > 100, "El PDF debe generarse con observacion nula");
        assertTrue(response.getHeaders().getContentType().toString().contains("pdf"));
    }
}
