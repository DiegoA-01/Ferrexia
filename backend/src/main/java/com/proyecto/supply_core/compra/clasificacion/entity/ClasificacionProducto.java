package com.proyecto.supply_core.compra.clasificacion.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.TenantId;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;
import com.proyecto.supply_core.inventario.entity.Producto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Clasificación de un producto en un recálculo (tabla {@code clasificacion_producto}, spec 058): Kraljic y ABC-XYZ. Una
 * fila por unidad y recálculo; la vigente tiene {@code vigente = true} y las demás son la historia. La columna
 * {@code vigente_producto} la genera la base (impide dos vigentes del mismo producto) y no se mapea.
 */
@Entity
@Table(name = "clasificacion_producto")
@Getter
@Setter
@NoArgsConstructor
public class ClasificacionProducto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Empresa dueña del registro. La asigna Hibernate al guardar y filtra toda consulta ({@code @TenantId}). */
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private Long productoId;

    /** El producto, solo para leer su código y nombre (no se escribe por aquí). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", insertable = false, updatable = false)
    private Producto producto;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_unidad", nullable = false, length = 20)
    private TipoUnidad tipoUnidad;

    /** Kraljic que calculó el motor; {@code null} en una variante o en una corrección de un producto sin historia. */
    @Enumerated(EnumType.STRING)
    @Column(name = "cuadrante_calculado", length = 20)
    private Cuadrante cuadranteCalculado;

    /** Cuadrante elegido por una persona; manda sobre el calculado y se arrastra en cada recálculo. */
    @Enumerated(EnumType.STRING)
    @Column(name = "cuadrante_manual", length = 20)
    private Cuadrante cuadranteManual;

    @Column(name = "justificacion_manual", length = 500)
    private String justificacionManual;

    @Column(name = "manual_usuario_id")
    private Long manualUsuarioId;

    @Column(name = "manual_en")
    private LocalDateTime manualEn;

    /** Con menos de 3 compras en la ventana: se muestra rutinario hasta tener historia. */
    @Column(nullable = false)
    private boolean provisional;

    @Column(name = "gasto_12m", precision = 18, scale = 2)
    private BigDecimal gasto12m;

    /** Porcentaje del gasto total de la empresa (0 a 100). */
    @Column(name = "participacion_gasto", precision = 7, scale = 4)
    private BigDecimal participacionGasto;

    @Column(name = "compras_12m")
    private Integer compras12m;

    @Column(name = "proveedores_activos")
    private Integer proveedoresActivos;

    @Column(name = "plazo_dias")
    private Integer plazoDias;

    /** Cumplimiento de 0 a 100; {@code null} sin evaluaciones. */
    @Column(precision = 5, scale = 2)
    private BigDecimal cumplimiento;

    @Column(name = "puntaje_riesgo", precision = 5, scale = 2)
    private BigDecimal puntajeRiesgo;

    /** A, B o C. */
    @Column(name = "clase_abc", length = 1, columnDefinition = "CHAR(1)")
    private String claseAbc;

    /** X, Y o Z; {@code null} sin salidas. */
    @Column(name = "clase_xyz", length = 1, columnDefinition = "CHAR(1)")
    private String claseXyz;

    @Column(name = "valor_salidas_12m", precision = 18, scale = 2)
    private BigDecimal valorSalidas12m;

    @Column(name = "coef_variacion", precision = 9, scale = 4)
    private BigDecimal coefVariacion;

    /** Quién pidió el recálculo o la corrección; {@code null} si fue la tarea programada. */
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "calculado_en", nullable = false)
    private LocalDateTime calculadoEn;

    @Column(nullable = false)
    private boolean vigente = true;

    /**
     * El cuadrante que cuenta: el manual si existe, si no el calculado.
     *
     * @return cuadrante efectivo; {@code null} en una variante
     */
    public Cuadrante cuadranteEfectivo() {
        return cuadranteManual != null ? cuadranteManual : cuadranteCalculado;
    }

    /**
     * @return {@code true} si la unidad es crítica (estratégica o cuello de botella) con a lo sumo un proveedor activo
     */
    public boolean esFuenteUnica() {
        Cuadrante efectivo = cuadranteEfectivo();
        return efectivo != null && efectivo.critico() && proveedoresActivos != null && proveedoresActivos <= 1;
    }
}
