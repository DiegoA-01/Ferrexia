package com.proyecto.supply_core.inventario.entity;

import java.math.BigDecimal;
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
 * Presentación de un producto (tabla {@code producto_presentacion}, spec 045): cuántas unidades del producto trae su
 * caja, bolsa, paquete o rollo. El stock siempre va en la unidad del producto.
 */
@Entity
@Table(name = "producto_presentacion")
@Getter
@Setter
@NoArgsConstructor
public class ProductoPresentacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private Long productoId;

    /** Por ejemplo "Caja de 50". Único por producto. */
    @Column(nullable = false, length = 60)
    private String nombre;

    /** Unidades del producto que trae (mayor que cero). */
    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal cantidad;

    /** Código de barras propio (único en la empresa); {@code null} si no tiene. */
    @Column(name = "codigo_barras", length = 60)
    private String codigoBarras;

    /** Precio propio de la presentación; {@code null} = precio de la unidad × cantidad. */
    @Column(name = "precio_venta", precision = 18, scale = 2)
    private BigDecimal precioVenta;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
