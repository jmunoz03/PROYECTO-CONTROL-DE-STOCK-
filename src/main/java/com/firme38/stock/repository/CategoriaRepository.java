package com.firme38.stock.repository;

import com.firme38.stock.model.Categoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoriaRepository extends JpaRepository<Categoria, Integer> {

    Optional<Categoria> findByNombre(String nombre);

    boolean existsByNombre(String nombre);

    @Query("""
            SELECT c.id AS id, c.nombre AS nombre, c.descripcion AS descripcion, c.activo AS activo,
                   COUNT(p.id) AS cantidadProductos
            FROM Categoria c
            LEFT JOIN Producto p ON p.categoria = c
            WHERE (:q IS NULL OR :q = '' OR LOWER(c.nombre) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:soloActivas = false OR c.activo = 1)
            GROUP BY c.id, c.nombre, c.descripcion, c.activo
            ORDER BY c.nombre ASC, c.id ASC
            """)
    List<CategoriaConteo> listarConConteo(@Param("q") String q, @Param("soloActivas") boolean soloActivas);

    @Query("""
            SELECT c.id AS id, c.nombre AS nombre, c.descripcion AS descripcion, c.activo AS activo,
                   COUNT(p.id) AS cantidadProductos
            FROM Categoria c
            LEFT JOIN Producto p ON p.categoria = c
            WHERE c.id = :id
            GROUP BY c.id, c.nombre, c.descripcion, c.activo
            """)
    Optional<CategoriaConteo> buscarConConteoPorId(@Param("id") Integer id);
}