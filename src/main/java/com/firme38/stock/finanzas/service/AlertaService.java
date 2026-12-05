package com.firme38.stock.finanzas.service;

import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.RevisarAlertaRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.firme38.stock.finanzas.service.FinanzasJdbc.*;

/**
 * Alertas y control de inconsistencias (Etapa 10.4.4).
 * La generacion es explicita y auditable; los GET nunca escriben.
 */
@Service
public class AlertaService {

    private static final int MAX_PAGE_SIZE = 100;

    private final JdbcTemplate jdbcTemplate;

    public AlertaService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public AlertasResumenDTO listar(String estado, String prioridad, String tipo, int page, int size) {
        int pagina = normalizarPagina(page, size);
        List<Object> args = new ArrayList<>();
        StringBuilder filtro = new StringBuilder(" WHERE 1 = 1 ");
        if (hasText(estado)) {
            filtro.append(" AND Estado = ? ");
            args.add(estado.trim().toUpperCase());
        }
        if (hasText(prioridad)) {
            filtro.append(" AND Prioridad = ? ");
            args.add(prioridad.trim().toUpperCase());
        }
        if (hasText(tipo)) {
            filtro.append(" AND Tipo = ? ");
            args.add(tipo.trim().toUpperCase());
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.AlertaSistema" + filtro, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pagina * size);
        pageArgs.add(size);
        List<AlertaDTO> items = jdbcTemplate.query(
                "SELECT IdAlerta, Tipo, Prioridad, Entidad, IdEntidad, Titulo, Detalle, Estado, ClaveUnica, " +
                        "FechaCreacion, IdUsuarioRevision, FechaRevision, ObservacionRevision " +
                        "FROM dbo.AlertaSistema" + filtro +
                        " ORDER BY CASE Prioridad WHEN 'CRITICA' THEN 0 WHEN 'ADVERTENCIA' THEN 1 ELSE 2 END, " +
                        "FechaCreacion DESC, IdAlerta DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                alertaMapper(), pageArgs.toArray());

        Map<String, Object> resumen = jdbcTemplate.query(
                "SELECT " +
                        "ISNULL(SUM(CASE WHEN Estado = 'NUEVA' THEN 1 ELSE 0 END), 0) AS Nuevas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'NUEVA' AND Prioridad = 'CRITICA' THEN 1 ELSE 0 END), 0) AS Criticas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'NUEVA' AND Prioridad = 'ADVERTENCIA' THEN 1 ELSE 0 END), 0) AS Advertencias, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'NUEVA' AND Prioridad = 'INFORMATIVA' THEN 1 ELSE 0 END), 0) AS Informativas, " +
                        "ISNULL(SUM(CASE WHEN Estado = 'REVISADA' THEN 1 ELSE 0 END), 0) AS Revisadas " +
                        "FROM dbo.AlertaSistema",
                rs -> {
                    Map<String, Object> resultado = new java.util.LinkedHashMap<>();
                    if (rs.next()) {
                        resultado.put("nuevas", rs.getLong("Nuevas"));
                        resultado.put("criticas", rs.getLong("Criticas"));
                        resultado.put("advertencias", rs.getLong("Advertencias"));
                        resultado.put("informativas", rs.getLong("Informativas"));
                        resultado.put("revisadas", rs.getLong("Revisadas"));
                    }
                    return resultado;
                });

        return new AlertasResumenDTO(
                ((Number) resumen.getOrDefault("nuevas", 0L)).longValue(),
                ((Number) resumen.getOrDefault("criticas", 0L)).longValue(),
                ((Number) resumen.getOrDefault("advertencias", 0L)).longValue(),
                ((Number) resumen.getOrDefault("informativas", 0L)).longValue(),
                ((Number) resumen.getOrDefault("revisadas", 0L)).longValue(),
                PageResponse.of(items, pagina, size, total == null ? 0 : total));
    }

    @Transactional
    public OperacionResponse generar(Integer idUsuario) {
        Integer insertadas = call(jdbcTemplate, "{call dbo.SP_Fin_Alertas_Generar(?,?)}",
                List.of(p(Types.INTEGER, idUsuario)),
                Map.of(2, Types.INTEGER),
                cs -> cs.getInt(2));
        return new OperacionResponse("AlertaSistema", null,
                "Alertas generadas: " + insertadas + ".", "OK");
    }

    @Transactional
    public OperacionResponse revisar(Long id, RevisarAlertaRequest request, Integer idUsuario) {
        Integer existe = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.AlertaSistema WHERE IdAlerta = ?", Integer.class, id);
        if (existe == null || existe == 0) {
            throw new FinanzasNotFoundException("La alerta " + id + " no existe.");
        }
        call(jdbcTemplate, "{call dbo.SP_Fin_Alerta_Revisar(?,?,?)}",
                List.of(p(Types.BIGINT, id),
                        p(Types.VARCHAR, trim(request.observacion())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("AlertaSistema", id, "Alerta revisada.", "REVISADA");
    }

    private RowMapper<AlertaDTO> alertaMapper() {
        return (rs, i) -> new AlertaDTO(
                rs.getLong("IdAlerta"), rs.getString("Tipo"), rs.getString("Prioridad"),
                rs.getString("Entidad"), rs.getString("IdEntidad"), rs.getString("Titulo"),
                rs.getString("Detalle"), rs.getString("Estado"), rs.getString("ClaveUnica"),
                ldt(rs.getTimestamp("FechaCreacion")),
                (Integer) rs.getObject("IdUsuarioRevision"), ldt(rs.getTimestamp("FechaRevision")),
                rs.getString("ObservacionRevision"));
    }

    private static int normalizarPagina(int page, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("El tamano de pagina debe estar entre 1 y " + MAX_PAGE_SIZE + ".");
        }
        if (page < 0) {
            throw new IllegalArgumentException("El numero de pagina no puede ser negativo.");
        }
        return page;
    }
}
