package com.firme38.stock.service;

import com.firme38.stock.dto.response.UsuarioResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UsuarioService {

    private final JdbcTemplate jdbcTemplate;

    public UsuarioService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listarActivos() {
        String sql = """
                SELECT u.IdUsuario, u.NombreUsuario, u.Nombre, u.Apellido, r.Nombre AS Rol, u.Activo
                FROM dbo.Usuario u
                INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
                WHERE u.Activo = 1
                ORDER BY u.Apellido, u.Nombre, u.IdUsuario
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> new UsuarioResponse(
                rs.getInt("IdUsuario"),
                rs.getString("NombreUsuario"),
                rs.getString("Nombre"),
                rs.getString("Apellido"),
                rs.getString("Rol"),
                rs.getInt("Activo")
        ));
    }
}