package com.firme38.stock.service;

import com.firme38.stock.model.Proveedor;
import com.firme38.stock.repository.ProveedorRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProveedorService {

    private final ProveedorRepository proveedorRepository;

    public ProveedorService(ProveedorRepository proveedorRepository) {
        this.proveedorRepository = proveedorRepository;
    }

    public List<Proveedor> listarTodos() {
        return proveedorRepository.findAll();
    }

    public Proveedor buscarPorId(Integer id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new ProveedorNoEncontradoException("Proveedor no encontrado"));
    }

    public static class ProveedorNoEncontradoException extends RuntimeException {
        public ProveedorNoEncontradoException(String message) {
            super(message);
        }
    }
}
