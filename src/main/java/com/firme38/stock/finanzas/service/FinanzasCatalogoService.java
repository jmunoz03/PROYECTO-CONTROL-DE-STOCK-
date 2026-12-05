package com.firme38.stock.finanzas.service;

import com.firme38.stock.finanzas.dto.FinanzasDtos.CuentaResumenDTO;
import com.firme38.stock.finanzas.dto.FinanzasDtos.MedioPagoResumenDTO;
import com.firme38.stock.finanzas.dto.FinanzasDtos.ProveedorResumenDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Catalogos de solo lectura usados por las pantallas de finanzas.
 */
@Service
@Transactional(readOnly = true)
public class FinanzasCatalogoService {

    private final JdbcTemplate jdbcTemplate;

    public FinanzasCatalogoService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CuentaResumenDTO> cuentas() {
        return jdbcTemplate.query(
                "SELECT cf.IdCuentaFinanciera, cf.Nombre, cf.Tipo, cf.Entidad, cf.Moneda, cf.Estado, " +
                        "ISNULL((SELECT SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE -m.Importe END) " +
                        "FROM dbo.MovimientoFinanciero m WHERE m.IdCuentaFinanciera = cf.IdCuentaFinanciera " +
                        "AND m.Estado = 'CONFIRMADO'), 0) AS Saldo " +
                        "FROM dbo.CuentaFinanciera cf ORDER BY cf.Estado DESC, cf.Tipo, cf.Nombre",
                (rs, i) -> new CuentaResumenDTO(rs.getInt("IdCuentaFinanciera"), rs.getString("Nombre"),
                        rs.getString("Tipo"), rs.getString("Entidad"), rs.getString("Moneda"),
                        rs.getString("Estado"), rs.getBigDecimal("Saldo")));
    }

    public List<MedioPagoResumenDTO> mediosPago() {
        return jdbcTemplate.query(
                "SELECT IdMedioPago, Codigo, Nombre, TipoCuenta FROM dbo.MedioPago " +
                        "WHERE Activo = 1 ORDER BY Orden, Nombre",
                (rs, i) -> new MedioPagoResumenDTO(rs.getInt("IdMedioPago"), rs.getString("Codigo"),
                        rs.getString("Nombre"), rs.getString("TipoCuenta")));
    }

    public List<ProveedorResumenDTO> proveedores() {
        return jdbcTemplate.query(
                "SELECT IdProveedor, RazonSocial, CUIT, Telefono, Email, Activo FROM dbo.Proveedor " +
                        "ORDER BY Activo DESC, RazonSocial",
                (rs, i) -> new ProveedorResumenDTO(rs.getInt("IdProveedor"), rs.getString("RazonSocial"),
                        rs.getString("CUIT"), rs.getString("Telefono"), rs.getString("Email"),
                        rs.getInt("Activo") == 1));
    }
}
