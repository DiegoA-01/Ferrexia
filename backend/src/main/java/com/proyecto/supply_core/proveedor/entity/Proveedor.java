package com.proyecto.supply_core.proveedor.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;

import org.hibernate.annotations.TenantId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Proveedor (tabla {@code proveedor}). Sus usuarios del portal son filas de {@code usuario}
 * con {@code proveedor_id} y rol PROVEEDOR. Nunca se borra: cambia de {@link EstadoProveedor}.
 */
@Entity
@Table(name = "proveedor")
@Getter
@Setter
@NoArgsConstructor
public class Proveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "razon_social", nullable = false, length = 200)
    private String razonSocial;

    /** Sin puntos ni espacios; dígito de verificación opcional tras guion (900123456-7). */
    /** NIT; opcional desde la spec 026 (alta corta de un proveedor desde el producto, V49). */
    @Column(length = 30)
    private String nit;

    @Column(name = "correo_contacto", length = 150)
    private String correoContacto;

    @Column(length = 30)
    private String telefono;

    @Column(length = 250)
    private String direccion;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitud;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitud;

    /** Promedio de evaluaciones (paso 9, UC-14); {@code null} mientras no haya datos. */
    @Column(name = "score_actual", precision = 5, scale = 2)
    private BigDecimal scoreActual;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoProveedor estado = EstadoProveedor.PENDIENTE;

    /** Motivo del rechazo o la suspensión. */
    @Column(name = "motivo_estado", length = 500)
    private String motivoEstado;

    /** Usuario (ADMIN_COMPRAS) que hizo la última revisión. */
    @Column(name = "revisado_por_usuario_id")
    private Long revisadoPorUsuarioId;

    @Column(name = "revisado_en")
    private LocalDateTime revisadoEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    /** Cuándo se eliminó (borrado lógico, spec 046); {@code null} si está vigente. Libera su NIT. */
    @Column(name = "eliminado_en")
    private LocalDateTime eliminadoEn;

    /** Quien lo eliminó (spec 046); {@code null} si está vigente. */
    @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "eliminado_por")
    private com.proyecto.supply_core.usuario.entity.Usuario eliminadoPor;

    /** Desde cuándo está en observación (spec 059, D43); {@code null} si no lo está. Interno, no sale al proveedor. */
    @Column(name = "en_observacion_desde")
    private LocalDateTime enObservacionDesde;

    /** Por qué quedó en observación (spec 059). */
    @Column(name = "en_observacion_motivo", length = 300)
    private String enObservacionMotivo;

    /** Percepción de la empresa sobre el proveedor (spec 059); solo en proveedores críticos. Interna. */
    @Enumerated(EnumType.STRING)
    @Column(name = "percepcion")
    private com.proyecto.supply_core.proveedor.enums.PercepcionProveedor percepcion;

    /** Categorías que el proveedor puede cotizar (UC-06: solo se invitan proveedores habilitados en la categoría). */
    @ManyToMany
    @JoinTable(name = "proveedor_categoria",
            joinColumns = @JoinColumn(name = "proveedor_id"),
            inverseJoinColumns = @JoinColumn(name = "categoria_producto_id"))
    private Set<CategoriaProducto> categorias = new HashSet<>();

    /**
     * @return {@code true} si el proveedor fue eliminado (borrado lógico, spec 046)
     */
    public boolean estaEliminado() {
        return eliminadoEn != null;
    }

    /**
     * Un proveedor en observación (spec 059) sigue habilitado: solo cambia cómo se le invita a una RFQ.
     *
     * @return {@code true} si tiene la marca "en observación"
     */
    public boolean estaEnObservacion() {
        return enObservacionDesde != null;
    }

    /**
     * Un proveedor solo opera (se invita, se le compra, entra al portal) si está habilitado y no eliminado.
     *
     * @return {@code true} si está HABILITADO y vigente
     */
    public boolean puedeOperar() {
        return estado == EstadoProveedor.HABILITADO && eliminadoEn == null;
    }

    /**
     * @return {@code "ELIMINADO"} si fue eliminado; si no, el nombre del estado (para mensajes de error)
     */
    public String estadoParaMensaje() {
        return estaEliminado() ? "ELIMINADO" : String.valueOf(estado);
    }

    /** Fija la fecha de creación al insertar. */
    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }
}
