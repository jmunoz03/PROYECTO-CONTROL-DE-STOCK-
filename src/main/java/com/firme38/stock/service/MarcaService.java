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

    public Marca buscarPorId(Integer id) {
        return marcaRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Marca no encontrada"));
    }
}