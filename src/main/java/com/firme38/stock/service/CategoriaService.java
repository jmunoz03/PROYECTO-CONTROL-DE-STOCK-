package com.firme38.stock.service;

import com.firme38.stock.dto.response.CategoriaResponse;
import com.firme38.stock.mapper.CategoriaMapper;
import com.firme38.stock.model.Categoria;
import com.firme38.stock.repository.CategoriaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;
    private final CategoriaMapper categoriaMapper;

    public List<CategoriaResponse> listar() {

        return categoriaRepository.findAll()
                .stream()
                .map(categoriaMapper::toResponse)
                .toList();
    }

    public CategoriaResponse buscarPorId(Integer id) {

        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Categoría no encontrada con id: " + id
                        )
                );

        return categoriaMapper.toResponse(categoria);
    }
}