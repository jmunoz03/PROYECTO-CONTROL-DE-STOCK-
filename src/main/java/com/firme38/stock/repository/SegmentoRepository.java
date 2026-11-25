
package com.firme38.stock.repository;

import com.firme38.stock.model.Segmento;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SegmentoRepository
        extends JpaRepository<Segmento, Integer> {
}
