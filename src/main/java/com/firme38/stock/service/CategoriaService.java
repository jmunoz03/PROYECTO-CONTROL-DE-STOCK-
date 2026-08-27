package com.firme38.stock.service;

import com.firme38.stock.dto.request.CategoriaRequest;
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

    public CategoriaResponse crear(CategoriaRequest request) {

        Categoria categoria = categoriaMapper.toEntity(request);

        Categoria guardada = categoriaRepository.save(categoria);

        return categoriaMapper.toResponse(guardada);
    }

    public List<CategoriaResponse> listar() {

        return categoriaRepository.findAll()
                .stream()
                .map(categoriaMapper::toResponse)
                .toList();
    }

    public CategoriaResponse buscarPorId(Long id) {

        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Categoría no encontrada con id: " + id)
                );

        return categoriaMapper.toResponse(categoria);
    }

    public CategoriaResponse actualizar(Long id, CategoriaRequest request) {

        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Categoría no encontrada con id: " + id)
                );

        categoria.setNombre(request.getNombre());

        Categoria actualizada = categoriaRepository.save(categoria);

        return categoriaMapper.toResponse(actualizada);
    }

    public void eliminar(Long id) {

        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Categoría no encontrada con id: " + id)
                );

        categoria.setActivo(false);

        categoriaRepository.save(categoria);
    }
}