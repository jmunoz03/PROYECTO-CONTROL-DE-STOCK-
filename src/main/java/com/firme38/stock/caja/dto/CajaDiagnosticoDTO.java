package com.firme38.stock.caja.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta completa del diagnóstico de caja (solo lectura).
 */
public record CajaDiagnosticoDTO(
        String modo,
        LocalDate desde,
        LocalDate hasta,
        CajaResumenPeriodoDTO resumen,
        List<CajaMedioPagoDTO> ventasPorMedio,
        CajaEfectivoTeoricoDTO efectivoTeorico,
        String advertenciaLegado,
        List<String> advertencias
) {
}
