package com.firme38.stock.report.util;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class ReportePagingUtilTest {

    @Test
    void pageYSizePorDefecto() {
        assertEquals(0, ReportePagingUtil.page(null));
        assertEquals(0, ReportePagingUtil.page(-1));
        assertEquals(20, ReportePagingUtil.size(null));
        assertEquals(20, ReportePagingUtil.size(0));
        assertEquals(100, ReportePagingUtil.size(500));
    }

    @Test
    void sortAllowlist() {
        assertEquals("fecha desc", ReportePagingUtil.sort("fecha,desc", Set.of("fecha","total"), "fecha asc"));
        assertThrows(IllegalArgumentException.class, () -> ReportePagingUtil.sort("malicioso,desc", Set.of("fecha"), "fecha asc"));
    }
}
