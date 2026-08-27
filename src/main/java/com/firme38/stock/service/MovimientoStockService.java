package com.firme38.stock.service;

import com.firme38.stock.model.MovimientoStock;
import com.firme38.stock.model.VarianteProducto;
import com.firme38.stock.model.enums.TipoMovimiento;
import com.firme38.stock.repository.MovimientoStockRepository;
import com.firme38.stock.repository.VarianteProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MovimientoStockService {

    private final MovimientoStockRepository movimientoStockRepository;
    private final VarianteProductoRepository varianteProductoRepository;

    public MovimientoStockService(
            MovimientoStockRepository movimientoStockRepository,
            VarianteProductoRepository varianteProductoRepository) {

        this.movimientoStockRepository = movimientoStockRepository;
        this.varianteProductoRepository = varianteProductoRepository;
    }

    public List<MovimientoStock> listarTodos() {
        return movimientoStockRepository.findAll();
    }

    public MovimientoStock buscarPorId(Long id) {
        return movimientoStockRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(
                        "Movimiento de stock no encontrado"
                ));
    }

    public List<MovimientoStock> listarPorVariante(Long varianteProductoId) {
        return movimientoStockRepository
                .findByVarianteProductoIdOrderByFechaDesc(varianteProductoId);
    }

    @Transactional
    public MovimientoStock registrarMovimiento(
            Long varianteProductoId,
            TipoMovimiento tipo,
            Integer cantidad,
            String observacion) {

        if (cantidad == null || cantidad <= 0) {
            throw new RuntimeException(
                    "La cantidad debe ser mayor a cero"
            );
        }

        VarianteProducto variante = varianteProductoRepository
                .findById(varianteProductoId)
                .orElseThrow(() -> new RuntimeException(
                        "Variante de producto no encontrada"
                ));

        int stockActual = variante.getStockActual();

        switch (tipo) {

            case ENTRADA:
                stockActual += cantidad;
                break;

            case SALIDA:
                if (stockActual < cantidad) {
                    throw new RuntimeException(
                            "Stock insuficiente para realizar la salida"
                    );
                }

                stockActual -= cantidad;
                break;

            case AJUSTE:
                stockActual = cantidad;
                break;

            default:
                throw new RuntimeException(
                        "Tipo de movimiento no válido"
                );
        }

        variante.setStockActual(stockActual);

        varianteProductoRepository.save(variante);

        MovimientoStock movimiento = MovimientoStock.builder()
                .varianteProducto(variante)
                .tipo(tipo)
                .cantidad(cantidad)
                .observacion(observacion)
                .fecha(LocalDateTime.now())
                .build();

        return movimientoStockRepository.save(movimiento);
    }

    public void eliminar(Long id) {
        MovimientoStock movimiento = buscarPorId(id);
        movimientoStockRepository.delete(movimiento);
    }
}