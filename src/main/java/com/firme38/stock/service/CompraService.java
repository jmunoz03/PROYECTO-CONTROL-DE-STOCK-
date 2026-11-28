package com.firme38.stock.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.dto.request.DetalleCompraRequest;
import com.firme38.stock.dto.request.RegistrarCompraRequest;
import com.firme38.stock.dto.response.CompraResponse;
import com.firme38.stock.dto.response.DetalleCompraResponse;
import com.firme38.stock.dto.response.MovimientoStockResponse;
import com.firme38.stock.model.enums.TipoMovimiento;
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
import java.util.*;

@Service
public class CompraService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public CompraService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void registrarCompra(RegistrarCompraRequest request) {

        if (request.proveedorId() == null || request.proveedorId() <= 0) {
            throw new IllegalArgumentException("El proveedor es obligatorio");
        }
        Integer provActivo = jdbcTemplate.query(
                "SELECT Activo FROM dbo.Proveedor WHERE IdProveedor = ?",
                rs -> rs.next() ? rs.getInt("Activo") : null,
                request.proveedorId());
        if (provActivo == null) {
            throw new IllegalArgumentException("El proveedor especificado no existe");
        }
        if (provActivo != 1) {
            throw new IllegalArgumentException("El proveedor indicado está inactivo y no puede utilizarse en nuevas compras");
        }

        if (request.usuarioId() == null || request.usuarioId() <= 0) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        if (request.detalles() == null || request.detalles().isEmpty()) {
            throw new IllegalArgumentException("La compra debe tener al menos un detalle");
        }

        for (DetalleCompraRequest d : request.detalles()) {
            if (d.varianteId() == null || d.varianteId() <= 0) {
                throw new IllegalArgumentException("La variante es obligatoria");
            }
            if (d.cantidad() == null || d.cantidad() <= 0) {
                throw new IllegalArgumentException("La cantidad debe ser mayor a cero");
            }
            if (d.costoUnitario() == null || d.costoUnitario().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("El costo unitario no puede ser negativo");
            }
        }

