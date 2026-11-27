
package com.firme38.stock.repository;

import com.firme38.stock.model.VarianteProducto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VarianteProductoRepository
        extends JpaRepository<VarianteProducto, Integer> {

    List<VarianteProducto> findByProducto_Id(Integer productoId);

    Optional<VarianteProducto> findBySku(String sku);

    Optional<VarianteProducto> findByProducto_IdAndSegmento_IdAndTalle_IdAndColor_Id(
            Integer productoId, Integer segmentoId, Integer talleId, Integer colorId);
}
