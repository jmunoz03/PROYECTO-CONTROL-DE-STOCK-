package com.firme38.stock.repository;

import com.firme38.stock.model.MovimientoStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoStockRepository
        extends JpaRepository<MovimientoStock, Integer> {

    List<MovimientoStock> findByVarianteProductoIdOrderByFechaDesc(
            Integer varianteProductoId
    );
}