        String detallesJson;
        try {
            List<Map<String, Object>> detalles = new ArrayList<>();
            for (DetalleCompraRequest d : request.detalles()) {
                Map<String, Object> item = new HashMap<>();
                item.put("idVariante", d.varianteId());
                item.put("cantidad", d.cantidad());
                item.put("costoUnitario", d.costoUnitario());
                detalles.add(item);
            }
            detallesJson = objectMapper.writeValueAsString(detalles);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("No se pudo procesar el detalle de la compra");
        }

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement statement = connection.prepareCall(
                    "{call dbo.SP_RegistrarCompra(?, ?, ?, ?, ?, ?, ?)}"
            )) {
                statement.setInt(1, request.proveedorId());
                statement.setInt(2, request.usuarioId());
                statement.setNull(3, java.sql.Types.INTEGER);
                statement.setNull(4, java.sql.Types.INTEGER);
                statement.setNull(5, java.sql.Types.DECIMAL);
                if (request.nroComprobante() == null || request.nroComprobante().isBlank()) {
                    statement.setNull(6, java.sql.Types.VARCHAR);
                } else {
                    statement.setString(6, request.nroComprobante());
                }
                statement.setString(7, detallesJson);
                statement.execute();
            }
            return null;
        });
    }

    @Transactional
    public void recibirCompra(Integer compraId, Integer usuarioId) {

        if (compraId == null || compraId <= 0) {
            throw new IllegalArgumentException("El ID de compra es obligatorio");
        }

        if (usuarioId == null || usuarioId <= 0) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement statement = connection.prepareCall(
                    "{call dbo.SP_RecibirCompra(?, ?)}"
            )) {
                statement.setInt(1, compraId);
                statement.setInt(2, usuarioId);
                statement.execute();
            }
            return null;
        });
    }

    @Transactional(readOnly = true)
    public List<CompraResponse> listarCompras() {
        String sql = """
                SELECT IdCompra, IdProveedor, IdUsuario, Fecha, NroComprobante, Total, Estado
                FROM dbo.Compra
                ORDER BY IdCompra DESC
                """;

        List<CompraResponse> compras = jdbcTemplate.query(sql, (rs, rowNum) -> mapCompra(rs, null));

        for (int i = 0; i < compras.size(); i++) {
            CompraResponse c = compras.get(i);
            List<DetalleCompraResponse> detalles = listarDetalles(c.id());
            compras.set(i, new CompraResponse(c.id(), c.proveedorId(), c.usuarioId(), c.fecha(),
                    c.nroComprobante(), c.total(), c.estado(), detalles));
        }

        return compras;
    }

    @Transactional(readOnly = true)
    public CompraResponse obtenerPorId(Integer compraId) {
        if (compraId == null || compraId <= 0) {
            throw new IllegalArgumentException("El ID de compra es obligatorio");
        }

        String sql = """
                SELECT IdCompra, IdProveedor, IdUsuario, Fecha, NroComprobante, Total, Estado
                FROM dbo.Compra
                WHERE IdCompra = ?
                """;

        List<CompraResponse> compras = jdbcTemplate.query(sql, (rs, rowNum) -> mapCompra(rs, null), compraId);
        if (compras.isEmpty()) {
            throw new IllegalArgumentException("La compra especificada no existe");
        }

        CompraResponse c = compras.get(0);
        List<DetalleCompraResponse> detalles = listarDetalles(compraId);
        return new CompraResponse(c.id(), c.proveedorId(), c.usuarioId(), c.fecha(),
                c.nroComprobante(), c.total(), c.estado(), detalles);
    }

    private List<DetalleCompraResponse> listarDetalles(Integer compraId) {
        String sql = """
                SELECT NroLinea, IdVariante, Cantidad, CostoUnitario
                FROM dbo.DetalleCompra
                WHERE IdCompra = ?
                ORDER BY NroLinea
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> new DetalleCompraResponse(
                rs.getInt("NroLinea"),
                rs.getInt("IdVariante"),
                rs.getInt("Cantidad"),
                rs.getBigDecimal("CostoUnitario")
        ), compraId);
    }

    @Transactional(readOnly = true)
    public List<MovimientoStockResponse> listarMovimientosPorCompra(Integer compraId) {
        if (compraId == null || compraId <= 0) {
            throw new IllegalArgumentException("El ID de compra es obligatorio");
        }

        String sql = """
                SELECT ms.IdMovimiento, ms.IdVariante, p.Nombre AS ProductoNombre, t.Descripcion AS Talle,
                       ms.TipoMovimiento, ms.Cantidad, ms.Observacion, ms.Fecha
                FROM dbo.MovimientoStock ms
                JOIN dbo.VarianteProducto vp ON vp.IdVariante = ms.IdVariante
                JOIN dbo.Producto p ON p.IdProducto = vp.IdProducto
                JOIN dbo.Talle t ON t.IdTalle = vp.IdTalle
                WHERE ms.IdCompra = ?
                ORDER BY ms.IdMovimiento
                """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("Fecha");
            LocalDateTime fecha = ts != null ? ts.toLocalDateTime() : null;
            return new MovimientoStockResponse(
                    rs.getInt("IdMovimiento"),
                    rs.getInt("IdVariante"),
                    rs.getString("ProductoNombre"),
                    rs.getString("Talle"),
                    TipoMovimiento.valueOf(rs.getString("TipoMovimiento")),
                    rs.getInt("Cantidad"),
                    rs.getString("Observacion"),
                    fecha
            );
        }, compraId);
    }

    private CompraResponse mapCompra(ResultSet rs, List<DetalleCompraResponse> detalles) throws SQLException {
        Timestamp ts = rs.getTimestamp("Fecha");
        LocalDateTime fecha = ts != null ? ts.toLocalDateTime() : null;
        return new CompraResponse(
                rs.getInt("IdCompra"),
                rs.getInt("IdProveedor"),
                rs.getInt("IdUsuario"),
                fecha,
                rs.getString("NroComprobante"),
                rs.getBigDecimal("Total"),
                rs.getString("Estado"),
                detalles != null ? detalles : Collections.emptyList()
        );
    }
}
