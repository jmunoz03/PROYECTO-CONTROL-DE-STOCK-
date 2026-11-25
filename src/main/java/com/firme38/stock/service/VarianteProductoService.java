
package com.firme38.stock.service;

import com.firme38.stock.model.VarianteProducto;
import com.firme38.stock.repository.VarianteProductoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class VarianteProductoService {

    private final VarianteProductoRepository varianteProductoRepository;

    public VarianteProductoService(
            VarianteProductoRepository varianteProductoRepository) {
        this.varianteProductoRepository = varianteProductoRepository;
    }

    public List<VarianteProducto> listarTodas() {
        return varianteProductoRepository.findAll();
    }

    public VarianteProducto buscarPorId(Integer id) {
        return varianteProductoRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Variante de producto no encontrada"));
    }

    public List<VarianteProducto> listarPorProducto(Integer productoId) {
        return varianteProductoRepository.findByProducto_Id(productoId);
    }

    public VarianteProducto crear(VarianteProducto variante) {

        if (variante.getId() == null) {
            throw new IllegalArgumentException(
                    "La variante necesita un IdVariante porque SQL Server no lo genera automáticamente"
            );
        }

        return varianteProductoRepository.save(variante);
    }

    public VarianteProducto actualizar(Integer id, VarianteProducto datos) {

        VarianteProducto variante = buscarPorId(id);

        variante.setProducto(datos.getProducto());
        variante.setSegmento(datos.getSegmento());
        variante.setTalle(datos.getTalle());
        variante.setColor(datos.getColor());
        variante.setSku(datos.getSku());
        variante.setPrecioVenta(datos.getPrecioVenta());

        // El stock se modifica exclusivamente mediante SP_AjustarStock.

        variante.setStockMinimo(datos.getStockMinimo());

        return varianteProductoRepository.save(variante);
    }

    public void eliminar(Integer id) {
        VarianteProducto variante = buscarPorId(id);
        varianteProductoRepository.delete(variante);
    }
}
