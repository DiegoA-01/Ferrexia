package com.proyecto.supply_core.compra.rfq.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ítem del checklist de negociación copiado a una RFQ al abrirla (spec 059, tabla {@code rfq_checklist}). Al marcarlo
 * guarda quién y cuándo.
 */
@Entity
@Table(name = "rfq_checklist")
@Getter
@Setter
@NoArgsConstructor
public class RfqChecklist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "rfq_id", nullable = false, updatable = false)
    private Long rfqId;

    @Column(nullable = false, updatable = false, length = 200)
    private String item;

    @Column(nullable = false, updatable = false)
    private int orden;

    @Column(nullable = false)
    private boolean cumplido;

    /** Quien lo marcó; {@code null} si está sin marcar. */
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "marcado_en")
    private LocalDateTime marcadoEn;

    /**
     * @param rfqId RFQ a la que pertenece
     * @param item  texto del ítem
     * @param orden posición, de 1 a n
     */
    public RfqChecklist(Long rfqId, String item, int orden) {
        this.rfqId = rfqId;
        this.item = item;
        this.orden = orden;
    }
}
