package com.firme38.stock.repository;

import com.firme38.stock.model.Marca;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface MarcaRepository extends JpaRepository<Marca, Integer> {
    Optional<Marca> findByNombre(String nombre);
    boolean existsByNombre(String nombre);

    @Query("""
            SELECT m.id AS id, m.nombre AS nombre, m.activo AS activo,
                   COUNT(p.id) AS cantidadProductos
            FROM Marca m
            LEFT JOIN Producto p ON p.marca = m
            WHERE (:q IS NULL OR :q = '' OR LOWER(m.nombre) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:soloActivas = false OR m.activo = 1)
            GROUP BY m.id, m.nombre, m.activo
            ORDER BY m.nombre ASC, m.id ASC
            """)
    List<MarcaConteo> listarConConteo(@Param("q") String q, @Param("soloActivas") boolean soloActivas);

    @Query("""
            SELECT m.id AS id, m.nombre AS nombre, m.activo AS activo,
                   COUNT(p.id) AS cantidadProductos
            FROM Marca m
            LEFT JOIN Producto p ON p.marca = m
            WHERE m.id = :id
            GROUP BY m.id, m.nombre, m.activo
            """)
    Optional<MarcaConteo> buscarConConteoPorId(@Param("id") Integer id);
}