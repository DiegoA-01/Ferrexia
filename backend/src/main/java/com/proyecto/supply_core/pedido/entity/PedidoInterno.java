package com.proyecto.supply_core.pedido.entity;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno;

import org.hibernate.annotations.BatchSize;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Pedido interno ("Necesito este producto", tabla {@code pedido_interno}): un usuario interno avisa a compras de algo
 * que hace falta. Lleva una o varias líneas: cada una es un producto del catálogo o una descripción libre.
 */
@Entity
@Table(name = "pedido_interno")
@Getter
@Setter
@NoArgsConstructor
public class PedidoInterno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(nullable = false, length = 30, updatable = false)
    private String consecutivo;

    /** Quien lo pidió. */
    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    /**
     * Qué hace falta (spec 039): una o varias líneas, cada una un producto del catálogo o una descripción libre. Las
     * columnas {@code producto_id}, {@code descripcion} y {@code cantidad} del pedido quedaron sin uso en V62.
     */
    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orden, id")
    @BatchSize(size = 50)
    private List<PedidoInternoLinea> lineas = new ArrayList<>();

    /** Sede donde hace falta, opcional. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id", updatable = false)
    private Sede sede;

    @Column(length = 500, updatable = false)
    private String nota;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoPedidoInterno estado = EstadoPedidoInterno.PENDIENTE;

    /** Lo que respondió compras. */
    @Column(length = 500)
    private String respuesta;

    @Column(name = "atendido_por_usuario_id")
    private Long atendidoPorUsuarioId;

    @Column(name = "atendido_en")
    private LocalDateTime atendidoEn;

    /** Solicitud de compra creada desde este pedido (spec 038), o {@code null} si no tiene. */
    @Column(name = "solicitud_compra_id")
    private Long solicitudCompraId;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /** Fija la fecha de creación al guardar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
