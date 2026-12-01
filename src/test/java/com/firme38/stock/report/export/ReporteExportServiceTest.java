package com.firme38.stock.report.export;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ReporteExportServiceTest {

    @Test
    void excelLimiteFilas() {
        ReporteExportService svc = new ReporteExportService();
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 0; i < 5001; i++) rows.add(List.of(i));
        var meta = new ReporteExportService.ExportMeta("Firme38","Test","Hoy","Sin filtros","Admin");
        assertThrows(IllegalArgumentException.class, () -> svc.excel(meta, List.of("Col"), rows, List.of(), List.of()));
    }

    @Test
    void pdfGeneraBytes() {
        ReporteExportService svc = new ReporteExportService();
        var meta = new ReporteExportService.ExportMeta("Firme38","Test","Hoy","Sin filtros","Admin");
        byte[] pdf = svc.pdf(meta, List.of("A","B"), List.of(List.of("x",1)), List.of("Total"), List.of(1));
        assertNotNull(pdf);
        assertTrue(pdf.length > 100);
    }
}
