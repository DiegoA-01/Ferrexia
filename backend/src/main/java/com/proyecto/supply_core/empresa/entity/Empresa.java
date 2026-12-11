package com.proyecto.supply_core.empresa.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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
 * Empresa cliente del SaaS (tabla {@code empresa}); es el tenant al que pertenecen todos los datos de negocio.
 * Cada empresa edita solo la suya; el alta y la baja las hará la consola de la plataforma (fase 2).
 */
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "empresa")
@Getter
@Setter
@NoArgsConstructor
public class Empresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "razon_social", nullable = false, length = 200)
    private String razonSocial;

    /** Nombre comercial o marca que ve el cliente (spec 060); la razón social queda para los documentos legales. */
    @Column(name = "nombre_comercial", nullable = false, length = 150)
    private String nombreComercial;

    /** Correo de contacto de la empresa (spec 060); distinto del correo de ingreso del administrador. */
    @Column(name = "correo_empresa", length = 150)
    private String correoEmpresa;

    /** Teléfono del administrador, guardado como dato de contacto de la empresa (spec 060). */
    @Column(name = "telefono_admin", length = 20)
    private String telefonoAdmin;

    /** Correo de emergencia opcional (spec 060). */
    @Column(name = "correo_emergencia", length = 150)
    private String correoEmergencia;

    /** Subdominio del POS en minúsculas (spec 060); solo se guarda y valida, no enruta. */
    @Column(length = 63)
    private String subdominio;

    /** NIT; puede repetirse solo entre empresas del mismo grupo (spec 060: lo exige Java, no la base). */
    @Column(nullable = false, length = 30)
    private String nit;

    /** Grupo al que pertenece la empresa (spec 035); {@code null} si no tiene. Lo asigna la consola de la plataforma. */
    @Column(name = "grupo_id")
    private Long grupoId;

    /** Identifica a la empresa en las rutas públicas (p. ej. el autorregistro de proveedores). */
    @Column(name = "codigo_publico", nullable = false, unique = true, length = 40)
    private String codigoPublico;

    @Column(name = "direccion_principal", length = 250)
    private String direccionPrincipal;

    /** Código ISO 4217 (p. ej. COP). */
    @Column(name = "moneda_base", nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String monedaBase;

    /** Tope de los anticipos como porcentaje del total de la orden (0 a 100). */
    @Column(name = "tope_anticipo_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal topeAnticipoPct = new BigDecimal("50.00");

    /** Diferencia aceptada entre la factura y lo recibido, en porcentaje del total esperado (0 a 100). */
    @Column(name = "tolerancia_factura_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal toleranciaFacturaPct = new BigDecimal("1.00");

    /** Diferencia aceptada entre la factura y lo recibido, en monto fijo (se acepta si cumple cualquiera de las dos). */
    @Column(name = "tolerancia_factura_monto", nullable = false, precision = 18, scale = 2)
    private BigDecimal toleranciaFacturaMonto = new BigDecimal("0.00");

    /** Horas que tiene una solicitud pendiente para decidirse antes de escalar (0 = sin SLA). */
    @Column(name = "sla_aprobacion_horas", nullable = false)
    private int slaAprobacionHoras = 24;

    /** Días hábiles que suele tardar un pedido en llegar; lo usan los productos sin plazo propio. */
    @Column(name = "plazo_entrega_dias_defecto", nullable = false)
    private int plazoEntregaDiasDefecto = 5;

    /** Días hábiles de colchón por retrasos o picos de consumo; lo usan los productos sin valor propio. */
    @Column(name = "dias_seguridad_defecto", nullable = false)
    private int diasSeguridadDefecto = 2;

    /** Días de calendario que debe cubrir lo que se pide, contados desde que llega. */
    @Column(name = "dias_cobertura_defecto", nullable = false)
    private int diasCoberturaDefecto = 30;

    /** El dueño delegó en el jefe de compras fijar los precios de venta. */
    @Column(name = "precios_delegados_compras", nullable = false)
    private boolean preciosDelegadosCompras;

    /** Diferencia de caja aceptada sin aprobación de un supervisor, por medio de pago (decisión D6, V33). */
    @Column(name = "tolerancia_diferencia_caja", nullable = false, precision = 18, scale = 2)
    private BigDecimal toleranciaDiferenciaCaja = new BigDecimal("2000.00");

    /** Bodega a la que va la mercancía devuelta en mal estado; {@code null} = no reingresa (spec 006, V35). */
    @Column(name = "bodega_averias_id")
    private Long bodegaAveriasId;

    /** Anulaciones de un cajero en un día que disparan la alerta al dueño (spec 010, V39). */
    @Column(name = "umbral_anulaciones_dia", nullable = false)
    private int umbralAnulacionesDia = 3;

    /** Ventas con descuento o precio autorizado de un cajero en un día que disparan la alerta (spec 010, V39). */
    @Column(name = "umbral_descuentos_dia", nullable = false)
    private int umbralDescuentosDia = 5;

    /** Meta de ventas netas por día (spec 040, V63); {@code null} = sin meta, el tablero usa el promedio de 30 días. */
    @Column(name = "meta_ventas_dia", precision = 18, scale = 2)
    private BigDecimal metaVentasDia;

    /** Porcentaje acumulado de gasto hasta donde un producto tiene impacto alto en Kraljic (spec 058, V74). */
    @Column(name = "kraljic_umbral_impacto", nullable = false, precision = 5, scale = 2)
    private BigDecimal kraljicUmbralImpacto = new BigDecimal("80.00");

    /** Puntaje de riesgo de suministro desde el cual el riesgo es alto en Kraljic (spec 058, V74). */
    @Column(name = "kraljic_umbral_riesgo", nullable = false, precision = 5, scale = 2)
    private BigDecimal kraljicUmbralRiesgo = new BigDecimal("50.00");

    /** Coeficiente de variación bajo el cual la demanda es X (spec 058, V74). */
    @Column(name = "xyz_umbral_x", nullable = false, precision = 4, scale = 2)
    private BigDecimal xyzUmbralX = new BigDecimal("0.50");

    /** Coeficiente de variación sobre el cual la demanda es Z (spec 058, V74). */
    @Column(name = "xyz_umbral_z", nullable = false, precision = 4, scale = 2)
    private BigDecimal xyzUmbralZ = new BigDecimal("1.00");

    /** Proveedores mínimos para un producto estratégico (spec 058, V74). */
    @Column(name = "min_prov_estrategico", nullable = false)
    private int minProvEstrategico = 2;

    /** Proveedores mínimos para un producto apalancado (spec 058, V74). */
    @Column(name = "min_prov_apalancado", nullable = false)
    private int minProvApalancado = 3;

    /** Proveedores mínimos para un producto cuello de botella (spec 058, V74). */
    @Column(name = "min_prov_cuello_botella", nullable = false)
    private int minProvCuelloBotella = 2;

    /** Proveedores mínimos para un producto rutinario (spec 058, V74). */
    @Column(name = "min_prov_rutinario", nullable = false)
    private int minProvRutinario = 1;

    /** Puntaje mínimo de un proveedor en un periodo, de 0 a 100 (spec 059, V78). */
    @Column(name = "puntaje_minimo_proveedor", nullable = false, precision = 5, scale = 2)
    private java.math.BigDecimal puntajeMinimoProveedor = new java.math.BigDecimal("70.00");

    /** Clave del logo en el almacenamiento (spec 062, V77); {@code null} = sin logo. Nunca sale por la API. */
    @Column(name = "logo_clave", length = 500)
    private String logoClave;

    /** Tipo MIME del logo ({@code image/png} o {@code image/jpeg}), decidido por la firma del archivo (spec 062). */
    @Column(name = "logo_mime", length = 40)
    private String logoMime;

    /** Teléfono principal que se imprime en tiquetes y PDF (spec 062). */
    @Column(name = "telefono_principal", length = 20)
    private String telefonoPrincipal;

    /** Teléfono secundario opcional (spec 062). */
    @Column(name = "telefono_secundario", length = 20)
    private String telefonoSecundario;

    /** Horario de atención en texto libre (spec 062). */
    @Column(name = "horario_atencion", length = 250)
    private String horarioAtencion;

    /** Pie del tiquete: texto de hasta 6 líneas (spec 062). */
    @Column(name = "pie_factura", length = 500)
    private String pieFactura;

    @Column(name = "creado_en", nullable = false, updatable = false, insertable = false)
    private LocalDateTime creadoEn;
}
