package com.firme38.stock.service;

import com.firme38.stock.dto.request.VarianteProductoRequest;
import com.firme38.stock.model.VarianteProducto;
import com.firme38.stock.repository.ColorRepository;
import com.firme38.stock.repository.ProductoRepository;
import com.firme38.stock.repository.SegmentoRepository;
import com.firme38.stock.repository.TalleRepository;
import com.firme38.stock.repository.VarianteProductoRepository;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Service
public class VarianteProductoService {

    private static final String SP_CREAR_VARIANTE = "{CALL dbo.SP_CrearVariante(?, ?, ?, ?, ?, ?, ?, ?)}";
    private static final String SP_ACTUALIZAR_VARIANTE = "{CALL dbo.SP_ActualizarVariante(?, ?, ?, ?, ?, ?, ?, ?)}";

    private final VarianteProductoRepository varianteProductoRepository;
    private final ProductoRepository productoRepository;
    private final SegmentoRepository segmentoRepository;
    private final TalleRepository talleRepository;
    private final ColorRepository colorRepository;
    private final JdbcTemplate jdbcTemplate;

    public VarianteProductoService(
            VarianteProductoRepository varianteProductoRepository,
            ProductoRepository productoRepository,
            SegmentoRepository segmentoRepository,
            TalleRepository talleRepository,
            ColorRepository colorRepository,
            JdbcTemplate jdbcTemplate) {
        this.varianteProductoRepository = varianteProductoRepository;
        this.productoRepository = productoRepository;
        this.segmentoRepository = segmentoRepository;
        this.talleRepository = talleRepository;
        this.colorRepository = colorRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<VarianteProducto> listarTodas() {
        return varianteProductoRepository.findAll();
    }

    public VarianteProducto buscarPorId(Integer id) {
        return varianteProductoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Variante de producto no encontrada"));
    }

    public List<VarianteProducto> listarPorProducto(Integer productoId) {
        return varianteProductoRepository.findByProducto_Id(productoId);
    }

    @Transactional
    public VarianteProducto crear(VarianteProductoRequest request) {
        DatosVariante datos = validarYNormalizar(request, null);

        Integer nuevoId = jdbcTemplate.execute((ConnectionCallback<Integer>) connection -> {
            try (CallableStatement statement = connection.prepareCall(SP_CREAR_VARIANTE)) {
                statement.setInt(1, datos.productoId());
                statement.setInt(2, datos.segmentoId());
                statement.setInt(3, datos.talleId());
                statement.setInt(4, datos.colorId());
                statement.setString(5, datos.sku());
                statement.setBigDecimal(6, datos.precioVenta());
                statement.setInt(7, datos.stockMinimo());
                statement.registerOutParameter(8, Types.INTEGER);
                statement.execute();

                int id = statement.getInt(8);
                if (statement.wasNull() || id <= 0) {
                    throw new SQLException("No se recibió el ID de la variante creada");
                }
                return id;
            }
        });

        if (nuevoId == null) {
            throw new IllegalStateException("No se pudo crear la variante");
        }

        return varianteProductoRepository.findById(nuevoId)
                .orElseThrow(() -> new IllegalStateException("La variante fue creada pero no se pudo recuperar"));
    }

    @Transactional
    public VarianteProducto actualizar(Integer id, VarianteProductoRequest request) {
        VarianteProducto existente = buscarPorId(id);
        DatosVariante datos = validarYNormalizar(request, id);

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement statement = connection.prepareCall(SP_ACTUALIZAR_VARIANTE)) {
                statement.setInt(1, existente.getId());
                statement.setInt(2, datos.productoId());
                statement.setInt(3, datos.segmentoId());
                statement.setInt(4, datos.talleId());
                statement.setInt(5, datos.colorId());
                statement.setString(6, datos.sku());
                statement.setBigDecimal(7, datos.precioVenta());
                statement.setInt(8, datos.stockMinimo());
                statement.execute();
                return null;
            }
        });

        return varianteProductoRepository.findById(existente.getId())
                .orElseThrow(() -> new IllegalStateException("La variante fue actualizada pero no se pudo recuperar"));
    }

    @Transactional
    public void eliminar(Integer id) {
        buscarPorId(id);
        throw new IllegalArgumentException("La eliminación de variantes no está habilitada desde la aplicación. Las variantes con historial deben conservarse.");
    }

    private DatosVariante validarYNormalizar(VarianteProductoRequest request, Integer idActual) {
        if (request.productoId() == null) throw new IllegalArgumentException("El producto es obligatorio");
        if (request.segmentoId() == null) throw new IllegalArgumentException("El segmento es obligatorio");
        if (request.talleId() == null) throw new IllegalArgumentException("El talle es obligatorio");
        if (request.colorId() == null) throw new IllegalArgumentException("El color es obligatorio");

        String sku = request.sku() == null ? "" : request.sku().trim();
        if (sku.isEmpty()) throw new IllegalArgumentException("El SKU es obligatorio");
        if (sku.length() > 30) throw new IllegalArgumentException("El SKU no puede superar los 30 caracteres");

        BigDecimal precioVenta = request.precioVenta();
        if (precioVenta == null) throw new IllegalArgumentException("El precio de venta es obligatorio");
        if (precioVenta.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException("El precio de venta debe ser mayor o igual a 0");

        Integer stockMinimo = request.stockMinimo();
        if (stockMinimo == null) throw new IllegalArgumentException("El stock mínimo es obligatorio");
        if (stockMinimo < 0) throw new IllegalArgumentException("El stock mínimo no puede ser negativo");

        productoRepository.findById(request.productoId())
                .orElseThrow(() -> new IllegalArgumentException("El producto indicado no existe"));
        segmentoRepository.findById(request.segmentoId())
                .orElseThrow(() -> new IllegalArgumentException("El segmento indicado no existe"));
        talleRepository.findById(request.talleId())
                .orElseThrow(() -> new IllegalArgumentException("El talle indicado no existe"));
        colorRepository.findById(request.colorId())
                .orElseThrow(() -> new IllegalArgumentException("El color indicado no existe"));

        varianteProductoRepository.findBySku(sku).ifPresent(v -> {
            if (idActual == null || !v.getId().equals(idActual)) {
                throw new IllegalArgumentException("Ya existe una variante con el SKU indicado");
            }
        });

        varianteProductoRepository.findByProducto_IdAndSegmento_IdAndTalle_IdAndColor_Id(
                request.productoId(), request.segmentoId(), request.talleId(), request.colorId()
        ).ifPresent(v -> {
            if (idActual == null || !v.getId().equals(idActual)) {
                throw new IllegalArgumentException("Ya existe una variante con la misma combinación de producto, segmento, talle y color");
            }
        });

        return new DatosVariante(request.productoId(), request.segmentoId(), request.talleId(), request.colorId(), sku, precioVenta, stockMinimo);
    }

    private record DatosVariante(
            Integer productoId,
            Integer segmentoId,
            Integer talleId,
            Integer colorId,
            String sku,
            BigDecimal precioVenta,
            Integer stockMinimo
    ) {}
}
