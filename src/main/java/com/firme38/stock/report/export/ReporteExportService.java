package com.firme38.stock.report.export;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class ReporteExportService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter D_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_EXPORT_ROWS = 5000;

    public record ExportMeta(String nombreComercial, String nombreReporte, String periodo, String filtros, String usuarioGenerador) {}

    public byte[] excel(ExportMeta meta, List<String> headers, List<List<Object>> rows, List<String> totalLabels, List<Object> totalValues) {
        if (rows.size() > MAX_EXPORT_ROWS) {
            throw new IllegalArgumentException("La exportación supera el límite de " + MAX_EXPORT_ROWS + " filas. Reduzca los filtros.");
        }
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet resumen = wb.createSheet("Resumen");
            int r = 0;
            CellStyle titleStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font tf = wb.createFont();
            tf.setBold(true); tf.setFontHeightInPoints((short) 14);
            titleStyle.setFont(tf);
            r = putRow(resumen, r, titleStyle, meta.nombreReporte());
            CellStyle labelStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font lf = wb.createFont(); lf.setBold(true); labelStyle.setFont(lf);
            r = putRow(resumen, r, null, "Nombre comercial:", meta.nombreComercial());
            r = putRow(resumen, r, null, "Fecha generación:", LocalDateTime.now().format(DT_FMT));
            r = putRow(resumen, r, null, "Período:", meta.periodo());
            r = putRow(resumen, r, null, "Filtros:", meta.filtros());
            r = putRow(resumen, r, null, "Generado por:", meta.usuarioGenerador());
            r++;
            if (totalLabels != null && !totalLabels.isEmpty()) {
                putRow(resumen, r++, labelStyle, "Totales");
                for (int i = 0; i < totalLabels.size(); i++) {
                    Object val = (totalValues != null && i < totalValues.size()) ? totalValues.get(i) : "";
                    putRow(resumen, r++, null, totalLabels.get(i), val);
                }
            }
            resumen.setColumnWidth(0, 7000);
            resumen.setColumnWidth(1, 9000);

            Sheet detalle = wb.createSheet("Detalle");
            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font hf = wb.createFont(); hf.setBold(true); hf.setColor(IndexedColors.WHITE.getIndex()); headerStyle.setFont(hf);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row hr = detalle.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = hr.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(headerStyle);
            }
            CellStyle moneyStyle = wb.createCellStyle();
            moneyStyle.setDataFormat(wb.createDataFormat().getFormat("$#,##0.00"));
            CellStyle numStyle = wb.createCellStyle();
            numStyle.setDataFormat(wb.createDataFormat().getFormat("0"));

            for (int i = 0; i < rows.size(); i++) {
                Row row = detalle.createRow(i + 1);
                List<Object> data = rows.get(i);
                for (int c = 0; c < headers.size(); c++) {
                    Cell cell = row.createCell(c);
                    Object v = c < data.size() ? data.get(c) : null;
                    setCell(cell, v, moneyStyle, numStyle);
                }
            }
            for (int c = 0; c < headers.size(); c++) detalle.autoSizeColumn(c);
            detalle.createFreezePane(0, 1);

            wb.write(out);
            return out.toByteArray();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Error generando Excel: " + e.getMessage(), e);
        }
    }

    public byte[] pdf(ExportMeta meta, List<String> headers, List<List<Object>> rows, List<String> totalLabels, List<Object> totalValues) {
        if (rows.size() > MAX_EXPORT_ROWS) {
            throw new IllegalArgumentException("La exportación supera el límite de " + MAX_EXPORT_ROWS + " filas. Reduzca los filtros.");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 36, 36, 60, 40);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new HeaderFooterEvent(meta));
            doc.open();

            com.lowagie.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(31, 58, 95));
            com.lowagie.text.Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            com.lowagie.text.Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.DARK_GRAY);

            Paragraph title = new Paragraph(meta.nombreReporte(), titleFont);
            title.setSpacingAfter(8);
            doc.add(title);

            PdfPTable info = new PdfPTable(2);
            info.setWidthPercentage(100);
            info.setWidths(new float[]{1, 3});
            addInfo(info, "Nombre comercial", meta.nombreComercial(), labelFont, normal);
            addInfo(info, "Fecha generación", LocalDateTime.now().format(DT_FMT), labelFont, normal);
            addInfo(info, "Período", meta.periodo(), labelFont, normal);
            addInfo(info, "Filtros", meta.filtros(), labelFont, normal);
            addInfo(info, "Generado por", meta.usuarioGenerador(), labelFont, normal);
            info.setSpacingAfter(10);
            doc.add(info);

            if (totalLabels != null && !totalLabels.isEmpty()) {
                PdfPTable totals = new PdfPTable(2);
                totals.setWidthPercentage(60);
                totals.setHorizontalAlignment(Element.ALIGN_LEFT);
                totals.setSpacingAfter(10);
                for (int i = 0; i < totalLabels.size(); i++) {
                    Object val = (totalValues != null && i < totalValues.size()) ? totalValues.get(i) : "";
                    PdfPCell lc = new PdfPCell(new Phrase(totalLabels.get(i), labelFont));
                    lc.setPadding(4); lc.setBackgroundColor(new Color(245, 247, 250));
                    PdfPCell vc = new PdfPCell(new Phrase(fmt(val), normal));
                    vc.setPadding(4);
                    totals.addCell(lc); totals.addCell(vc);
                }
                doc.add(totals);
            }

            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);
            com.lowagie.text.Font thFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, thFont));
                cell.setBackgroundColor(new Color(31, 58, 95));
                cell.setPadding(5);
                table.addCell(cell);
            }
            com.lowagie.text.Font tdFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
            for (List<Object> row : rows) {
                for (int c = 0; c < headers.size(); c++) {
                    Object v = c < row.size() ? row.get(c) : "";
                    PdfPCell cell = new PdfPCell(new Phrase(fmt(v), tdFont));
                    cell.setPadding(4);
                    table.addCell(cell);
                }
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Error generando PDF: " + e.getMessage(), e);
        }
    }

    private void addInfo(PdfPTable t, String label, String value, com.lowagie.text.Font lf, com.lowagie.text.Font vf) {
        PdfPCell lc = new PdfPCell(new Phrase(label, lf)); lc.setBorder(Rectangle.NO_BORDER); lc.setPadding(2);
        PdfPCell vc = new PdfPCell(new Phrase(value == null ? "-" : value, vf)); vc.setBorder(Rectangle.NO_BORDER); vc.setPadding(2);
        t.addCell(lc); t.addCell(vc);
    }

    private int putRow(Sheet sheet, int r, CellStyle style, Object... values) {
        Row row = sheet.createRow(r);
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i);
            Object v = values[i];
            if (v == null) cell.setCellValue("");
            else if (v instanceof Number n) cell.setCellValue(n.doubleValue());
            else cell.setCellValue(String.valueOf(v));
            if (style != null) cell.setCellStyle(style);
        }
        return r + 1;
    }

    private void setCell(Cell cell, Object v, CellStyle money, CellStyle num) {
        if (v == null) { cell.setCellValue(""); return; }
        if (v instanceof BigDecimal bd) { cell.setCellValue(bd.doubleValue()); cell.setCellStyle(money); return; }
        if (v instanceof Integer || v instanceof Long) { cell.setCellValue(((Number) v).doubleValue()); cell.setCellStyle(num); return; }
        if (v instanceof Double d) { cell.setCellValue(d); cell.setCellStyle(money); return; }
        cell.setCellValue(String.valueOf(v));
    }

    private String fmt(Object v) {
        if (v == null) return "";
        if (v instanceof BigDecimal bd) return "$ " + bd.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
        if (v instanceof LocalDateTime dt) return dt.format(DT_FMT);
        if (v instanceof java.time.LocalDate d) return d.format(D_FMT);
        return String.valueOf(v);
    }

    private static class HeaderFooterEvent extends PdfPageEventHelper {
        private final ExportMeta meta;
        private final com.lowagie.text.Font f = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);
        HeaderFooterEvent(ExportMeta meta) { this.meta = meta; }
        @Override public void onEndPage(PdfWriter writer, Document document) {
            PdfPTable t = new PdfPTable(2);
            try { t.setTotalWidth(document.right() - document.left()); } catch (Exception ignored) {}
            t.setWidths(new float[]{3, 1});
            PdfPCell l = new PdfPCell(new Phrase(meta.nombreComercial() + " - " + meta.nombreReporte(), f));
            l.setBorder(Rectangle.TOP); l.setPadding(4);
            PdfPCell r = new PdfPCell(new Phrase("Página " + writer.getPageNumber(), f));
            r.setBorder(Rectangle.TOP); r.setPadding(4); r.setHorizontalAlignment(Element.ALIGN_RIGHT);
            t.addCell(l); t.addCell(r);
            t.writeSelectedRows(0, -1, document.left(), document.bottom() - 5, writer.getDirectContent());
        }
    }
}
