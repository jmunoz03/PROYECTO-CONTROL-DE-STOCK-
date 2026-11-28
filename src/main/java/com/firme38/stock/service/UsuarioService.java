package com.firme38.stock.service;

import com.firme38.stock.dto.request.ResetContrasenaRequest;
import com.firme38.stock.dto.request.UsuarioEstadoRequest;
import com.firme38.stock.dto.request.UsuarioRequest;
import com.firme38.stock.dto.response.RolResponse;
import com.firme38.stock.dto.response.UsuarioResponse;
import com.firme38.stock.security.UserPrincipal;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Service
public class UsuarioService {

    private static final String SP_CREAR = "{CALL dbo.SP_CrearUsuario(?, ?, ?, ?, ?, ?, ?, ?)}";
    private static final String SP_ACTUALIZAR = "{CALL dbo.SP_ActualizarUsuario(?, ?, ?, ?, ?, ?)}";
    private static final String SP_ESTADO = "{CALL dbo.SP_CambiarEstadoUsuario(?, ?)}";
    private static final String SP_CONTRASENA = "{CALL dbo.SP_CambiarContrasenaUsuario(?, ?)}";

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar(String q, Boolean soloActivos) {
        String qNorm = norm(q);
        String like = qNorm == null ? null : "%" + qNorm.toLowerCase() + "%";
        boolean solo = Boolean.TRUE.equals(soloActivos);
        String sql = """
                SELECT u.IdUsuario, u.NombreUsuario, u.Nombre, u.Apellido, u.Email, r.Nombre AS Rol, u.IdRol, u.Activo
                FROM dbo.Usuario u
                INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
                WHERE (? IS NULL OR LOWER(u.NombreUsuario) LIKE ? OR LOWER(u.Nombre) LIKE ? OR LOWER(u.Apellido) LIKE ? OR LOWER(u.Email) LIKE ? OR LOWER(r.Nombre) LIKE ?)
                  AND (? = 0 OR u.Activo = 1)
                ORDER BY u.Apellido, u.Nombre, u.IdUsuario
                """;
        return jdbcTemplate.query(sql, (rs, rn) -> map(rs), like, like, like, like, like, like, solo ? 1 : 0);
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listarActivos() {
        return listar(null, true);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscarPorId(Integer id) {
        String sql = """
                SELECT u.IdUsuario, u.NombreUsuario, u.Nombre, u.Apellido, u.Email, r.Nombre AS Rol, u.IdRol, u.Activo
                FROM dbo.Usuario u
                INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
                WHERE u.IdUsuario = ?
                """;
        List<UsuarioResponse> list = jdbcTemplate.query(sql, (rs, rn) -> map(rs), id);
        if (list.isEmpty()) throw new UsuarioNoEncontradoException(id);
        return list.get(0);
    }

    @Transactional(readOnly = true)
    public List<RolResponse> listarRoles() {
        return jdbcTemplate.query("SELECT IdRol, Nombre, Descripcion FROM dbo.Rol ORDER BY IdRol",
                (rs, rn) -> new RolResponse(rs.getInt("IdRol"), rs.getString("Nombre"), rs.getString("Descripcion")));
    }

    @Transactional
    public UsuarioResponse crear(UsuarioRequest r) {
        String nu = req(r.nombreUsuario(), "El nombre de usuario es obligatorio", 50);
        String email = req(r.email(), "El email es obligatorio", 100);
        String nombre = req(r.nombre(), "El nombre es obligatorio", 50);
        String apellido = req(r.apellido(), "El apellido es obligatorio", 50);
        if (r.idRol() == null) throw new IllegalArgumentException("El rol es obligatorio.");
        String pass = r.contrasena() == null ? "" : r.contrasena();
        if (pass.length() < 8 || pass.length() > 72) throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        String hash = passwordEncoder.encode(pass);
        try {
            Integer id = jdbcTemplate.execute((ConnectionCallback<Integer>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CREAR)) {
                    cs.setString(1, nu); cs.setString(2, email); cs.setString(3, hash);
                    cs.setString(4, nombre); cs.setString(5, apellido); cs.setInt(6, r.idRol());
                    cs.setInt(7, 1); cs.registerOutParameter(8, Types.INTEGER);
                    cs.execute();
                    int out = cs.getInt(8);
                    if (cs.wasNull() || out <= 0) throw new SQLException("No se recibió ID de usuario creado");
                    return out;
                }
            });
            if (id == null) throw new IllegalStateException("No se pudo crear el usuario");
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public UsuarioResponse actualizar(Integer id, UsuarioRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de usuario es obligatorio");
        buscarPorId(id);
        String nu = req(r.nombreUsuario(), "El nombre de usuario es obligatorio", 50);
        String email = req(r.email(), "El email es obligatorio", 100);
        String nombre = req(r.nombre(), "El nombre es obligatorio", 50);
        String apellido = req(r.apellido(), "El apellido es obligatorio", 50);
        if (r.idRol() == null) throw new IllegalArgumentException("El rol es obligatorio.");
        Integer currentUserId = currentUserId();
        if (currentUserId != null && currentUserId.equals(id)) {
            UsuarioResponse actual = buscarPorId(id);
            if (!r.idRol().equals(actual.idRol())) {
                throw new IllegalArgumentException("No puede modificar su propio rol.");
            }
        }
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ACTUALIZAR)) {
                    cs.setInt(1, id); cs.setString(2, nu); cs.setString(3, email);
                    cs.setString(4, nombre); cs.setString(5, apellido); cs.setInt(6, r.idRol());
                    cs.execute();
                    return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    @Transactional
    public UsuarioResponse cambiarEstado(Integer id, UsuarioEstadoRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de usuario es obligatorio");
        if (r == null || r.activo() == null || (r.activo() != 0 && r.activo() != 1))
            throw new IllegalArgumentException("El estado debe ser 0 o 1");
        buscarPorId(id);
        Integer currentUserId = currentUserId();
        if (currentUserId != null && currentUserId.equals(id) && r.activo() == 0) {
            throw new IllegalArgumentException("No puede desactivar su propio usuario.");
        }
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_ESTADO)) {
                    cs.setInt(1, id); cs.setInt(2, r.activo()); cs.execute(); return null;
                }
            });
            return buscarPorId(id);
        } catch (DataAccessException ex) { throw map(ex); }
    }

    private Integer currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up) {
            return up.getId();
        }
        return null;
    }

    @Transactional
    public void resetContrasena(Integer id, ResetContrasenaRequest r) {
        if (id == null) throw new IllegalArgumentException("El ID de usuario es obligatorio");
        buscarPorId(id);
        String pass = r == null || r.nuevaContrasena() == null ? "" : r.nuevaContrasena();
        if (pass.length() < 8 || pass.length() > 72) throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        String hash = passwordEncoder.encode(pass);
        try {
            jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
                try (CallableStatement cs = con.prepareCall(SP_CONTRASENA)) {
                    cs.setInt(1, id); cs.setString(2, hash); cs.execute(); return null;
                }
            });
        } catch (DataAccessException ex) { throw map(ex); }
    }

    private UsuarioResponse map(java.sql.ResultSet rs) throws SQLException {
        return new UsuarioResponse(rs.getInt("IdUsuario"), rs.getString("NombreUsuario"), rs.getString("Nombre"),
                rs.getString("Apellido"), rs.getString("Email"), rs.getString("Rol"), rs.getInt("IdRol"), rs.getInt("Activo"));
    }
    private String norm(String v) { if (v == null) return null; String n = v.trim(); return n.isEmpty() ? null : n; }
    private String req(String v, String msg, int max) { if (v == null) throw new IllegalArgumentException(msg); String n=v.trim(); if(n.isEmpty()) throw new IllegalArgumentException(msg); if(n.length()>max) throw new IllegalArgumentException(msg+" (máx "+max+")."); return n; }
    private RuntimeException map(DataAccessException ex) {
        String msg = extraer(ex);
        if (msg != null) {
            String n = msg.toLowerCase();
            if (msg.contains("57012") || n.contains("nombre de usuario indicado")) return new UsuarioDuplicadoException("Ya existe un usuario con el nombre de usuario indicado.");
            if (msg.contains("57013") || n.contains("email indicado")) return new UsuarioDuplicadoException("Ya existe un usuario con el email indicado.");
            if (msg.contains("57015") || n.contains("usuario no encontrado")) return new UsuarioNoEncontradoException((Integer) null);
            if (msg.contains("57016") || msg.contains("57017") || n.contains("ultimo administrador")) return new IllegalArgumentException(limpiar(msg));
            if (msg.matches(".*570\\d\\d.*")) return new IllegalArgumentException(limpiar(msg));
            if (n.contains("duplicate") || n.contains("unique")) return new UsuarioDuplicadoException("Ya existe un usuario con datos duplicados.");
        }
        return ex;
    }
    private String extraer(Throwable ex) { Throwable t=ex; while(t!=null){ if(t instanceof SQLException s) return s.getMessage(); t=t.getCause(); } return ex.getMessage(); }
    private String limpiar(String msg) { return msg.replaceAll("^.*?570\\d\\d[,\\s]*","").trim(); }

    public static class UsuarioNoEncontradoException extends RuntimeException {
        public UsuarioNoEncontradoException(Integer id) { super(id==null?"Usuario no encontrado.":"Usuario no encontrado con id: "+id); }
    }
    public static class UsuarioDuplicadoException extends RuntimeException {
        public UsuarioDuplicadoException(String message) { super(message); }
    }
}
