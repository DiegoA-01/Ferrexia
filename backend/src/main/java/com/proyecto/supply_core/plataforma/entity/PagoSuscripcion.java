package com.proyecto.supply_core.plataforma.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.MetodoPagoSuscripcion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Pago de la suscripción de una empresa (tabla {@code pago_suscripcion}, spec 061). Solo se registra; no hay
 * pasarela. Es inmutable salvo su estado: un error se corrige anulando con motivo. Como {@link Suscripcion}, guarda
 * {@code empresa_id} pero no usa {@code @TenantId}: lo administra la plataforma.
 */
@Entity
@Table(name = "pago_suscripcion")
@Getter
@Setter
@NoArgsConstructor
public class PagoSuscripcion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(nullable = false, precision = 18, scale = 2, updatable = false)
    private BigDecimal valor;

    @Column(nullable = false, length = 3, updatable = false)
    private String moneda = "COP";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MetodoPagoSuscripcion metodo;

    @Column(length = 100, updatable = false)
    private String referencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoPagoSuscripcion estado;

    @Column(nullable = false, updatable = false)
    private Integer meses;

    @Column(name = "fecha_pago", nullable = false, updatable = false)
    private LocalDate fechaPago;

    @Column(length = 500, updatable = false)
    private String nota;

    /** Vencimiento que tenía la empresa justo antes de recibir este pago. */
    @Column(name = "vence_anterior")
    private LocalDate venceAnterior;

    /** Base desde la que cuenta el periodo que cubrió. */
    @Column(name = "periodo_desde")
    private LocalDate periodoDesde;

    /** Fin del periodo cubierto = nuevo vencimiento que dejó este pago. */
    @Column(name = "periodo_hasta")
    private LocalDate periodoHasta;

    @Column(name = "recibido_en")
    private LocalDateTime recibidoEn;

    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    /** Usuario de plataforma que lo registró. */
    @Column(name = "registrado_por", updatable = false)
    private Long registradoPor;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /** Fija la fecha de creación al insertar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
