package com.proyecto.supply_core.proveedor.calificacion.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;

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
 * Pesos para calificar proveedores de un cuadrante (spec 059, tabla {@code pesos_calificacion_proveedor}). Una versión
 * activa por empresa y cuadrante; cambiar los pesos cierra la versión vigente y crea otra, y cada evaluación guarda la
 * versión que usó. La columna generada {@code activo_unico} no se mapea.
 */
@Entity
@Table(name = "pesos_calificacion_proveedor")
@Getter
@Setter
@NoArgsConstructor
public class PesosCalificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Cuadrante cuadrante;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal puntualidad;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal cantidad;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal calidad;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal precio;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal respuesta;

    @Column(nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal incidencias;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "vigente_desde", nullable = false, updatable = false)
    private LocalDateTime vigenteDesde;

    @Column(name = "vigente_hasta")
    private LocalDateTime vigenteHasta;

    /** Quien cambió los pesos; {@code null} si es la siembra inicial. */
    @Column(name = "usuario_id", updatable = false)
    private Long usuarioId;

    /**
     * Crea una versión activa.
     *
     * @param cuadrante cuadrante al que aplica
     * @param pesos     los seis pesos
     * @param usuarioId quien los cambió o {@code null} si es la siembra
     * @param desde     desde cuándo rigen
     */
    public PesosCalificacion(Cuadrante cuadrante, PesosIndicadores pesos, Long usuarioId, LocalDateTime desde) {
        this.cuadrante = cuadrante;
        this.puntualidad = pesos.puntualidad();
        this.cantidad = pesos.cantidad();
        this.calidad = pesos.calidad();
        this.precio = pesos.precio();
        this.respuesta = pesos.respuesta();
        this.incidencias = pesos.incidencias();
        this.usuarioId = usuarioId;
        this.vigenteDesde = desde;
        this.activo = true;
    }

    /**
     * @return los seis pesos de esta versión
     */
    public PesosIndicadores pesos() {
        return new PesosIndicadores(puntualidad, cantidad, calidad, precio, respuesta, incidencias);
    }

    /**
     * Cierra esta versión (deja de ser la vigente).
     *
     * @param hasta cuándo termina
     */
    public void cerrar(LocalDateTime hasta) {
        this.activo = false;
        this.vigenteHasta = hasta;
    }
}
