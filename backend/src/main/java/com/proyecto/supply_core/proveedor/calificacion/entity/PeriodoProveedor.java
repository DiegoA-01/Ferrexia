package com.proyecto.supply_core.proveedor.calificacion.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Puntaje de un proveedor en un periodo, que es un mes calendario (spec 059, D62; tabla {@code periodo_proveedor}).
 * Guarda el mínimo con que se juzgó. Una fila por proveedor y mes: es la marca que vuelve idempotente al job.
 */
@Entity
@Table(name = "periodo_proveedor")
@Getter
@NoArgsConstructor
public class PeriodoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "proveedor_id", nullable = false, updatable = false)
    private Long proveedorId;

    /** Primer día del mes. */
    @Column(nullable = false, updatable = false)
    private LocalDate periodo;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal puntaje;

    /** Evaluaciones nuevas que entraron al promedio. */
    @Column(nullable = false, updatable = false)
    private int evaluaciones;

    /** Puntaje mínimo vigente al procesar. */
    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal minimo;

    @Column(name = "bajo_minimo", nullable = false, updatable = false)
    private boolean bajoMinimo;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /**
     * @param proveedorId  proveedor
     * @param periodo      primer día del mes
     * @param puntaje      promedio de los scores del mes
     * @param evaluaciones cuántas evaluaciones entraron
     * @param minimo       mínimo vigente
     * @param bajoMinimo   si el puntaje quedó por debajo del mínimo
     */
    public PeriodoProveedor(Long proveedorId, LocalDate periodo, BigDecimal puntaje, int evaluaciones,
            BigDecimal minimo, boolean bajoMinimo) {
        this.proveedorId = proveedorId;
        this.periodo = periodo;
        this.puntaje = puntaje;
        this.evaluaciones = evaluaciones;
        this.minimo = minimo;
        this.bajoMinimo = bajoMinimo;
    }

    /** Fija la fecha de creación al insertar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
