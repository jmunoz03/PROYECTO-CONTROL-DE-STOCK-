package com.firme38.stock.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "Proveedor")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Proveedor {

    @Id
    @Column(name = "IdProveedor")
    private Integer id;

    @Column(name = "RazonSocial", nullable = false, length = 100)
    private String razonSocial;

    @Column(name = "CUIT", nullable = false, unique = true, length = 13)
    private String cuit;

    @Column(name = "Telefono", length = 20)
    private String telefono;

    @Column(name = "Email", length = 100)
    private String email;

    @Column(name = "Direccion", length = 150)
    private String direccion;

    @Column(name = "Activo", nullable = false)
    private Integer activo;
}
