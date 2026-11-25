
package com.firme38.stock.repository;

import com.firme38.stock.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Integer> {

    List<Producto> findByCategoriaId(Integer categoriaId);

    List<Producto> findByMarcaId(Integer marcaId);

    List<Producto> findByActivoTrue();
}
