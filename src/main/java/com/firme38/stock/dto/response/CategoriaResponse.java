package com.firme38.stock.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoriaResponse {

    private Integer id;

    private String nombre;

    private String descripcion;

    private Integer activo;

    private Long cantidadProductos;
}