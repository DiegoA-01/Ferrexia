package com.proyecto.supply_core.proveedor.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.proveedor.enums.MedioAviso;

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
 * Aviso enviado (o por enviar a mano) a un proveedor (tabla {@code aviso_proveedor}, spec 051). Nunca guarda el enlace
 * para cotizar: es una credencial de un solo uso.
 */
@Entity
@Table(name = "aviso_proveedor")
@Getter
@Setter
@NoArgsConstructor
public class AvisoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "proveedor_id", nullable = false, updatable = false)
    private Long proveedorId;

    /** RFQ del aviso ({@code null} en los de una orden). */
    @Column(name = "rfq_id", updatable = false)
    private Long rfqId;

    /** Orden del aviso ({@code null} en los de una RFQ). */
    @Column(name = "orden_id", updatable = false)
    private Long ordenId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 80, updatable = false)
    private EventoNotificacion evento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MedioAviso medio;

    /** Correo al que salió ({@code null} si no salió por correo). */
    @Column(length = 150, updatable = false)
    private String destino;

    @Column(nullable = false, length = 200, updatable = false)
    private String asunto;

    /** Texto del aviso, el mismo que se copia para WhatsApp. */
    @Column(nullable = false, length = 1000, updatable = false)
    private String mensaje;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
