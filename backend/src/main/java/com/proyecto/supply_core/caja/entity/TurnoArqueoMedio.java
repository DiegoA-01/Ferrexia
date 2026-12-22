package com.proyecto.supply_core.caja.entity;

import java.math.BigDecimal;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.caja.enums.MedioPago;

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
 * Montos de un medio de pago en un intento del arqueo (tabla {@code turno_arqueo_medio}, V82, spec 066): lo contado, lo
 * esperado y la diferencia, calculados por Java. Hay una fila por cada uno de los cinco medios en cada intento.
 */
@Entity
@Immutable
@Table(name = "turno_arqueo_medio")
@Getter
@Setter
@NoArgsConstructor
public class TurnoArqueoMedio {

    /** Identificador. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    /** Intento al que pertenece. */
    @Column(name = "intento_id", nullable = false, updatable = false)
    private Long intentoId;

    /** Medio de pago. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private MedioPago medio;

    /** Lo contado en ese medio. */
    @Column(nullable = false, precision = 18, scale = 2, updatable = false)
    private BigDecimal contado;

    /** Lo que debía haber según el libro de caja. */
    @Column(nullable = false, precision = 18, scale = 2, updatable = false)
    private BigDecimal esperado;

    /** Contado menos esperado. */
    @Column(nullable = false, precision = 18, scale = 2, updatable = false)
    private BigDecimal diferencia;

    /** La diferencia entra en la tolerancia. */
    @Column(nullable = false, updatable = false)
    private boolean cuadra;

    /** {@code false} si el valor se arrastró de un intento anterior en verde (no se volvió a contar). */
    @Column(nullable = false, updatable = false)
    private boolean recontado;
}
