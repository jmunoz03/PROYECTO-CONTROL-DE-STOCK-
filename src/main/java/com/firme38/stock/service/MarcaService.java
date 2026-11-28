package com.firme38.stock.service;

import com.firme38.stock.dto.request.MarcaEstadoRequest;
import com.firme38.stock.dto.request.MarcaRequest;
import com.firme38.stock.dto.response.MarcaResponse;
import com.firme38.stock.repository.MarcaConteo;
import com.firme38.stock.repository.MarcaRepository;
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
public class MarcaService {
    private static final String SP_CREAR = "{CALL dbo.SP_CrearMarca(?, ?, ?)}";
    private static final String SP_ACTUALIZAR = "{CALL dbo.SP_ActualizarMarca(?, ?)}";
    private static final String SP_CAMBIAR_ESTADO = "{CALL dbo.SP_CambiarEstadoMarca(?, ?)}";
    private final MarcaRepository marcaRepository;
    private final JdbcTemplate jdbcTemplate;

    public MarcaService(MarcaRepository marcaRepository, JdbcTemplate jdbcTemplate) {
        this.marcaRepository = marcaRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<MarcaResponse> listar(String q, Boolean soloActivas) {
        String qNorm = normalizarOpcional(q);
        boolean solo = Boolean.TRUE.equals(soloActivas);
        return marcaRepository.listarConConteo(qNorm, solo).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public MarcaResponse buscarPorId(Integer id) {
        return marcaRepository.buscarConConteoPorId(id).map(this::toResponse)
                .orElseThrow(() -> new MarcaNoEncontradaException(id));
    }

    @Transactional
    public MarcaResponse crear(MarcaRequest request) {
        String nombre = normalizarRequerido(request.nombre(), "El nombre de la marca es obligatorio");
        if (nombre.length() > 50) throw new IllegalArgumentException("El nombre de la marca no puede superar los 50 caracteres");
        try {
            Integer id = jdbcTemplate.execute((ConnectionCallback<Integer>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CREAR)) {
                    cs.setString(1, nombre);
                    cs.setInt(2, 1);
                    cs.registerOutParameter(3, Types.INTEGER);
                    cs.execute();
                    int out = cs.getInt(3);
                    if (cs.wasNull() || out <= 0) throw new SQLException("No se recibió el ID de la marca creada");
                    return out;
                }
            });
            if (id == null) throw new IllegalStateException("No se pudo crear la marca");
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw mapDataAccess(ex); }
    }

    @Transactional
    public MarcaResponse actualizar(Integer id, MarcaRequest request) {
        if (id == null) throw new IllegalArgumentException("El ID de marca es obligatorio");
        String nombre = normalizarRequerido(request.nombre(), "El nombre de la marca es obligatorio");
        if (nombre.length() > 50) throw new IllegalArgumentException("El nombre de la marca no puede superar los 50 caracteres");
        marcaRepository.findById(id).orElseThrow(() -> new MarcaNoEncontradaException(id));
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ACTUALIZAR)) {
                    cs.setInt(1, id);
                    cs.setString(2, nombre);
                    cs.execute();
                    return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw mapDataAccess(ex); }
    }

    @Transactional
    public MarcaResponse cambiarEstado(Integer id, MarcaEstadoRequest request) {
        if (id == null) throw new IllegalArgumentException("El ID de marca es obligatorio");
        if (request == null || request.getActivo() == null || (request.getActivo() != 0 && request.getActivo() != 1))
            throw new IllegalArgumentException("El estado debe ser 0 o 1");
        marcaRepository.findById(id).orElseThrow(() -> new MarcaNoEncontradaException(id));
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
        } catch (DataAccessException ex) { throw mapDataAccess(ex); }
    }

    private MarcaResponse toResponse(MarcaConteo c) {
        return new MarcaResponse(c.getId(), c.getNombre(), c.getActivo(), c.getCantidadProductos());
    }

    private RuntimeException mapDataAccess(DataAccessException ex) {
        String msg = extraerMensajeSql(ex);
        if (msg != null) {
            String n = msg.toLowerCase();
            if (msg.contains("54004") || n.contains("ya existe una marca")) return new MarcaDuplicadaException("Ya existe una marca con el nombre indicado.");
            if (msg.contains("54005") || n.contains("marca no encontrada")) return new MarcaNoEncontradaException(null);
            if (msg.contains("54001") || msg.contains("54002") || msg.contains("54003")) return new IllegalArgumentException(limpiarMsg(msg));
        }
        return ex;
    }

    private String extraerMensajeSql(Throwable ex) { Throwable t = ex; while (t != null) { if (t instanceof SQLException s) return s.getMessage(); t = t.getCause(); } return ex.getMessage(); }
    private String limpiarMsg(String msg) { return msg.replaceAll("^.*?5[456]00\\d[,\\s]*", "").trim(); }
    private String normalizarRequerido(String value, String msg) { if (value == null) throw new IllegalArgumentException(msg); String n = value.trim(); if (n.isEmpty()) throw new IllegalArgumentException(msg); return n; }
    private String normalizarOpcional(String value) { if (value == null) return null; String n = value.trim(); return n.isEmpty() ? null : n; }

    public static class MarcaNoEncontradaException extends RuntimeException { public MarcaNoEncontradaException(Integer id) { super(id == null ? "Marca no encontrada." : "Marca no encontrada con id: " + id); } }
    public static class MarcaDuplicadaException extends RuntimeException { public MarcaDuplicadaException(String message) { super(message); } }
}