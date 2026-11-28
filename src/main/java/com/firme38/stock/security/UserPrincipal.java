package com.firme38.stock.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class UserPrincipal implements UserDetails {
    private final Integer id;
    private final String username;
    private final String passwordHash;
    private final String nombre;
    private final String apellido;
    private final String email;
    private final String rol;
    private final Integer idRol;
    private final boolean activo;

    public UserPrincipal(Integer id, String username, String passwordHash, String nombre, String apellido,
                         String email, String rol, Integer idRol, boolean activo) {
        this.id = id; this.username = username; this.passwordHash = passwordHash; this.nombre = nombre;
        this.apellido = apellido; this.email = email; this.rol = rol; this.idRol = idRol; this.activo = activo;
    }

    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public String getApellido() { return apellido; }
    public String getEmail() { return email; }
    public String getRol() { return rol; }
    public Integer getIdRol() { return idRol; }
    public boolean isActivo() { return activo; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol.toUpperCase()));
    }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return username; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return activo; }
}
