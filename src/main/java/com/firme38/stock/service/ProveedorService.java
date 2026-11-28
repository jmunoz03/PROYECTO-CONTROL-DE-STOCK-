package com.firme38.stock.service;

import com.firme38.stock.dto.request.ProveedorEstadoRequest;
import com.firme38.stock.dto.request.ProveedorRequest;
import com.firme38.stock.dto.response.ProveedorResponse;
import com.firme38.stock.repository.ProveedorConteo;
import com.firme38.stock.repository.ProveedorRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.*;
import java.util.List;

@Service
public class ProveedorService {
    private static final String SP_CREAR = "{CALL dbo.SP_CrearProveedor(?, ?, ?, ?, ?, ?, ?)}";
    private static final String SP_ACTUALIZAR = "{CALL dbo.SP_ActualizarProveedor(?, ?, ?, ?, ?, ?)}";
    private static final String SP_CAMBIAR_ESTADO = "{CALL dbo.SP_CambiarEstadoProveedor(?, ?)}";
    private final ProveedorRepository proveedorRepository;
    private final JdbcTemplate jdbcTemplate;

    public ProveedorService(ProveedorRepository proveedorRepository, JdbcTemplate jdbcTemplate) {
        this.proveedorRepository = proveedorRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<ProveedorResponse> listar(String q, Boolean soloActivos) {
        String qNorm = normalizarOpcional(q);
        int solo = Boolean.TRUE.equals(soloActivos) ? 1 : 0;
        return proveedorRepository.listarConConteo(qNorm, solo).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ProveedorResponse buscarPorId(Integer id) {
        return proveedorRepository.buscarConConteoPorId(id).map(this::toResponse)
                .orElseThrow(() -> new ProveedorNoEncontradoException(id));
    }

    @Transactional
    public ProveedorResponse crear(ProveedorRequest r) {
        String rsoc = req(r.getRazonSocial(), "La razón social es obligatoria", 100, "La razón social no puede superar los 100 caracteres");
        String cuit = req(r.getCuit(), "El CUIT es obligatorio", 13, "El CUIT no puede superar los 13 caracteres");
        String tel = opt(r.getTelefono(), 20, "El teléfono no puede superar los 20 caracteres");
        String email = opt(r.getEmail(), 100, "El email no puede superar los 100 caracteres");
        String dir = opt(r.getDireccion(), 150, "La dirección no puede superar los 150 caracteres");
        try {
            Integer id = jdbcTemplate.execute((ConnectionCallback<Integer>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CREAR)) {
                    cs.setString(1, rsoc); cs.setString(2, cuit); setOpt(cs,3,tel); setOpt(cs,4,email); setOpt(cs,5,dir);
                    cs.setInt(6,1); cs.registerOutParameter(7, Types.INTEGER);
                    cs.execute(); int out = cs.getInt(7); if (cs.wasNull() || out <= 0) throw new SQLException("No se recibió el ID del proveedor creado"); return out;
                }
            });
            if (id == null) throw new IllegalStateException("No se pudo crear el proveedor");
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public ProveedorResponse actualizar(Integer id, ProveedorRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de proveedor es obligatorio");
        proveedorRepository.findById(id).orElseThrow(() -> new ProveedorNoEncontradoException(id));
        String rsoc = req(r.getRazonSocial(), "La razón social es obligatoria", 100, "La razón social no puede superar los 100 caracteres");
        String cuit = req(r.getCuit(), "El CUIT es obligatorio", 13, "El CUIT no puede superar los 13 caracteres");
        String tel = opt(r.getTelefono(), 20, "El teléfono no puede superar los 20 caracteres");
        String email = opt(r.getEmail(), 100, "El email no puede superar los 100 caracteres");
        String dir = opt(r.getDireccion(), 150, "La dirección no puede superar los 150 caracteres");
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ACTUALIZAR)) {
                    cs.setInt(1,id); cs.setString(2,rsoc); cs.setString(3,cuit); setOpt(cs,4,tel); setOpt(cs,5,email); setOpt(cs,6,dir);
                    cs.execute(); return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public ProveedorResponse cambiarEstado(Integer id, ProveedorEstadoRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de proveedor es obligatorio");
        if (r == null || r.getActivo() == null || (r.getActivo() != 0 && r.getActivo() != 1)) throw new IllegalArgumentException("El estado debe ser 0 o 1");
        proveedorRepository.findById(id).orElseThrow(() -> new ProveedorNoEncontradoException(id));
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CAMBIAR_ESTADO)) { cs.setInt(1,id); cs.setInt(2,r.getActivo()); cs.execute(); return null; }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    private ProveedorResponse toResponse(ProveedorConteo c) {
        return new ProveedorResponse(c.getId(), c.getRazonSocial(), c.getCuit(), c.getTelefono(), c.getEmail(), c.getDireccion(), c.getActivo(), c.getCantidadCompras());
    }
    private void setOpt(CallableStatement cs, int idx, String v) throws SQLException { if (v == null) cs.setNull(idx, Types.VARCHAR); else cs.setString(idx, v); }
    private String req(String v, String msgReq, int max, String msgMax) { if (v==null) throw new IllegalArgumentException(msgReq); String n=v.trim(); if(n.isEmpty()) throw new IllegalArgumentException(msgReq); if(n.length()>max) throw new IllegalArgumentException(msgMax); return n; }
    private String opt(String v, int max, String msgMax) { if (v==null) return null; String n=v.trim(); if(n.isEmpty()) return null; if(n.length()>max) throw new IllegalArgumentException(msgMax); return n; }
    private String normalizarOpcional(String value) { if (value == null) return null; String n = value.trim(); return n.isEmpty() ? null : n; }
    private RuntimeException map(DataAccessException ex) {
        String msg = extraer(ex); if (msg != null) { String n = msg.toLowerCase();
            if (msg.contains("56009") || n.contains("cuit indicado")) return new ProveedorDuplicadoException("Ya existe un proveedor con el CUIT indicado.");
            if (msg.contains("56010") || n.contains("proveedor no encontrado")) return new ProveedorNoEncontradoException((Integer) null);
            if (msg.matches(".*5600[1-8].*")) return new IllegalArgumentException(msg.replaceAll("^.*?560\\d\\d[,\\s]*","" ).trim());
            if (n.contains("duplicate") || n.contains("unique")) return new ProveedorDuplicadoException("Ya existe un proveedor con el CUIT indicado.");
        } return ex;
    }
    private String extraer(Throwable ex) { Throwable t=ex; while(t!=null){ if(t instanceof SQLException s) return s.getMessage(); t=t.getCause(); } return ex.getMessage(); }

    public static class ProveedorNoEncontradoException extends RuntimeException {
        public ProveedorNoEncontradoException(Integer id) { super(id==null?"Proveedor no encontrado.":"Proveedor no encontrado con id: " + id); }
        public ProveedorNoEncontradoException(String message) { super(message); }
    }
    public static class ProveedorDuplicadoException extends RuntimeException { public ProveedorDuplicadoException(String message) { super(message); } }
}