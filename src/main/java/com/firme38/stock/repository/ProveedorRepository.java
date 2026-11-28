package com.firme38.stock.repository;

import com.firme38.stock.model.Proveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProveedorRepository extends JpaRepository<Proveedor, Integer> {
    @Query(value = """
            SELECT p.IdProveedor AS id, p.RazonSocial AS razonSocial, p.CUIT AS cuit, p.Telefono AS telefono,
                   p.Email AS email, p.Direccion AS direccion, p.Activo AS activo,
                   COUNT(c.IdCompra) AS cantidadCompras
            FROM dbo.Proveedor p
            LEFT JOIN dbo.Compra c ON c.IdProveedor = p.IdProveedor
            WHERE (:q IS NULL OR :q = '' OR LOWER(p.RazonSocial) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(p.CUIT) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(ISNULL(p.Telefono,'')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(ISNULL(p.Email,'')) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:soloActivos = 0 OR p.Activo = 1)
            GROUP BY p.IdProveedor, p.RazonSocial, p.CUIT, p.Telefono, p.Email, p.Direccion, p.Activo
            ORDER BY p.RazonSocial ASC, p.IdProveedor ASC
            """, nativeQuery = true)
    List<ProveedorConteo> listarConConteo(@Param("q") String q, @Param("soloActivos") int soloActivos);

    @Query(value = """
            SELECT p.IdProveedor AS id, p.RazonSocial AS razonSocial, p.CUIT AS cuit, p.Telefono AS telefono,
                   p.Email AS email, p.Direccion AS direccion, p.Activo AS activo,
                   COUNT(c.IdCompra) AS cantidadCompras
            FROM dbo.Proveedor p
            LEFT JOIN dbo.Compra c ON c.IdProveedor = p.IdProveedor
            WHERE p.IdProveedor = :id
            GROUP BY p.IdProveedor, p.RazonSocial, p.CUIT, p.Telefono, p.Email, p.Direccion, p.Activo
            """, nativeQuery = true)
    Optional<ProveedorConteo> buscarConConteoPorId(@Param("id") Integer id);
}