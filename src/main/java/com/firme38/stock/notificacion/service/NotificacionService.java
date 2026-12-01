package com.firme38.stock.notificacion.service;

import com.firme38.stock.notificacion.dto.NotificacionDTO;
import com.firme38.stock.notificacion.dto.NotificacionResumenDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class NotificacionService {

    private static final int LIMITE_DEFAULT = 30;
    private static final int LIMITE_MAX = 50;

    private final JdbcTemplate jdbcTemplate;

    public NotificacionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<NotificacionDTO> listar(Integer limite) {
        int lim = normalizarLimite(limite);
        Set<String> roles = rolesActuales();
        List<NotificacionDTO> todas = new ArrayList<>();

        if (puedeVerStock(roles)) {
            todas.addAll(notificacionesSinStock());
            todas.addAll(notificacionesStockBajo());
        }
        if (puedeVerCompras(roles)) {
            todas.addAll(notificacionesComprasPendientes());
        }

        return todas.stream()
                .sorted(Comparator
                        .comparingInt((NotificacionDTO n) -> prioridadOrden(n.prioridad()))
                        .thenComparing((NotificacionDTO n) -> n.fecha() == null ? LocalDateTime.MIN : n.fecha(), Comparator.reverseOrder())
                        .thenComparing(NotificacionDTO::titulo, Comparator.nullsLast(String::compareToIgnoreCase)))
                .limit(lim)
                .toList();
    }

    public NotificacionResumenDTO resumen() {
        Set<String> roles = rolesActuales();
        int sinStock = 0;
        int stockBajo = 0;
        int comprasPendientes = 0;

        if (puedeVerStock(roles)) {
            sinStock = contar("SELECT COUNT(*) FROM VarianteProducto WHERE StockActual <= 0");
            stockBajo = contar("SELECT COUNT(*) FROM VarianteProducto WHERE StockActual > 0 AND StockActual <= StockMinimo");
        }
        if (puedeVerCompras(roles)) {
            comprasPendientes = contar("SELECT COUNT(*) FROM Compra WHERE UPPER(Estado) = 'PENDIENTE'");
        }

        int criticasInventario = sinStock; // sin stock = alerta crítica de inventario
        int pendientes = sinStock + stockBajo + comprasPendientes;
        return new NotificacionResumenDTO(pendientes, stockBajo, sinStock, criticasInventario, comprasPendientes);
    }

    private List<NotificacionDTO> notificacionesSinStock() {
        String sql = "SELECT v.IdVariante, v.SKU, v.StockActual, v.StockMinimo, p.Nombre AS Producto " +
                "FROM VarianteProducto v JOIN Producto p ON p.IdProducto = v.IdProducto " +
                "WHERE v.StockActual <= 0 " +
                "ORDER BY p.Nombre ASC, v.SKU ASC";
        return jdbcTemplate.query(sql, (rs, rn) -> {
            int idVariante = rs.getInt("IdVariante");
            String producto = rs.getString("Producto");
            String sku = rs.getString("SKU");
            return new NotificacionDTO(
                    "STOCK_SIN:" + idVariante,
                    "SIN_STOCK",
                    "CRITICA",
                    "Sin stock: " + safe(producto),
                    "La variante " + safe(sku) + " de " + safe(producto) + " no tiene stock disponible. Stock mínimo: " + rs.getInt("StockMinimo") + ".",
                    null,
                    "/stock?varianteId=" + idVariante,
                    idVariante
            );
        });
    }

    private List<NotificacionDTO> notificacionesStockBajo() {
        String sql = "SELECT v.IdVariante, v.SKU, v.StockActual, v.StockMinimo, p.Nombre AS Producto " +
                "FROM VarianteProducto v JOIN Producto p ON p.IdProducto = v.IdProducto " +
                "WHERE v.StockActual > 0 AND v.StockActual <= v.StockMinimo " +
                "ORDER BY v.StockActual ASC, p.Nombre ASC, v.SKU ASC";
        return jdbcTemplate.query(sql, (rs, rn) -> {
            int idVariante = rs.getInt("IdVariante");
            String producto = rs.getString("Producto");
            String sku = rs.getString("SKU");
            int actual = rs.getInt("StockActual");
            int minimo = rs.getInt("StockMinimo");
            return new NotificacionDTO(
                    "STOCK_BAJO:" + idVariante,
                    "STOCK_BAJO",
                    "ALTA",
                    "Stock bajo: " + safe(producto),
                    "La variante " + safe(sku) + " de " + safe(producto) + " tiene stock " + actual + " (mínimo " + minimo + ").",
                    null,
                    "/stock?varianteId=" + idVariante,
                    idVariante
            );
        });
    }

    private List<NotificacionDTO> notificacionesComprasPendientes() {
        String sql = "SELECT c.IdCompra, c.Fecha, c.NroComprobante, p.RazonSocial AS Proveedor " +
                "FROM Compra c LEFT JOIN Proveedor p ON p.IdProveedor = c.IdProveedor " +
                "WHERE UPPER(c.Estado) = 'PENDIENTE' " +
                "ORDER BY c.Fecha DESC, c.IdCompra DESC";
        return jdbcTemplate.query(sql, (rs, rn) -> {
            int idCompra = rs.getInt("IdCompra");
            String proveedor = rs.getString("Proveedor");
            String nro = rs.getString("NroComprobante");
            Timestamp ts = rs.getTimestamp("Fecha");
            LocalDateTime fecha = ts == null ? null : ts.toLocalDateTime();
            String descProv = proveedor == null || proveedor.isBlank() ? "proveedor sin especificar" : proveedor;
            String descNro = nro == null || nro.isBlank() ? "" : " Comprobante: " + nro + ".";
            return new NotificacionDTO(
                    "COMPRA_PENDIENTE:" + idCompra,
                    "COMPRA_PENDIENTE",
                    "MEDIA",
                    "Compra pendiente #" + idCompra,
                    "La compra #" + idCompra + " de " + descProv + " está pendiente de recibir." + descNro,
                    fecha,
                    "/compras?compraId=" + idCompra,
                    idCompra
            );
        });
    }

    private int contar(String sql) {
        Integer v = jdbcTemplate.queryForObject(sql, Integer.class);
        return v == null ? 0 : v;
    }

    private boolean puedeVerStock(Set<String> roles) {
        return tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA");
    }

    private boolean puedeVerCompras(Set<String> roles) {
        return tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA");
    }

    private Set<String> rolesActuales() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return Set.of();
        Collection<? extends GrantedAuthority> authorities = auth.getAuthorities();
        if (authorities == null) return Set.of();
        return authorities.stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    private boolean tieneAlguno(Set<String> roles, String... permitidos) {
        for (String p : permitidos) if (roles.contains(p)) return true;
        return false;
    }

    private int normalizarLimite(Integer limite) {
        if (limite == null) return LIMITE_DEFAULT;
        return Math.max(1, Math.min(LIMITE_MAX, limite));
    }

    private int prioridadOrden(String prioridad) {
        if (prioridad == null) return 99;
        return switch (prioridad) {
            case "CRITICA" -> 0;
            case "ALTA" -> 1;
            case "MEDIA" -> 2;
            case "BAJA" -> 3;
            default -> 9;
        };
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
