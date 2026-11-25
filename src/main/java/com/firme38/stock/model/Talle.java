
package com.firme38.stock.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "Talle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Talle {

    @Id
    @Column(name = "IdTalle")
    private Integer id;

    @Column(name = "Descripcion", nullable = false)
    private String descripcion;
}
