package com.proyecto.supply_core.caja.entity;

import java.time.LocalDateTime;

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
 * Soporte opcional de un medio del arqueo (tabla {@code turno_arqueo_soporte}, V82, spec 066): cierre del datáfono o
 * reporte del banco. El archivo vive en {@code documento} con {@code entidad_tipo = TURNO_CAJA}.
 */
@Entity
@Immutable
@Table(name = "turno_arqueo_soporte")
@Getter
@Setter
@NoArgsConstructor
public class TurnoArqueoSoporte {

    /** Identificador. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    /** Turno al que pertenece el soporte. */
    @Column(name = "turno_id", nullable = false, updatable = false)
    private Long turnoId;

    /** Medio de pago que respalda. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private MedioPago medio;

    /** Documento guardado con el archivo. */
    @Column(name = "documento_id", nullable = false, updatable = false)
    private Long documentoId;

    /** Persona que lo subió. */
    @Column(name = "subido_por_usuario_id", nullable = false, updatable = false)
    private Long subidoPorUsuarioId;

    /** Momento de la subida (lo fija Java). */
    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;
}
