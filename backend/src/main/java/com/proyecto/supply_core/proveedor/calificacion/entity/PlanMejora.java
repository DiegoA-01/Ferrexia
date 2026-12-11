package com.proyecto.supply_core.proveedor.calificacion.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;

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
 * Plan de mejora de un proveedor (spec 059, tabla {@code plan_mejora_proveedor}). Solo uno abierto o en curso por
 * proveedor (lo respalda la columna generada {@code abierto_unico}, que no se mapea). El {@code hallazgo} es interno
 * (puede nombrar el mínimo); al proveedor solo sale {@code aMejorar}, la acción y la fecha.
 */
@Entity
@Table(name = "plan_mejora_proveedor")
@Getter
@Setter
@NoArgsConstructor
public class PlanMejora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "proveedor_id", nullable = false, updatable = false)
    private Long proveedorId;

    /** Periodo que lo originó; {@code null} si lo abrió una persona. */
    @Column(name = "periodo_proveedor_id", updatable = false)
    private Long periodoProveedorId;

    @Column(nullable = false, length = 1000)
    private String hallazgo;

    /** Lo único del hallazgo que se comunica al proveedor: los indicadores más bajos y su valor. */
    @Column(name = "a_mejorar", length = 300)
    private String aMejorar;

    @Column(length = 1000)
    private String accion;

    @Column(name = "responsable_usuario_id")
    private Long responsableUsuarioId;

    @Column(name = "fecha_compromiso")
    private LocalDate fechaCompromiso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoPlanMejora estado = EstadoPlanMejora.ABIERTO;

    @Column(name = "aviso_proveedor_id")
    private Long avisoProveedorId;

    @Column(name = "comunicado_en")
    private LocalDateTime comunicadoEn;

    @Column(name = "observacion_cierre", length = 500)
    private String observacionCierre;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /** Quien lo abrió; {@code null} si lo abrió el job. */
    @Column(name = "creado_por_usuario_id", updatable = false)
    private Long creadoPorUsuarioId;

    @Column(name = "cerrado_en")
    private LocalDateTime cerradoEn;

    @Column(name = "cerrado_por_usuario_id")
    private Long cerradoPorUsuarioId;

    /** Fija la fecha de creación al insertar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
