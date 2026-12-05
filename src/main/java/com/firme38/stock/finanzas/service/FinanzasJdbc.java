package com.firme38.stock.finanzas.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Utilidades JDBC compartidas por los servicios de la Etapa 10.4.
 * Mantiene el mismo patron de llamadas a procedimientos almacenados que 10.2/10.3.
 */
final class FinanzasJdbc {

    private FinanzasJdbc() {
    }

    record Param(int type, Object value) {
    }

    static Param p(int type, Object value) {
        return new Param(type, value);
    }

    @FunctionalInterface
    interface OutputReader<T> {
        T read(CallableStatement cs) throws SQLException;
    }

    static <T> T call(JdbcTemplate jdbc, String sql, List<Param> params,
                      Map<Integer, Integer> outs, OutputReader<T> reader) {
        return jdbc.execute((ConnectionCallback<T>) connection -> {
            try (CallableStatement cs = connection.prepareCall(sql)) {
                int indice = 1;
                for (Param param : params) {
                    if (param.value() == null) {
                        cs.setNull(indice, param.type());
                    } else {
                        cs.setObject(indice, param.value(), param.type());
                    }
                    indice++;
                }
                for (Map.Entry<Integer, Integer> out : outs.entrySet()) {
                    cs.registerOutParameter(out.getKey(), out.getValue());
                }
                cs.execute();
                return reader.read(cs);
            }
        });
    }

    static void call(JdbcTemplate jdbc, String sql, List<Param> params) {
        call(jdbc, sql, params, Map.of(), cs -> null);
    }

    static LocalDateTime ldt(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    static LocalDate ld(java.sql.Date date) {
        return date == null ? null : date.toLocalDate();
    }

    static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    static String json(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("No se pudo preparar el contenido del extracto.", e);
        }
    }

    static String trim(String value) {
        return value == null ? null : value.trim();
    }

    static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
