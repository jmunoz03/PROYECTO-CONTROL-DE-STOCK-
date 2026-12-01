package com.firme38.stock.report.util;

import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.security.UserPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class ReporteExportUtil {
    private ReporteExportUtil() {}

    public static String usuarioActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return "Usuario desconocido";
        Object p = auth.getPrincipal();
        if (p instanceof UserPrincipal up) {
            String n = ((up.getNombre() == null ? "" : up.getNombre()) + " " + (up.getApellido() == null ? "" : up.getApellido())).trim();
            return n.isEmpty() ? up.getUsername() : n;
        }
        return auth.getName();
    }

    public static ResponseEntity<byte[]> excelResponse(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    public static ResponseEntity<byte[]> pdfResponse(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    public static String safeFilename(String s) {
        return s.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
