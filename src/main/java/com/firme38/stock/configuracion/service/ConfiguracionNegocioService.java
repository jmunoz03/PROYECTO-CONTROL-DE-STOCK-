package com.firme38.stock.configuracion.service;

import com.firme38.stock.configuracion.dto.ConfiguracionNegocioDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ConfiguracionNegocioService {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<ConfiguracionNegocioDTO> MAPPER = (rs, rn) -> new ConfiguracionNegocioDTO(
            rs.getInt("IdConfiguracion"),
            rs.getString("NombreComercial"),
            rs.getString("RazonSocial"),
            rs.getString("CUIT"),
            rs.getString("Direccion"),
            rs.getString("Telefono"),
            rs.getString("EmailComercial"),
            rs.getString("LogoUrl"),
            rs.getString("Moneda"),
            rs.getString("ZonaHoraria"),
            (Integer) rs.getObject("UmbralStockBajo"),
            rs.getString("TextoComprobantes"),
            rs.getString("PreferenciasReportes"),
            rs.getTimestamp("FechaCreacion") != null ? rs.getTimestamp("FechaCreacion").toLocalDateTime() : null,
            rs.getTimestamp("FechaModificacion") != null ? rs.getTimestamp("FechaModificacion").toLocalDateTime() : null,
            (Integer) rs.getObject("UsuarioModificacionId"),
            rs.getString("UsuarioModificacionNombre")
    );

    private static final String SELECT_BASE = "SELECT c.IdConfiguracion,c.NombreComercial,c.RazonSocial,c.CUIT,c.Direccion,c.Telefono,c.EmailComercial,c.LogoUrl,c.Moneda,c.ZonaHoraria,c.UmbralStockBajo,c.TextoComprobantes,c.PreferenciasReportes,c.FechaCreacion,c.FechaModificacion,c.UsuarioModificacionId, " +
            "CASE WHEN u.IdUsuario IS NULL THEN NULL ELSE CONCAT(u.Nombre,' ',u.Apellido) END AS UsuarioModificacionNombre " +
            "FROM dbo.ConfiguracionNegocio c LEFT JOIN dbo.Usuario u ON u.IdUsuario=c.UsuarioModificacionId ";

    public ConfiguracionNegocioService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public ConfiguracionNegocioDTO obtenerActual() {
        List<ConfiguracionNegocioDTO> list = jdbcTemplate.query(SELECT_BASE + "ORDER BY c.FechaModificacion DESC, c.IdConfiguracion DESC", MAPPER);
        if (list.isEmpty()) {
            return defaultConfig();
        }
        return list.get(0);
    }

    @Transactional(readOnly = true)
    public Optional<ConfiguracionNegocioDTO> obtenerPorId(int id) {
        List<ConfiguracionNegocioDTO> list = jdbcTemplate.query(SELECT_BASE + "WHERE c.IdConfiguracion = ?", MAPPER, id);
        return list.stream().findFirst();
    }

    @Transactional
    public ConfiguracionNegocioDTO guardar(ConfiguracionNegocioDTO dto, Integer usuarioId) {
        validar(dto);
        List<Integer> ids = jdbcTemplate.query("SELECT TOP 1 IdConfiguracion FROM dbo.ConfiguracionNegocio ORDER BY FechaModificacion DESC, IdConfiguracion DESC", (rs, rn) -> rs.getInt(1));
        LocalDateTime now = LocalDateTime.now();
        if (ids.isEmpty()) {
            jdbcTemplate.update("INSERT INTO dbo.ConfiguracionNegocio (NombreComercial,RazonSocial,CUIT,Direccion,Telefono,EmailComercial,LogoUrl,Moneda,ZonaHoraria,UmbralStockBajo,TextoComprobantes,PreferenciasReportes,FechaCreacion,FechaModificacion,UsuarioModificacionId) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    n(dto.nombreComercial()), n(dto.razonSocial()), n(dto.cuit()), n(dto.direccion()), n(dto.telefono()), n(dto.emailComercial()), n(dto.logoUrl()),
                    n(dto.moneda()), n(dto.zonaHoraria()), dto.umbralStockBajo(), n(dto.textoComprobantes()), n(dto.preferenciasReportes()),
                    Timestamp.valueOf(now), Timestamp.valueOf(now), usuarioId);
        } else {
            Integer id = ids.get(0);
            jdbcTemplate.update("UPDATE dbo.ConfiguracionNegocio SET NombreComercial=?,RazonSocial=?,CUIT=?,Direccion=?,Telefono=?,EmailComercial=?,LogoUrl=?,Moneda=?,ZonaHoraria=?,UmbralStockBajo=?,TextoComprobantes=?,PreferenciasReportes=?,FechaModificacion=?,UsuarioModificacionId=? WHERE IdConfiguracion=?",
                    n(dto.nombreComercial()), n(dto.razonSocial()), n(dto.cuit()), n(dto.direccion()), n(dto.telefono()), n(dto.emailComercial()), n(dto.logoUrl()),
                    n(dto.moneda()), n(dto.zonaHoraria()), dto.umbralStockBajo(), n(dto.textoComprobantes()), n(dto.preferenciasReportes()),
                    Timestamp.valueOf(now), usuarioId, id);
        }
        return obtenerActual();
    }

    private void validar(ConfiguracionNegocioDTO dto) {
        if (dto.nombreComercial() == null || dto.nombreComercial().trim().isEmpty()) throw new IllegalArgumentException("El nombre comercial es obligatorio.");
        if (dto.moneda() == null || dto.moneda().trim().isEmpty()) throw new IllegalArgumentException("La moneda es obligatoria.");
        if (dto.zonaHoraria() == null || dto.zonaHoraria().trim().isEmpty()) throw new IllegalArgumentException("La zona horaria es obligatoria.");
        if (dto.umbralStockBajo() != null && dto.umbralStockBajo() < 0) throw new IllegalArgumentException("El umbral de stock bajo debe ser mayor o igual a 0.");
        // no permitir secretos técnicos por nombres de campo - la DTO ya solo tiene campos de negocio
    }

    private String n(String v) { return v == null ? null : (v.trim().isEmpty() ? null : v.trim()); }

    private ConfiguracionNegocioDTO defaultConfig() {
        return new ConfiguracionNegocioDTO(null, "Firme38", null, null, null, null, null, null, "ARS", "America/Argentina/Buenos_Aires", null, null, null, null, null, null, null);
    }
}
