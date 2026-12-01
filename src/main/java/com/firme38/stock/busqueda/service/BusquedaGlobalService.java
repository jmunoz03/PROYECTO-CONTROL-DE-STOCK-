package com.firme38.stock.busqueda.service;

import com.firme38.stock.busqueda.dto.BusquedaGlobalGrupoDTO;
import com.firme38.stock.busqueda.dto.BusquedaGlobalItemDTO;
import com.firme38.stock.busqueda.dto.BusquedaGlobalResponseDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class BusquedaGlobalService {

    private static final int LIMITE_DEFAULT = 5;
    private static final int LIMITE_MAX = 10;
    private static final int QUERY_MAX = 80;

    private final JdbcTemplate jdbcTemplate;

    public BusquedaGlobalService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public BusquedaGlobalResponseDTO buscar(String q, Integer limitePorGrupo) {
        String query = normalizarQuery(q);
        int limite = normalizarLimite(limitePorGrupo);
        Set<String> roles = rolesActuales();

        if (query.length() < 2 && !esNumero(query)) {
            return new BusquedaGlobalResponseDTO(query, List.of());
        }

        String like = "%" + escaparLike(query.toLowerCase(Locale.ROOT)) + "%";
        Integer idExacto = parseEntero(query);

        List<BusquedaGlobalGrupoDTO> grupos = new ArrayList<>();
        grupos.add(buscarProductos(like, idExacto, limite, roles));
        grupos.add(buscarVariantes(like, idExacto, limite, roles));
        grupos.add(buscarCategorias(like, idExacto, limite, roles));
        grupos.add(buscarMarcas(like, idExacto, limite, roles));
        grupos.add(buscarClientes(like, idExacto, limite, roles));
        grupos.add(buscarProveedores(like, idExacto, limite, roles));
        grupos.add(buscarVentas(like, idExacto, limite, roles));
        grupos.add(buscarCompras(like, idExacto, limite, roles));

        List<BusquedaGlobalGrupoDTO> visibles = grupos.stream()
                .filter(g -> g != null && g.total() > 0)
                .toList();
        return new BusquedaGlobalResponseDTO(query, visibles);
    }

    private BusquedaGlobalGrupoDTO buscarProductos(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " p.IdProducto, p.Nombre, p.Activo, c.Nombre AS Categoria, m.Nombre AS Marca " +
                "FROM Producto p " +
                "LEFT JOIN Categoria c ON c.IdCategoria = p.IdCategoria " +
                "LEFT JOIN Marca m ON m.IdMarca = p.IdMarca " +
                "WHERE LOWER(p.Nombre) LIKE ? ESCAPE '\\' " +
                "OR LOWER(ISNULL(p.Descripcion,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR p.IdProducto = ? " : "") +
                "ORDER BY CASE WHEN p.Activo = 1 THEN 0 ELSE 1 END, p.Nombre ASC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> new BusquedaGlobalItemDTO(
                "PRODUCTO",
                rs.getInt("IdProducto"),
                rs.getString("Nombre"),
                subtitulo(joinNoVacio(rs.getString("Categoria"), rs.getString("Marca")), rs.getInt("Activo") == 1 ? "Activo" : "Inactivo"),
                "/productos?q=" + encode(rs.getString("Nombre")),
                rs.getInt("Activo") == 1 ? "ACTIVO" : "INACTIVO"
        ), args.toArray());
        return grupo("PRODUCTO", "Productos", items);
    }

    private BusquedaGlobalGrupoDTO buscarVariantes(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " v.IdVariante, v.SKU, v.StockActual, v.StockMinimo, p.Nombre AS Producto, " +
                "s.Nombre AS Segmento, t.Descripcion AS Talle, co.Nombre AS Color " +
                "FROM VarianteProducto v " +
                "JOIN Producto p ON p.IdProducto = v.IdProducto " +
                "LEFT JOIN Segmento s ON s.IdSegmento = v.IdSegmento " +
                "LEFT JOIN Talle t ON t.IdTalle = v.IdTalle " +
                "LEFT JOIN Color co ON co.IdColor = v.IdColor " +
                "WHERE LOWER(v.SKU) LIKE ? ESCAPE '\\' " +
                "OR LOWER(p.Nombre) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR v.IdVariante = ? " : "") +
                "ORDER BY CASE WHEN v.StockActual <= 0 THEN 0 WHEN v.StockActual <= v.StockMinimo THEN 1 ELSE 2 END, p.Nombre ASC, v.SKU ASC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> {
            int stockActual = rs.getInt("StockActual");
            int stockMinimo = rs.getInt("StockMinimo");
            String estadoStock = stockActual <= 0 ? "SIN_STOCK" : stockActual <= stockMinimo ? "STOCK_BAJO" : "OK";
            String detalle = joinNoVacio(rs.getString("Producto"), joinNoVacio(rs.getString("Segmento"), joinNoVacio(rs.getString("Talle"), rs.getString("Color"))));
            return new BusquedaGlobalItemDTO(
                    "VARIANTE",
                    rs.getInt("IdVariante"),
                    rs.getString("SKU"),
                    detalle,
                    "/variantes?q=" + encode(rs.getString("SKU")),
                    estadoStock
            );
        }, args.toArray());
        return grupo("VARIANTE", "Variantes / SKU", items);
    }

    private BusquedaGlobalGrupoDTO buscarCategorias(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " IdCategoria, Nombre, Activo FROM Categoria " +
                "WHERE LOWER(Nombre) LIKE ? ESCAPE '\\' OR LOWER(ISNULL(Descripcion,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR IdCategoria = ? " : "") +
                "ORDER BY CASE WHEN Activo = 1 THEN 0 ELSE 1 END, Nombre ASC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> new BusquedaGlobalItemDTO(
                "CATEGORIA",
                rs.getInt("IdCategoria"),
                rs.getString("Nombre"),
                rs.getInt("Activo") == 1 ? "Categoría activa" : "Categoría inactiva",
                "/categorias?q=" + encode(rs.getString("Nombre")),
                rs.getInt("Activo") == 1 ? "ACTIVO" : "INACTIVO"
        ), args.toArray());
        return grupo("CATEGORIA", "Categorías", items);
    }

    private BusquedaGlobalGrupoDTO buscarMarcas(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " IdMarca, Nombre, Activo FROM Marca " +
                "WHERE LOWER(Nombre) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR IdMarca = ? " : "") +
                "ORDER BY CASE WHEN Activo = 1 THEN 0 ELSE 1 END, Nombre ASC";
        List<Object> args = new ArrayList<>(List.of(like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> new BusquedaGlobalItemDTO(
                "MARCA",
                rs.getInt("IdMarca"),
                rs.getString("Nombre"),
                rs.getInt("Activo") == 1 ? "Marca activa" : "Marca inactiva",
                "/marcas?q=" + encode(rs.getString("Nombre")),
                rs.getInt("Activo") == 1 ? "ACTIVO" : "INACTIVO"
        ), args.toArray());
        return grupo("MARCA", "Marcas", items);
    }

    private BusquedaGlobalGrupoDTO buscarClientes(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " IdCliente, Nombre, Apellido, Activo FROM Cliente " +
                "WHERE LOWER(Nombre) LIKE ? ESCAPE '\\' OR LOWER(Apellido) LIKE ? ESCAPE '\\' " +
                "OR LOWER(ISNULL(DNI,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR IdCliente = ? " : "") +
                "ORDER BY CASE WHEN Activo = 1 THEN 0 ELSE 1 END, Apellido ASC, Nombre ASC";
        List<Object> args = new ArrayList<>(List.of(like, like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> {
            String nombre = ((rs.getString("Nombre") == null ? "" : rs.getString("Nombre")) + " " + (rs.getString("Apellido") == null ? "" : rs.getString("Apellido"))).trim();
            return new BusquedaGlobalItemDTO(
                    "CLIENTE",
                    rs.getInt("IdCliente"),
                    nombre,
                    rs.getInt("Activo") == 1 ? "Cliente activo" : "Cliente inactivo",
                    "/clientes?q=" + encode(nombre),
                    rs.getInt("Activo") == 1 ? "ACTIVO" : "INACTIVO"
            );
        }, args.toArray());
        return grupo("CLIENTE", "Clientes", items);
    }

    private BusquedaGlobalGrupoDTO buscarProveedores(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " IdProveedor, RazonSocial, Activo FROM Proveedor " +
                "WHERE LOWER(RazonSocial) LIKE ? ESCAPE '\\' OR LOWER(ISNULL(CUIT,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR IdProveedor = ? " : "") +
                "ORDER BY CASE WHEN Activo = 1 THEN 0 ELSE 1 END, RazonSocial ASC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> new BusquedaGlobalItemDTO(
                "PROVEEDOR",
                rs.getInt("IdProveedor"),
                rs.getString("RazonSocial"),
                rs.getInt("Activo") == 1 ? "Proveedor activo" : "Proveedor inactivo",
                "/proveedores?q=" + encode(rs.getString("RazonSocial")),
                rs.getInt("Activo") == 1 ? "ACTIVO" : "INACTIVO"
        ), args.toArray());
        return grupo("PROVEEDOR", "Proveedores", items);
    }

    private BusquedaGlobalGrupoDTO buscarVentas(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_VENDEDOR", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " v.IdVenta, v.Fecha, v.Estado, " +
                "TRIM(ISNULL(c.Nombre,'') + ' ' + ISNULL(c.Apellido,'')) AS Cliente " +
                "FROM Venta v LEFT JOIN Cliente c ON c.IdCliente = v.IdCliente " +
                "WHERE LOWER(ISNULL(c.Nombre,'')) LIKE ? ESCAPE '\\' OR LOWER(ISNULL(c.Apellido,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR v.IdVenta = ? " : "") +
                "ORDER BY v.Fecha DESC, v.IdVenta DESC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> {
            String cliente = rs.getString("Cliente");
            String fecha = rs.getTimestamp("Fecha") == null ? "" : rs.getTimestamp("Fecha").toLocalDateTime().toLocalDate().toString();
            String sub = (cliente == null || cliente.isBlank() ? "Sin cliente" : cliente) + (fecha.isEmpty() ? "" : " · " + fecha);
            return new BusquedaGlobalItemDTO(
                    "VENTA",
                    rs.getInt("IdVenta"),
                    "Venta #" + rs.getInt("IdVenta"),
                    sub,
                    "/ventas?ventaId=" + rs.getInt("IdVenta"),
                    rs.getString("Estado")
            );
        }, args.toArray());
        return grupo("VENTA", "Ventas", items);
    }

    private BusquedaGlobalGrupoDTO buscarCompras(String like, Integer idExacto, int limite, Set<String> roles) {
        if (!tieneAlguno(roles, "ROLE_ADMINISTRADOR", "ROLE_ENCARGADOSTOCK", "ROLE_CONSULTA")) return null;
        String sql = "SELECT TOP " + limite + " c.IdCompra, c.Fecha, c.Estado, c.NroComprobante, p.RazonSocial AS Proveedor " +
                "FROM Compra c LEFT JOIN Proveedor p ON p.IdProveedor = c.IdProveedor " +
                "WHERE LOWER(ISNULL(c.NroComprobante,'')) LIKE ? ESCAPE '\\' OR LOWER(ISNULL(p.RazonSocial,'')) LIKE ? ESCAPE '\\' " +
                (idExacto != null ? "OR c.IdCompra = ? " : "") +
                "ORDER BY c.Fecha DESC, c.IdCompra DESC";
        List<Object> args = new ArrayList<>(List.of(like, like));
        if (idExacto != null) args.add(idExacto);
        List<BusquedaGlobalItemDTO> items = jdbcTemplate.query(sql, (rs, rn) -> {
            String proveedor = rs.getString("Proveedor");
            String nro = rs.getString("NroComprobante");
            String fecha = rs.getTimestamp("Fecha") == null ? "" : rs.getTimestamp("Fecha").toLocalDateTime().toLocalDate().toString();
            String sub = (proveedor == null || proveedor.isBlank() ? "Sin proveedor" : proveedor)
                    + (nro == null || nro.isBlank() ? "" : " · Comp. " + nro)
                    + (fecha.isEmpty() ? "" : " · " + fecha);
            return new BusquedaGlobalItemDTO(
                    "COMPRA",
                    rs.getInt("IdCompra"),
                    "Compra #" + rs.getInt("IdCompra"),
                    sub,
                    "/compras?compraId=" + rs.getInt("IdCompra"),
                    rs.getString("Estado")
            );
        }, args.toArray());
        return grupo("COMPRA", "Compras", items);
    }

    private BusquedaGlobalGrupoDTO grupo(String tipo, String label, List<BusquedaGlobalItemDTO> items) {
        if (items == null || items.isEmpty()) return null;
        return new BusquedaGlobalGrupoDTO(tipo, label, items.size(), items);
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

    private String normalizarQuery(String q) {
        if (q == null) return "";
        String s = q.trim();
        if (s.length() > QUERY_MAX) s = s.substring(0, QUERY_MAX);
        return s;
    }

    private int normalizarLimite(Integer limitePorGrupo) {
        if (limitePorGrupo == null) return LIMITE_DEFAULT;
        return Math.max(1, Math.min(LIMITE_MAX, limitePorGrupo));
    }

    private String escaparLike(String valor) {
        return valor.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").replace("[", "\\[");
    }

    private Integer parseEntero(String q) {
        if (!esNumero(q)) return null;
        try { return Integer.valueOf(q); } catch (NumberFormatException e) { return null; }
    }

    private boolean esNumero(String q) {
        return q != null && !q.isBlank() && q.chars().allMatch(Character::isDigit);
    }

    private String joinNoVacio(String... partes) {
        List<String> out = new ArrayList<>();
        for (String p : partes) if (p != null && !p.isBlank()) out.add(p.trim());
        return String.join(" · ", out);
    }

    private String subtitulo(String base, String estado) {
        if (base == null || base.isBlank()) return estado;
        return base + " · " + estado;
    }

    private String encode(String valor) {
        if (valor == null) return "";
        return java.net.URLEncoder.encode(valor, java.nio.charset.StandardCharsets.UTF_8);
    }
}
