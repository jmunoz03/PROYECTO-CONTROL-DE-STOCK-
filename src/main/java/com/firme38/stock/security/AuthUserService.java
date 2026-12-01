package com.firme38.stock.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthUserService implements UserDetailsService {

    private final JdbcTemplate jdbcTemplate;

    public AuthUserService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserPrincipal loadPrincipalById(Integer id) {
        String sql = """
                SELECT u.IdUsuario, u.NombreUsuario, u.Contrasena, u.Nombre, u.Apellido, u.Email, u.Activo,
                       r.Nombre AS Rol, u.IdRol
                FROM dbo.Usuario u
                INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
                WHERE u.IdUsuario = ?
                """;
        List<UserPrincipal> list = jdbcTemplate.query(sql, (rs, rn) -> new UserPrincipal(
                rs.getInt("IdUsuario"),
                rs.getString("NombreUsuario"),
                rs.getString("Contrasena"),
                rs.getString("Nombre"),
                rs.getString("Apellido"),
                rs.getString("Email"),
                rs.getString("Rol"),
                rs.getInt("IdRol"),
                rs.getInt("Activo") == 1
        ), id);
        return list.isEmpty() ? null : list.get(0);
    }

    public UserPrincipal loadPrincipalByUsername(String username) {
        String sql = """
                SELECT u.IdUsuario, u.NombreUsuario, u.Contrasena, u.Nombre, u.Apellido, u.Email, u.Activo,
                       r.Nombre AS Rol, u.IdRol
                FROM dbo.Usuario u
                INNER JOIN dbo.Rol r ON r.IdRol = u.IdRol
                WHERE UPPER(u.NombreUsuario) = UPPER(?) OR UPPER(u.Email) = UPPER(?)
                """;
        List<UserPrincipal> list = jdbcTemplate.query(sql, (rs, rn) -> new UserPrincipal(
                rs.getInt("IdUsuario"),
                rs.getString("NombreUsuario"),
                rs.getString("Contrasena"),
                rs.getString("Nombre"),
                rs.getString("Apellido"),
                rs.getString("Email"),
                rs.getString("Rol"),
                rs.getInt("IdRol"),
                rs.getInt("Activo") == 1
        ), username, username);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserPrincipal principal = loadPrincipalByUsername(username);
        if (principal == null) {
            throw new UsernameNotFoundException("Usuario no encontrado: " + username);
        }
        return principal;
    }
}
