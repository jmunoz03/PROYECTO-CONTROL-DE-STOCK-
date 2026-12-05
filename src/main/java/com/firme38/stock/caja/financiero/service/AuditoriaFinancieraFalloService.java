package com.firme38.stock.caja.financiero.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.CallableStatement;
import java.sql.Types;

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
            // La escritura se realiza via SP con EXECUTE AS OWNER: firme38_app tiene
            // db_denydatawriter y no posee INSERT directo sobre la tabla.
            jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
                try (CallableStatement cs = connection.prepareCall(
                        "{call dbo.SP_AuditoriaFinancieraFallo_Registrar(?,?,?,?,?,?,?)}")) {
                    if (idUsuario == null) cs.setNull(1, Types.INTEGER); else cs.setInt(1, idUsuario);
                    cs.setString(2, op);
                    if (ent == null) cs.setNull(3, Types.VARCHAR); else cs.setString(3, ent);
                    if (idEnt == null) cs.setNull(4, Types.VARCHAR); else cs.setString(4, idEnt);
                    if (clave == null) cs.setNull(5, Types.VARCHAR); else cs.setString(5, clave);
                    if (codigoError == null) cs.setNull(6, Types.INTEGER); else cs.setInt(6, codigoError);
                    if (detalle == null) cs.setNull(7, Types.VARCHAR); else cs.setString(7, detalle);
                    cs.execute();
                    return null;
                }
            });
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
