
package com.firme38.stock.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "Segmento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Segmento {

    @Id
    @Column(name = "IdSegmento")
    private Integer id;

    @Column(name = "Nombre", nullable = false)
    private String nombre;
}
