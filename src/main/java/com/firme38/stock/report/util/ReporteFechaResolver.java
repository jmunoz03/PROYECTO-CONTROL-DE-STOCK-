package com.firme38.stock.report.util;

import java.time.*;
import java.time.format.DateTimeParseException;

public final class ReporteFechaResolver {

    public static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private ReporteFechaResolver() {}

    public record Rango(LocalDate desde, LocalDate hasta) {}

    public static Rango resolver(String periodo, String desde, String hasta) {
        LocalDate hoy = LocalDate.now(ARGENTINA);
        if (periodo != null && !periodo.isBlank()) {
            return switch (periodo.trim().toUpperCase()) {
                case "HOY" -> new Rango(hoy, hoy);
                case "AYER" -> { LocalDate a = hoy.minusDays(1); yield new Rango(a, a); }
                case "ULTIMOS_7_DIAS" -> new Rango(hoy.minusDays(6), hoy);
                case "ULTIMOS_30_DIAS" -> new Rango(hoy.minusDays(29), hoy);
                case "ESTA_SEMANA" -> {
                    LocalDate inicio = hoy.with(DayOfWeek.MONDAY);
                    yield new Rango(inicio, hoy);
                }
                case "SEMANA_ANTERIOR" -> {
                    LocalDate inicioEsta = hoy.with(DayOfWeek.MONDAY);
                    LocalDate inicioAnt = inicioEsta.minusWeeks(1);
                    LocalDate finAnt = inicioEsta.minusDays(1);
                    yield new Rango(inicioAnt, finAnt);
                }
                case "ESTE_MES" -> new Rango(hoy.withDayOfMonth(1), hoy);
                case "MES_ANTERIOR" -> {
                    LocalDate primeroMesAnt = hoy.minusMonths(1).withDayOfMonth(1);
                    LocalDate finMesAnt = hoy.withDayOfMonth(1).minusDays(1);
                    yield new Rango(primeroMesAnt, finMesAnt);
                }
                case "ESTE_ANIO", "ESTE_AÑO" -> new Rango(hoy.withDayOfYear(1), hoy);
                case "PERSONALIZADO" -> parseDesdeHasta(desde, hasta, hoy);
                default -> parseDesdeHasta(desde, hasta, hoy);
            };
        }
        return parseDesdeHasta(desde, hasta, hoy);
    }

    private static Rango parseDesdeHasta(String desde, String hasta, LocalDate hoy) {
        LocalDate d = parseDate(desde);
        LocalDate h = parseDate(hasta);
        if (d == null && h == null) {
            return new Rango(hoy.withDayOfMonth(1), hoy); // default mes actual
        }
        if (d == null) d = h;
        if (h == null) h = hoy;
        if (d.isAfter(h)) {
            throw new IllegalArgumentException("La fecha 'desde' no puede ser posterior a 'hasta'.");
        }
        return new Rango(d, h);
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Fecha inválida: " + value + ". Use formato YYYY-MM-DD.");
        }
    }

    public static LocalDateTime inicioDia(LocalDate date) {
        return date.atStartOfDay();
    }

    public static LocalDateTime finDiaExclusivo(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }
}
