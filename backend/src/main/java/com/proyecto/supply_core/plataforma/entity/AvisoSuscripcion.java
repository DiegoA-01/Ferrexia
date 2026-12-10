package com.proyecto.supply_core.plataforma.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.proyecto.supply_core.plataforma.enums.TipoAvisoSuscripcion;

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
 * Aviso de vencimiento ya enviado (tabla {@code aviso_suscripcion}, spec 061). El único (empresa, vencimiento, tipo,
 * día) hace idempotente el proceso diario. Tabla de la plataforma: sin {@code @TenantId}.
 */
@Entity
@Table(name = "aviso_suscripcion")
@Getter
@Setter
@NoArgsConstructor
public class AvisoSuscripcion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "vence_en", nullable = false, updatable = false)
    private LocalDate venceEn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoAvisoSuscripcion tipo;

    @Column(nullable = false, updatable = false)
    private LocalDate dia;

    /** Cuántos administradores recibieron el aviso. */
    @Column(nullable = false)
    private int destinatarios;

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
