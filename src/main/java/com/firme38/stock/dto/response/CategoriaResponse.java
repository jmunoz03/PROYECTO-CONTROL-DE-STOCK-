package com.firme38.stock.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoriaResponse {

    private Long id;

    private String nombre;

    private Boolean activo;
}