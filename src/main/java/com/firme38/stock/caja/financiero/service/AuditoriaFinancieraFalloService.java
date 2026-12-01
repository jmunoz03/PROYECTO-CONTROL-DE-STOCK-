package com.firme38.stock.caja.financiero.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Registra fallos financieros en tabla separada con transacción independiente.
 * REQUIRES_NEW: persiste aunque la operación principal haga rollback.
 * No registra secretos, JWT, passwords ni payloads sensibles.
 */
@Service
public class AuditoriaFinancieraFalloService {

    private static final Logger log = LoggerFactory.getLogger(AuditoriaFinancieraFalloService.class);
    private final JdbcTemplate jdbcTemplate;

    public AuditoriaFinancieraFalloService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarFallo(Integer idUsuario, String operacion, String entidad, String idEntidad,
                               String claveIdempotencia, Integer codigoError, String detalleSeguro) {
        try {
            String op = recortar(operacion, 100);
            String ent = recortar(entidad, 100);
            String idEnt = recortar(idEntidad, 100);
            String clave = recortar(claveIdempotencia, 100);
            String detalle = sanearDetalle(detalleSeguro);
            jdbcTemplate.update("""
                    INSERT INTO dbo.AuditoriaFinancieraFallo
                        (IdUsuario, Operacion, Entidad, IdEntidad, ClaveIdempotencia, CodigoError, Resultado, Correlacion, DetalleSeguro)
                    VALUES (?, ?, ?, ?, ?, ?, 'ERROR', ?, ?)
                    """, idUsuario, op, ent, idEnt, clave, codigoError, UUID.randomUUID().toString(), detalle);
        } catch (Exception ex) {
            // Nunca ocultar el error original; solo loguear el fallo de auditoría.
            log.warn("No se pudo persistir AuditoriaFinancieraFallo para operacion={}", operacion, ex);
        }
    }

    private String recortar(String value, int max) {
        if (value == null) return null;
        String v = value.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

    private String sanearDetalle(String detalle) {
        if (detalle == null) return null;
        String v = detalle.replaceAll("(?i)(password|pwd|token|jwt|secret|authorization|bearer)\\s*[:=]\\s*[^,;\\s]+", "$1=[REDACTED]");
        v = v.replaceAll("[\\r\\n\\t]+", " ").trim();
        return recortar(v, 500);
    }
}
