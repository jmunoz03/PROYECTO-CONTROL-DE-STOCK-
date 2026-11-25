
package com.firme38.stock.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "Color")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Color {

    @Id
    @Column(name = "IdColor")
    private Integer id;

    @Column(name = "Nombre", nullable = false)
    private String nombre;
}
