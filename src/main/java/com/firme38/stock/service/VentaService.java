package com.firme38.stock.service;

import com.firme38.stock.dto.request.RegistrarVentaRequest;
import com.firme38.stock.dto.response.DetalleVentaResponse;
import com.firme38.stock.dto.response.VentaResponse;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Service
public class VentaService {

    private final JdbcTemplate jdbcTemplate;

    public VentaService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void anularVenta(Integer ventaId, Integer usuarioId) {

        if (ventaId == null || ventaId <= 0) {
            throw new IllegalArgumentException("El ID de venta es obligatorio");
        }

        if (usuarioId == null || usuarioId <= 0) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {

            try (CallableStatement statement = connection.prepareCall(
                    "{call dbo.SP_AnularVenta(?, ?)}"
            )) {

                statement.setInt(1, ventaId);
                statement.setInt(2, usuarioId);

                statement.execute();
            }

            return null;
        });
    }

    @Transactional
    public void registrarVenta(RegistrarVentaRequest request) {

        if (request.clienteId() == null || request.clienteId() <= 0) {
            throw new IllegalArgumentException("El cliente es obligatorio");
        }

        if (request.usuarioId() == null || request.usuarioId() <= 0) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        if (request.medioPago() == null || request.medioPago().isBlank()) {
            throw new IllegalArgumentException("El medio de pago es obligatorio");
        }

        if (request.varianteId() == null || request.varianteId() <= 0) {
            throw new IllegalArgumentException("La variante es obligatoria");
        }

        if (request.cantidad() == null || request.cantidad() <= 0) {
            throw new IllegalArgumentException(
                    "La cantidad debe ser mayor a cero"
            );
        }

        BigDecimal descuento = request.descuento();

        if (descuento == null) {
            descuento = BigDecimal.ZERO;
        }

        if (descuento.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    "El descuento no puede ser negativo"
            );
        }

        BigDecimal descuentoFinal = descuento;

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {

            try (CallableStatement statement = connection.prepareCall(
                    "{call dbo.SP_RegistrarVenta(?, ?, ?, ?, ?, ?)}"
            )) {

                statement.setInt(1, request.clienteId());
                statement.setInt(2, request.usuarioId());
                statement.setString(3, request.medioPago());
                statement.setInt(4, request.varianteId());
                statement.setInt(5, request.cantidad());
                statement.setBigDecimal(6, descuentoFinal);

                statement.execute();
            }

            return null;
        });
    }

    @Transactional(readOnly = true)
    public List<VentaResponse> listarVentas() {
        String sql = """
                SELECT v.IdVenta, v.Fecha, v.IdCliente,
                       COALESCE(c.Nombre + ' ' + c.Apellido, 'Consumidor final') AS ClienteNombre,
                       v.IdUsuario, u.NombreUsuario AS UsuarioNombre,
                       v.MedioPago, v.Total, v.Estado
                FROM dbo.Venta v
                LEFT JOIN dbo.Cliente c ON c.IdCliente = v.IdCliente
                INNER JOIN dbo.Usuario u ON u.IdUsuario = v.IdUsuario
                ORDER BY v.Fecha DESC, v.IdVenta DESC
                """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> mapVenta(rs, Collections.emptyList()));
    }

    @Transactional(readOnly = true)
    public VentaResponse obtenerPorId(Integer id) {
        if (id == null || id <= 0) {
            throw new VentaNoEncontradaException("La venta especificada no existe");
        }

        String sql = """
                SELECT v.IdVenta, v.Fecha, v.IdCliente,
                       COALESCE(c.Nombre + ' ' + c.Apellido, 'Consumidor final') AS ClienteNombre,
                       v.IdUsuario, u.NombreUsuario AS UsuarioNombre,
                       v.MedioPago, v.Total, v.Estado
                FROM dbo.Venta v
                LEFT JOIN dbo.Cliente c ON c.IdCliente = v.IdCliente
                INNER JOIN dbo.Usuario u ON u.IdUsuario = v.IdUsuario
                WHERE v.IdVenta = ?
                """;

        List<VentaResponse> ventas = jdbcTemplate.query(sql, (rs, rowNum) -> mapVenta(rs, null), id);
        if (ventas.isEmpty()) {
            throw new VentaNoEncontradaException("La venta especificada no existe");
        }

        VentaResponse base = ventas.get(0);
        List<DetalleVentaResponse> detalles = listarDetalles(id);
        return new VentaResponse(base.id(), base.fecha(), base.clienteId(), base.clienteNombre(),
                base.usuarioId(), base.usuarioNombre(), base.medioPago(), base.total(), base.estado(), detalles);
    }

    private List<DetalleVentaResponse> listarDetalles(Integer ventaId) {
        String sql = """
                SELECT dv.NroLinea, dv.IdVariante, p.Nombre AS ProductoNombre, vp.SKU,
                       t.Descripcion AS Talle, co.Nombre AS Color,
                       dv.Cantidad, dv.PrecioUnitario, dv.Descuento
                FROM dbo.DetalleVenta dv
                INNER JOIN dbo.VarianteProducto vp ON vp.IdVariante = dv.IdVariante
                INNER JOIN dbo.Producto p ON p.IdProducto = vp.IdProducto
                INNER JOIN dbo.Talle t ON t.IdTalle = vp.IdTalle
                INNER JOIN dbo.Color co ON co.IdColor = vp.IdColor
                WHERE dv.IdVenta = ?
                ORDER BY dv.NroLinea
                """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> new DetalleVentaResponse(
                rs.getInt("NroLinea"),
                rs.getInt("IdVariante"),
                rs.getString("ProductoNombre"),
                rs.getString("SKU"),
                rs.getString("Talle"),
                rs.getString("Color"),
                rs.getInt("Cantidad"),
                rs.getBigDecimal("PrecioUnitario"),
                rs.getBigDecimal("Descuento")
        ), ventaId);
    }

    private VentaResponse mapVenta(ResultSet rs, List<DetalleVentaResponse> detalles) throws SQLException {
        Timestamp ts = rs.getTimestamp("Fecha");
        LocalDateTime fecha = ts != null ? ts.toLocalDateTime() : null;
        int clienteIdRaw = rs.getInt("IdCliente");
        Integer clienteId = rs.wasNull() ? null : clienteIdRaw;
        return new VentaResponse(
                rs.getInt("IdVenta"),
                fecha,
                clienteId,
                rs.getString("ClienteNombre"),
                rs.getInt("IdUsuario"),
                rs.getString("UsuarioNombre"),
                rs.getString("MedioPago"),
                rs.getBigDecimal("Total"),
                rs.getString("Estado"),
                detalles != null ? detalles : Collections.emptyList()
        );
    }

    public static class VentaNoEncontradaException extends RuntimeException {
        public VentaNoEncontradaException(String message) {
            super(message);
        }
    }
}