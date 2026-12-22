package com.proyecto.supply_core.caja.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;

import com.proyecto.supply_core.caja.enums.OrigenArqueo;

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
 * Un intento de conteo del arqueo de un turno (tabla {@code turno_arqueo_intento}, V82, spec 066), del cajero o de un
 * supervisor. Es inmutable: se crea y no se edita ni se borra. Sus montos por medio están en
 * {@link TurnoArqueoMedio}.
 */
@Entity
@Immutable
@Table(name = "turno_arqueo_intento")
@Getter
@Setter
@NoArgsConstructor
public class TurnoArqueoIntento {

    /** Identificador. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    /** Turno contado. */
    @Column(name = "turno_id", nullable = false, updatable = false)
    private Long turnoId;

    /** Quién contó: cajero o supervisor. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private OrigenArqueo origen;

    /** Número del intento dentro del turno y el origen (1, 2, 3...). */
    @Column(nullable = false, updatable = false)
    private int numero;

    /** Persona de la sesión que hizo el conteo. */
    @Column(name = "contado_por_usuario_id", nullable = false, updatable = false)
    private Long contadoPorUsuarioId;

    /** Conteo del efectivo por billete y moneda (JSON); {@code null} si se escribió solo el total. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conteo_denominaciones", updatable = false)
    private String conteoDenominaciones;

    /** Nota de quien contó, opcional. */
    @Column(length = 500, updatable = false)
    private String observacion;

    /** Todos los medios cuadraron en este intento. */
    @Column(name = "todo_cuadra", nullable = false, updatable = false)
    private boolean todoCuadra;

    /** Momento del intento (lo fija Java). */
    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;
}
