package com.proyecto.supply_core.reporte.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.reporte.enums.IndicadorCompras;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Meta de un indicador de compras para una empresa (tabla {@code meta_compras}, spec 057). Cambiar la meta cierra la
 * vigente ({@code vigenteHasta}) y crea una nueva, así queda la historia.
 */
@Entity
@Table(name = "meta_compras")
@Getter
@Setter
@NoArgsConstructor
public class MetaCompras {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private IndicadorCompras indicador;

    @Column(name = "valor_meta", nullable = false, precision = 9, scale = 2)
    private BigDecimal valorMeta;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDateTime vigenteDesde;

    /** {@code null} mientras sea la vigente. */
    @Column(name = "vigente_hasta")
    private LocalDateTime vigenteHasta;

    /** Quién la puso. */
    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;
}
