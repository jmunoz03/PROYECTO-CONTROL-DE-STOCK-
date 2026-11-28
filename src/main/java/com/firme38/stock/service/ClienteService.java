package com.firme38.stock.service;

import com.firme38.stock.dto.request.ClienteEstadoRequest;
import com.firme38.stock.dto.request.ClienteRequest;
import com.firme38.stock.dto.response.ClienteResponse;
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
public class ClienteService {
    private static final String SP_CREAR = "{CALL dbo.SP_CrearCliente(?, ?, ?, ?, ?, ?, ?, ?)}";
    private static final String SP_ACTUALIZAR = "{CALL dbo.SP_ActualizarCliente(?, ?, ?, ?, ?, ?, ?)}";
    private static final String SP_CAMBIAR_ESTADO = "{CALL dbo.SP_CambiarEstadoCliente(?, ?)}";
    private final JdbcTemplate jdbcTemplate;

    public ClienteService(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Transactional(readOnly = true)
    public List<ClienteResponse> listar(String q, Boolean soloActivos) {
        String qNorm = normalizarOpcional(q);
        String like = qNorm == null ? null : "%" + qNorm.toLowerCase() + "%";
        boolean solo = Boolean.TRUE.equals(soloActivos);
        String sql = """
                SELECT IdCliente, Nombre, Apellido, DNI, Email, Telefono, Direccion, Activo
                FROM dbo.Cliente
                WHERE (? IS NULL OR LOWER(Nombre) LIKE ? OR LOWER(Apellido) LIKE ? OR LOWER(DNI) LIKE ? OR LOWER(ISNULL(Telefono,'')) LIKE ? OR LOWER(ISNULL(Email,'')) LIKE ?)
                  AND (? = 0 OR Activo = 1)
                ORDER BY Apellido, Nombre, IdCliente
                """;
        return jdbcTemplate.query(sql, (rs, rn) -> new ClienteResponse(
                rs.getInt("IdCliente"), rs.getString("Nombre"), rs.getString("Apellido"), rs.getString("DNI"),
                rs.getString("Email"), rs.getString("Telefono"), rs.getString("Direccion"), rs.getInt("Activo")
        ), like, like, like, like, like, like, solo ? 1 : 0);
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(Integer id) {
        String sql = "SELECT IdCliente, Nombre, Apellido, DNI, Email, Telefono, Direccion, Activo FROM dbo.Cliente WHERE IdCliente = ?";
        List<ClienteResponse> list = jdbcTemplate.query(sql, (rs, rn) -> new ClienteResponse(
                rs.getInt("IdCliente"), rs.getString("Nombre"), rs.getString("Apellido"), rs.getString("DNI"),
                rs.getString("Email"), rs.getString("Telefono"), rs.getString("Direccion"), rs.getInt("Activo")
        ), id);
        if (list.isEmpty()) throw new ClienteNoEncontradoException(id);
        return list.get(0);
    }

    @Transactional
    public ClienteResponse crear(ClienteRequest r) {
        String nombre = req(r.getNombre(), "El nombre del cliente es obligatorio", 50, "El nombre no puede superar los 50 caracteres");
        String apellido = req(r.getApellido(), "El apellido del cliente es obligatorio", 50, "El apellido no puede superar los 50 caracteres");
        String dni = req(r.getDni(), "El DNI es obligatorio", 10, "El DNI no puede superar los 10 caracteres");
        String email = opt(r.getEmail(), 100, "El email no puede superar los 100 caracteres");
        String tel = opt(r.getTelefono(), 20, "El teléfono no puede superar los 20 caracteres");
        String dir = opt(r.getDireccion(), 150, "La dirección no puede superar los 150 caracteres");
        try {
            Integer id = jdbcTemplate.execute((ConnectionCallback<Integer>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CREAR)) {
                    cs.setString(1, nombre); cs.setString(2, apellido); cs.setString(3, dni);
                    setOpt(cs,4,email); setOpt(cs,5,tel); setOpt(cs,6,dir);
                    cs.setInt(7, 1); cs.registerOutParameter(8, Types.INTEGER);
                    cs.execute();
                    int out = cs.getInt(8); if (cs.wasNull() || out <= 0) throw new SQLException("No se recibió el ID del cliente creado");
                    return out;
                }
            });
            if (id == null) throw new IllegalStateException("No se pudo crear el cliente");
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public ClienteResponse actualizar(Integer id, ClienteRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de cliente es obligatorio");
        buscarPorId(id);
        String nombre = req(r.getNombre(), "El nombre del cliente es obligatorio", 50, "El nombre no puede superar los 50 caracteres");
        String apellido = req(r.getApellido(), "El apellido del cliente es obligatorio", 50, "El apellido no puede superar los 50 caracteres");
        String dni = req(r.getDni(), "El DNI es obligatorio", 10, "El DNI no puede superar los 10 caracteres");
        String email = opt(r.getEmail(), 100, "El email no puede superar los 100 caracteres");
        String tel = opt(r.getTelefono(), 20, "El teléfono no puede superar los 20 caracteres");
        String dir = opt(r.getDireccion(), 150, "La dirección no puede superar los 150 caracteres");
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ACTUALIZAR)) {
                    cs.setInt(1, id); cs.setString(2, nombre); cs.setString(3, apellido); cs.setString(4, dni);
                    setOpt(cs,5,email); setOpt(cs,6,tel); setOpt(cs,7,dir);
                    cs.execute(); return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public ClienteResponse cambiarEstado(Integer id, ClienteEstadoRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de cliente es obligatorio");
        if (r == null || r.getActivo() == null || (r.getActivo() != 0 && r.getActivo() != 1)) throw new IllegalArgumentException("El estado debe ser 0 o 1");
        buscarPorId(id);
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CAMBIAR_ESTADO)) {
                    cs.setInt(1, id); cs.setInt(2, r.getActivo()); cs.execute(); return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    private void setOpt(CallableStatement cs, int idx, String v) throws SQLException { if (v == null) cs.setNull(idx, Types.VARCHAR); else cs.setString(idx, v); }
    private String req(String v, String msgReq, int max, String msgMax) { if (v == null) throw new IllegalArgumentException(msgReq); String n=v.trim(); if (n.isEmpty()) throw new IllegalArgumentException(msgReq); if (n.length()>max) throw new IllegalArgumentException(msgMax); return n; }
    private String opt(String v, int max, String msgMax) { if (v==null) return null; String n=v.trim(); if(n.isEmpty()) return null; if(n.length()>max) throw new IllegalArgumentException(msgMax); return n; }
    private String normalizarOpcional(String value) { if (value == null) return null; String n = value.trim(); return n.isEmpty() ? null : n; }
    private RuntimeException map(DataAccessException ex) {
        String msg = extraer(ex); if (msg != null) { String n = msg.toLowerCase();
            if (msg.contains("55011") || n.contains("dni indicado") || n.contains("uq_cliente_dni")) return new ClienteDuplicadoException("Ya existe un cliente con el DNI indicado.");
            if (msg.contains("55012") || n.contains("cliente no encontrado")) return new ClienteNoEncontradoException(null);
            if (msg.matches(".*5500[1-9].*") || msg.contains("55010")) return new IllegalArgumentException(msg.replaceAll("^.*?550\\d\\d[,\\s]*","" ).trim());
            if (n.contains("duplicate") || n.contains("unique")) return new ClienteDuplicadoException("Ya existe un cliente con el DNI indicado.");
        } return ex;
    }
    private String extraer(Throwable ex) { Throwable t=ex; while(t!=null){ if(t instanceof SQLException s) return s.getMessage(); t=t.getCause(); } return ex.getMessage(); }

    public static class ClienteNoEncontradoException extends RuntimeException { public ClienteNoEncontradoException(Integer id) { super(id==null?"Cliente no encontrado.":"Cliente no encontrado con id: "+id); } }
    public static class ClienteDuplicadoException extends RuntimeException { public ClienteDuplicadoException(String message) { super(message); } }
}