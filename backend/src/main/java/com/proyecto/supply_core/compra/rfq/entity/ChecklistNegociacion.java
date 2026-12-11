package com.proyecto.supply_core.compra.rfq.entity;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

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
 * Ítem de la plantilla del checklist de negociación de la empresa (spec 059, tabla {@code checklist_negociacion}).
 * Sin cuadrante es un ítem general; con cuadrante solo se copia a las RFQ cuyo cuadrante más crítico es ese.
 */
@Entity
@Table(name = "checklist_negociacion")
@Getter
@Setter
@NoArgsConstructor
public class ChecklistNegociacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    /** Cuadrante al que aplica; {@code null} = ítem general. */
    @Enumerated(EnumType.STRING)
    private Cuadrante cuadrante;

    @Column(nullable = false, length = 200)
    private String item;

    @Column(nullable = false)
    private int orden;

    /**
     * @param cuadrante cuadrante o {@code null} si es general
     * @param item      texto del ítem
     * @param orden     posición en la plantilla
     */
    public ChecklistNegociacion(Cuadrante cuadrante, String item, int orden) {
        this.cuadrante = cuadrante;
        this.item = item;
        this.orden = orden;
    }
}
