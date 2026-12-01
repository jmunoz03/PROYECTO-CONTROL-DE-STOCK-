package com.firme38.stock.report.util;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class ReporteFechaResolverTest {

    @Test
    void personalizado_validaRango() {
        var r = ReporteFechaResolver.resolver("PERSONALIZADO", "2026-01-01", "2026-01-31");
        assertEquals(LocalDate.of(2026,1,1), r.desde());
        assertEquals(LocalDate.of(2026,1,31), r.hasta());
    }

    @Test
    void desdeMayorQueHasta_lanzaError() {
        assertThrows(IllegalArgumentException.class,
                () -> ReporteFechaResolver.resolver("PERSONALIZADO", "2026-02-10", "2026-02-01"));
    }

    @Test
    void fechaInvalida_lanzaError() {
        assertThrows(IllegalArgumentException.class,
                () -> ReporteFechaResolver.resolver("PERSONALIZADO", "2026-99-01", "2026-02-01"));
    }
}
