package com.firme38.stock.service;

import com.firme38.stock.dto.request.RegistrarVentaRequest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.CallableStatement;

@Service
public class VentaService {

    private final JdbcTemplate jdbcTemplate;

    public VentaService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
}