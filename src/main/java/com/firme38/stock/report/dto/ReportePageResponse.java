package com.firme38.stock.report.dto;

import java.util.List;

public record ReportePageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static <T> ReportePageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        int safeSize = size <= 0 ? 20 : size;
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new ReportePageResponse<>(content, page, safeSize, totalElements, totalPages, page <= 0, totalPages == 0 || page >= totalPages - 1);
    }
}
