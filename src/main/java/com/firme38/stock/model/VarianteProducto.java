
package com.firme38.stock.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "VarianteProducto")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VarianteProducto {

    @Id
    @Column(name = "IdVariante")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "IdProducto", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "IdSegmento", nullable = false)
    private Segmento segmento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "IdTalle", nullable = false)
    private Talle talle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "IdColor", nullable = false)
    private Color color;

    @Column(name = "SKU", nullable = false)
    private String sku;

    @Column(name = "PrecioVenta", nullable = false)
    private BigDecimal precioVenta;

    @Column(name = "StockActual", nullable = false)
    private Integer stockActual;

    @Column(name = "StockMinimo", nullable = false)
    private Integer stockMinimo;
}
