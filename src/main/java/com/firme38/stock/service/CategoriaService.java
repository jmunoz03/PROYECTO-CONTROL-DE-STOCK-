package com.firme38.stock.service;

import com.firme38.stock.dto.request.CategoriaEstadoRequest;
import com.firme38.stock.dto.request.CategoriaRequest;
import com.firme38.stock.dto.response.CategoriaResponse;
import com.firme38.stock.repository.CategoriaConteo;
import com.firme38.stock.repository.CategoriaRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Service
public class CategoriaService {

    private static final String SP_CREAR = "{CALL dbo.SP_CrearCategoria(?, ?, ?, ?)}";
    private static final String SP_ACTUALIZAR = "{CALL dbo.SP_ActualizarCategoria(?, ?, ?)}";
    private static final String SP_CAMBIAR_ESTADO = "{CALL dbo.SP_CambiarEstadoCategoria(?, ?)}";

    private final CategoriaRepository categoriaRepository;
    private final JdbcTemplate jdbcTemplate;

    public CategoriaService(CategoriaRepository categoriaRepository, JdbcTemplate jdbcTemplate) {
        this.categoriaRepository = categoriaRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listar(String q, Boolean soloActivas) {
        String qNorm = normalizarOpcional(q);
        boolean solo = Boolean.TRUE.equals(soloActivas);
        return categoriaRepository.listarConConteo(qNorm, solo)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoriaResponse buscarPorId(Integer id) {
        return categoriaRepository.buscarConConteoPorId(id)
                .map(this::toResponse)
                .orElseThrow(() -> new CategoriaNoEncontradaException(id));
    }

    @Transactional
    public CategoriaResponse crear(CategoriaRequest request) {
        String nombre = normalizarRequerido(request.getNombre(), "El nombre de la categoría es obligatorio");
        if (nombre.length() > 50) throw new IllegalArgumentException("El nombre de la categoría no puede superar los 50 caracteres");
        String descripcion = normalizarOpcional(request.getDescripcion());
        if (descripcion != null && descripcion.length() > 200) throw new IllegalArgumentException("La descripción de la categoría no puede superar los 200 caracteres");

        try {
            Integer id = jdbcTemplate.execute((ConnectionCallback<Integer>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CREAR)) {
                    cs.setString(1, nombre);
                    if (descripcion == null) cs.setNull(2, Types.VARCHAR); else cs.setString(2, descripcion);
                    cs.setInt(3, 1);
                    cs.registerOutParameter(4, Types.INTEGER);
                    cs.execute();
                    int out = cs.getInt(4);
                    if (cs.wasNull() || out <= 0) throw new SQLException("No se recibió el ID de la categoría creada");
                    return out;
                }
            });
            if (id == null) throw new IllegalStateException("No se pudo crear la categoría");
            return buscarPorId(id);
        } catch (DataAccessException ex) {
            throw mapDataAccess(ex);
        }
    }

    @Transactional
    public CategoriaResponse actualizar(Integer id, CategoriaRequest request) {
        if (id == null) throw new IllegalArgumentException("El ID de categoría es obligatorio");
        String nombre = normalizarRequerido(request.getNombre(), "El nombre de la categoría es obligatorio");
        if (nombre.length() > 50) throw new IllegalArgumentException("El nombre de la categoría no puede superar los 50 caracteres");
        String descripcion = normalizarOpcional(request.getDescripcion());
        if (descripcion != null && descripcion.length() > 200) throw new IllegalArgumentException("La descripción de la categoría no puede superar los 200 caracteres");

        // asegurar 404 claro si no existe
        categoriaRepository.findById(id).orElseThrow(() -> new CategoriaNoEncontradaException(id));

        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ACTUALIZAR)) {
                    cs.setInt(1, id);
                    cs.setString(2, nombre);
                    if (descripcion == null) cs.setNull(3, Types.VARCHAR); else cs.setString(3, descripcion);
                    cs.execute();
                    return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) {
            throw mapDataAccess(ex);
        }
    }

    @Transactional
    public CategoriaResponse cambiarEstado(Integer id, CategoriaEstadoRequest request) {
        if (id == null) throw new IllegalArgumentException("El ID de categoría es obligatorio");
        if (request == null || request.getActivo() == null || (request.getActivo() != 0 && request.getActivo() != 1)) {
            throw new IllegalArgumentException("El estado debe ser 0 o 1");
        }
        categoriaRepository.findById(id).orElseThrow(() -> new CategoriaNoEncontradaException(id));

        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CAMBIAR_ESTADO)) {
                    cs.setInt(1, id);
                    cs.setInt(2, request.getActivo());
                    cs.execute();
                    return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) {
            throw mapDataAccess(ex);
        }
    }

    private CategoriaResponse toResponse(CategoriaConteo c) {
        return CategoriaResponse.builder()
                .id(c.getId())
                .nombre(c.getNombre())
                .descripcion(c.getDescripcion())
                .activo(c.getActivo())
                .cantidadProductos(c.getCantidadProductos())
                .build();
    }

    private RuntimeException mapDataAccess(DataAccessException ex) {
        String msg = extraerMensajeSql(ex);
        if (msg != null) {
            String n = msg.toLowerCase();
            if (msg.contains("53005") || n.contains("ya existe una categoría") || n.contains("ya existe una categoria")) {
                return new CategoriaDuplicadaException("Ya existe una categoría con el nombre indicado.");
            }
            if (msg.contains("53006") || n.contains("categoría no encontrada") || n.contains("categoria no encontrada")) {
                return new CategoriaNoEncontradaException((Integer) null);
            }
            if (msg.contains("53001") || msg.contains("53002") || msg.contains("53003") || msg.contains("53004")) {
                return new IllegalArgumentException(msg.replaceAll("^.*?5300\\d[,\\s]*", "").replace("El nombre de la categor�a", "El nombre de la categoría").replace("descripci�n", "descripción").replace("categor�a", "categoría").trim());
            }
            if (n.contains("duplicate") || n.contains("unique") || n.contains("uq_categoria_nombre")) {
                return new CategoriaDuplicadaException("Ya existe una categoría con el nombre indicado.");
            }
        }
        return ex;
    }

    private String extraerMensajeSql(Throwable ex) {
        Throwable t = ex;
        while (t != null) {
            if (t instanceof SQLException sqlEx) return sqlEx.getMessage();
            t = t.getCause();
        }
        return ex.getMessage();
    }

    private String normalizarRequerido(String value, String msg) {
        if (value == null) throw new IllegalArgumentException(msg);
        String n = value.trim();
        if (n.isEmpty()) throw new IllegalArgumentException(msg);
        return n;
    }

    private String normalizarOpcional(String value) {
        if (value == null) return null;
        String n = value.trim();
        return n.isEmpty() ? null : n;
    }

    public static class CategoriaNoEncontradaException extends RuntimeException {
        public CategoriaNoEncontradaException(Integer id) {
            super(id == null ? "Categoría no encontrada." : "Categoría no encontrada con id: " + id);
        }
    }

    public static class CategoriaDuplicadaException extends RuntimeException {
        public CategoriaDuplicadaException(String message) { super(message); }
    }
}