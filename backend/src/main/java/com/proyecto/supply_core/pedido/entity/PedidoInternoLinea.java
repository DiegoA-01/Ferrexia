package com.proyecto.supply_core.pedido.entity;

import java.math.BigDecimal;

import com.proyecto.supply_core.inventario.entity.Producto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Línea de un pedido interno (tabla {@code pedido_interno_linea}, spec 039): un producto del catálogo o una descripción
 * libre, con su cantidad opcional. Hereda la empresa del pedido.
 */
@Entity
@Table(name = "pedido_interno_linea")
@Getter
@Setter
@NoArgsConstructor
public class PedidoInternoLinea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_interno_id", nullable = false, updatable = false)
    private PedidoInterno pedido;

    /** Producto del catálogo, o {@code null} si se describe algo que aún no se maneja. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", updatable = false)
    private Producto producto;

    @Column(length = 300, updatable = false)
    private String descripcion;

    @Column(precision = 18, scale = 4, updatable = false)
    private BigDecimal cantidad;

    /** Posición de la línea dentro del pedido. */
    @Column(nullable = false, updatable = false)
    private int orden;
}
