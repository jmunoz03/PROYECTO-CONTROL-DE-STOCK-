package com.firme38.stock.service;

import com.firme38.stock.model.VarianteProducto;
import com.firme38.stock.repository.VarianteProductoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class VarianteProductoService {

    private final VarianteProductoRepository varianteProductoRepository;

    public VarianteProductoService(VarianteProductoRepository varianteProductoRepository) {
        this.varianteProductoRepository = varianteProductoRepository;
    }

    public List<VarianteProducto> listarTodas() {
        return varianteProductoRepository.findAll();
    }

    public VarianteProducto buscarPorId(Long id) {
        return varianteProductoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Variante de producto no encontrada"));
    }

    public List<VarianteProducto> listarPorProducto(Long productoId) {
        return varianteProductoRepository.findByProductoId(productoId);
    }

    public VarianteProducto crear(VarianteProducto variante) {
        return varianteProductoRepository.save(variante);
    }

    public VarianteProducto actualizar(Long id, VarianteProducto datos) {

        VarianteProducto variante = buscarPorId(id);

        variante.setProducto(datos.getProducto());
        variante.setTalle(datos.getTalle());
        variante.setStockActual(datos.getStockActual());
        variante.setStockMinimo(datos.getStockMinimo());
        variante.setActivo(datos.getActivo());

        return varianteProductoRepository.save(variante);
    }

    public void eliminar(Long id) {
        VarianteProducto variante = buscarPorId(id);
        varianteProductoRepository.delete(variante);
    }
}