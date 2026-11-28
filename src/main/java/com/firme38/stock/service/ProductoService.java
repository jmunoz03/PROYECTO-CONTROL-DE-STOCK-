
package com.firme38.stock.service;

import com.firme38.stock.dto.request.ProductoRequest;
import com.firme38.stock.model.Categoria;
import com.firme38.stock.model.Marca;
import com.firme38.stock.model.Producto;
import com.firme38.stock.repository.CategoriaRepository;
import com.firme38.stock.repository.MarcaRepository;
import com.firme38.stock.repository.ProductoRepository;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Service
public class ProductoService {

    private static final String SP_CREAR_PRODUCTO = "{CALL dbo.SP_CrearProducto(?, ?, ?, ?, ?, ?, ?)}";

    private final ProductoRepository productoRepository;
    private final CategoriaRepository categoriaRepository;
    private final MarcaRepository marcaRepository;
    private final JdbcTemplate jdbcTemplate;

    public ProductoService(
            ProductoRepository productoRepository,
            CategoriaRepository categoriaRepository,
            MarcaRepository marcaRepository,
            JdbcTemplate jdbcTemplate) {
        this.productoRepository = productoRepository;
        this.categoriaRepository = categoriaRepository;
        this.marcaRepository = marcaRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Producto> listarTodos() {
        return productoRepository.findAll();
    }

    public List<Producto> listarActivos() {
        return productoRepository.findByActivoTrue();
    }

    public Producto buscarPorId(Integer id) {
        return productoRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Producto no encontrado"));
    }

    public List<Producto> listarPorCategoria(Integer categoriaId) {
        return productoRepository.findByCategoriaId(categoriaId);
    }

    @Transactional
    public Producto crear(ProductoRequest request) {
        String nombre = normalizarTextoRequerido(request.nombre(), "El nombre es obligatorio");
        if (nombre.length() > 100) {
            throw new IllegalArgumentException("El nombre no puede superar los 100 caracteres");
        }

        String descripcion = normalizarTextoOpcional(request.descripcion());
        if (descripcion != null && descripcion.length() > 500) {
            throw new IllegalArgumentException("La descripción no puede superar los 500 caracteres");
        }

        if (request.categoriaId() == null) {
            throw new IllegalArgumentException("La categoría es obligatoria");
        }
        if (request.marcaId() == null) {
            throw new IllegalArgumentException("La marca es obligatoria");
        }
        if (request.precioBase() == null) {
            throw new IllegalArgumentException("El precio base es obligatorio");
        }
        if (request.precioBase().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio base debe ser mayor o igual a 0");
        }

        Categoria categoria = categoriaRepository.findById(request.categoriaId())
                .orElseThrow(() -> new IllegalArgumentException("La categoría indicada no existe"));
        if (categoria.getActivo() == null || categoria.getActivo() != 1) {
            throw new IllegalArgumentException("La categoría indicada está inactiva y no puede utilizarse en nuevos productos");
        }
        Marca marca = marcaRepository.findById(request.marcaId())
                .orElseThrow(() -> new IllegalArgumentException("La marca indicada no existe"));
        if (marca.getActivo() == null || marca.getActivo() != 1) {
            throw new IllegalArgumentException("La marca indicada está inactiva y no puede utilizarse en nuevos productos");
        }

        Integer activo = Boolean.FALSE.equals(request.activo()) ? 0 : 1;
        Integer nuevoId = ejecutarSpCrearProducto(nombre, descripcion, request.precioBase(), request.categoriaId(), request.marcaId(), activo);

        return productoRepository.findById(nuevoId)
                .orElseThrow(() -> new IllegalStateException("El producto fue creado pero no se pudo recuperar"));
    }

    public Producto actualizar(Integer id, Producto datos) {

        Producto producto = buscarPorId(id);

        producto.setNombre(datos.getNombre());
        producto.setDescripcion(datos.getDescripcion());
        producto.setCategoria(datos.getCategoria());
        producto.setMarca(datos.getMarca());
        producto.setActivo(datos.getActivo());

        return productoRepository.save(producto);
    }

    public void eliminar(Integer id) {
        Producto producto = buscarPorId(id);
        productoRepository.delete(producto);
    }

    private Integer ejecutarSpCrearProducto(
            String nombre,
            String descripcion,
            BigDecimal precioBase,
            Integer categoriaId,
            Integer marcaId,
            Integer activo) {

        Integer idProducto = jdbcTemplate.execute((ConnectionCallback<Integer>) connection -> {
            try (CallableStatement statement = connection.prepareCall(SP_CREAR_PRODUCTO)) {
                statement.setString(1, nombre);
                if (descripcion == null) {
                    statement.setNull(2, Types.VARCHAR);
                } else {
                    statement.setString(2, descripcion);
                }
                statement.setBigDecimal(3, precioBase);
                statement.setInt(4, categoriaId);
                statement.setInt(5, marcaId);
                statement.setInt(6, activo);
                statement.registerOutParameter(7, Types.INTEGER);

                statement.execute();

                int id = statement.getInt(7);
                if (statement.wasNull() || id <= 0) {
                    throw new SQLException("No se recibió el ID del producto creado");
                }
                return id;
            }
        });

        if (idProducto == null) {
            throw new IllegalStateException("No se pudo crear el producto");
        }
        return idProducto;
    }

    private String normalizarTextoRequerido(String value, String mensajeError) {
        if (value == null) {
            throw new IllegalArgumentException(mensajeError);
        }
        String normalizado = value.trim();
        if (normalizado.isEmpty()) {
            throw new IllegalArgumentException(mensajeError);
        }
        return normalizado;
    }

    private String normalizarTextoOpcional(String value) {
        if (value == null) {
            return null;
        }
        String normalizado = value.trim();
        return normalizado.isEmpty() ? null : normalizado;
    }
}
