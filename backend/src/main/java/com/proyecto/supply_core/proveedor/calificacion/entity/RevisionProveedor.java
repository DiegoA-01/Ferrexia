package com.proyecto.supply_core.proveedor.calificacion.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;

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

/**
 * Revisión de un proveedor del calendario de evaluaciones (spec 059, tabla {@code revision_proveedor}): nota, quién y
 * cuándo, con el cuadrante de ese momento y la percepción si aplica. Interna.
 */
@Entity
@Table(name = "revision_proveedor")
@Getter
@NoArgsConstructor
public class RevisionProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "proveedor_id", nullable = false, updatable = false)
    private Long proveedorId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Cuadrante cuadrante;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PercepcionProveedor percepcion;

    @Column(nullable = false, updatable = false, length = 1000)
    private String nota;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /**
     * @param proveedorId proveedor revisado
     * @param cuadrante   cuadrante crítico del proveedor al revisar o {@code null}
     * @param percepcion  percepción o {@code null}
     * @param nota        lo que se encontró
     * @param usuarioId   quien revisó
     */
    public RevisionProveedor(Long proveedorId, Cuadrante cuadrante, PercepcionProveedor percepcion, String nota,
            Long usuarioId) {
        this.proveedorId = proveedorId;
        this.cuadrante = cuadrante;
        this.percepcion = percepcion;
        this.nota = nota;
        this.usuarioId = usuarioId;
    }

    /** Fija la fecha de creación al insertar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
