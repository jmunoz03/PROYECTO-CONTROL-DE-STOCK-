package com.firme38.stock.service;

import com.firme38.stock.model.Marca;
import com.firme38.stock.repository.MarcaRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MarcaService {

    private final MarcaRepository marcaRepository;

    public MarcaService(MarcaRepository marcaRepository) {
        this.marcaRepository = marcaRepository;
    }

    public List<Marca> listarTodas() {
        return marcaRepository.findAll();
    }

    public Marca buscarPorId(Long id) {
        return marcaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Marca no encontrada"));
    }

    public Marca crear(Marca marca) {

        if (marcaRepository.existsByNombre(marca.getNombre())) {
            throw new RuntimeException("Ya existe una marca con ese nombre");
        }

        return marcaRepository.save(marca);
    }

    public Marca actualizar(Long id, Marca datos) {

        Marca marca = buscarPorId(id);

        marca.setNombre(datos.getNombre());
        marca.setDescripcion(datos.getDescripcion());
        marca.setActivo(datos.getActivo());

        return marcaRepository.save(marca);
    }

    public void eliminar(Long id) {
        Marca marca = buscarPorId(id);
        marcaRepository.delete(marca);
    }
}