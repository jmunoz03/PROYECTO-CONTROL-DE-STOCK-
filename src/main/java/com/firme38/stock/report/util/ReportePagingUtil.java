package com.firme38.stock.report.util;

import java.util.Set;

public final class ReportePagingUtil {
    private ReportePagingUtil() {}

    public static int page(Integer page) {
        if (page == null || page < 0) return 0;
        return page;
    }

    public static int size(Integer size) {
        if (size == null || size <= 0) return 20;
        return Math.min(size, 100);
    }

    public static int offset(int page, int size) {
        return page * size;
    }

    public static String sort(String sort, Set<String> allowed, String defaultSort) {
        if (sort == null || sort.isBlank()) return defaultSort;
        String s = sort.trim();
        String[] parts = s.split(",");
        String field = parts[0].trim();
        String dir = parts.length > 1 ? parts[1].trim().toLowerCase() : "asc";
        if (!allowed.contains(field)) {
            throw new IllegalArgumentException("Ordenamiento no permitido: " + field);
        }
        if (!dir.equals("asc") && !dir.equals("desc")) dir = "asc";
        return field + " " + dir;
    }
}
