package com.firme38.stock.model;

import com.firme38.stock.model.enums.TipoMovimiento;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "MovimientoStock")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MovimientoStock {

    @Id
    @Column(name = "IdMovimiento")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "IdVariante", nullable = false)
    private VarianteProducto varianteProducto;

    @Column(name = "IdUsuario", nullable = false)
    private Integer usuarioId;

    @Column(name = "Fecha", nullable = false)
    private LocalDateTime fecha;

    @Enumerated(EnumType.STRING)
    @Column(name = "TipoMovimiento", nullable = false)
    private TipoMovimiento tipo;

    @Column(name = "Cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "IdCompra")
    private Integer compraId;

    @Column(name = "IdVenta")
    private Integer ventaId;

    @Column(name = "Observacion")
    private String observacion;
}