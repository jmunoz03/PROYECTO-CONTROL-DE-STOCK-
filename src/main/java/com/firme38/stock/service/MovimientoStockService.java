
package com.firme38.stock.service;

import com.firme38.stock.dto.request.AjusteStockRequest;
import com.firme38.stock.model.MovimientoStock;
import com.firme38.stock.repository.MovimientoStockRepository;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.CallableStatement;
import java.util.List;

@Service
public class MovimientoStockService {

    private final MovimientoStockRepository movimientoStockRepository;
    private final JdbcTemplate jdbcTemplate;

    public MovimientoStockService(
            MovimientoStockRepository movimientoStockRepository,
            JdbcTemplate jdbcTemplate) {
        this.movimientoStockRepository = movimientoStockRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<MovimientoStock> listarTodos() {
        return movimientoStockRepository.findAll();
    }

    @Transactional(readOnly = true)
    public MovimientoStock buscarPorId(Integer id) {
        return movimientoStockRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(
                        "Movimiento de stock no encontrado"
                ));
    }

    @Transactional(readOnly = true)
    public List<MovimientoStock> listarPorVariante(Integer varianteProductoId) {
        return movimientoStockRepository
                .findByVarianteProductoIdOrderByFechaDesc(varianteProductoId);
    }

    @Transactional
    public void ajustarStock(AjusteStockRequest request) {

        if (request.varianteId() == null || request.varianteId() <= 0) {
            throw new IllegalArgumentException("La variante es obligatoria");
        }

        if (request.nuevaCantidad() == null || request.nuevaCantidad() < 0) {
            throw new IllegalArgumentException(
                    "La nueva cantidad no puede ser negativa"
            );
        }

        if (request.usuarioId() == null || request.usuarioId() <= 0) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        String observacion = request.observacion();

        if (observacion == null || observacion.isBlank()) {
            observacion = "Ajuste manual de inventario";
        }

        String observacionFinal = observacion;

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {

            try (CallableStatement statement = connection.prepareCall(
                    "{call dbo.SP_AjustarStock(?, ?, ?, ?)}"
            )) {

                statement.setInt(1, request.varianteId());
                statement.setInt(2, request.nuevaCantidad());
                statement.setInt(3, request.usuarioId());
                statement.setString(4, observacionFinal);

                statement.execute();
            }

            return null;
        });
    }
}
