
package com.firme38.stock.repository;

import com.firme38.stock.model.VarianteProducto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VarianteProductoRepository
        extends JpaRepository<VarianteProducto, Integer> {

    List<VarianteProducto> findByProducto_Id(Integer productoId);
}
