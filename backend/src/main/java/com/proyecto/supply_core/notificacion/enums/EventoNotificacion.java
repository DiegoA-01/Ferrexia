package com.proyecto.supply_core.notificacion.enums;

/**
 * Eventos que generan notificaciones. El nombre se guarda tal cual en
 * {@code notificacion.evento} y {@code config_notificacion.evento} (V7 siembra su configuración).
 * Al agregar un evento nuevo, sembrar también sus canales en una migración.
 */
public enum EventoNotificacion {
    /** Un proveedor se registró en el portal y espera aprobación (destino: ADMIN_COMPRAS). */
    PROVEEDOR_PENDIENTE("Proveedor pendiente de aprobación"),
    /** Un producto quedó por debajo de su stock mínimo (destino: COMPRADOR). */
    STOCK_BAJO_MINIMO("Producto bajo stock mínimo"),
    /** Spec 026 (D17): una entrada dejó un producto por encima de su stock máximo (no se bloquea). */
    STOCK_SOBRE_MAXIMO("Producto sobre el stock máximo"),
    /** Spec 030 (D13): se vendió un producto sin existencia y quedó un faltante pendiente (destino: compras y bodega). */
    VENTA_SIN_EXISTENCIA("Venta sin existencia"),
    /** Una sede quedó bajo su mínimo propio o sin existencias, aunque el total de la empresa alcance (destino:
     *  COMPRADOR y ALMACENISTA). */
    STOCK_BAJO_SEDE("Una sede se quedó corta de un producto"),
    /** Resumen de la mañana con los productos que hay que pedir ya según su plazo de entrega (destino: COMPRADOR y
     *  ADMIN_COMPRAS). */
    REABASTECIMIENTO_DIARIO("Productos que hay que pedir hoy"),
    /** Una solicitud de compra espera aprobación (destino: el rol aprobador de la política). */
    SOLICITUD_PENDIENTE_APROBACION("Solicitud de compra pendiente de aprobación"),
    /** El aprobador decidió sobre una solicitud (destino: el solicitante). */
    SOLICITUD_DECIDIDA("Decisión sobre su solicitud de compra"),
    /** Una solicitud quedó APROBADA y puede pasar a RFQ (destino: COMPRADOR). */
    SOLICITUD_APROBADA("Solicitud de compra aprobada"),
    /** Un proveedor fue invitado a cotizar una RFQ abierta (destino: usuarios del proveedor). */
    RFQ_INVITACION("Invitación a cotizar"),
    /** Una RFQ se cerró (destino: comprador que la creó e invitados). */
    RFQ_CERRADA("Solicitud de cotización cerrada"),
    /** Una RFQ abierta se canceló (destino: invitados). */
    RFQ_CANCELADA("Solicitud de cotización cancelada"),
    /** Un proveedor envió su cotización (destino: comprador que creó la RFQ). */
    COTIZACION_RECIBIDA("Cotización recibida"),
    /** La IA leyó una cotización con dudas o falló; el comprador debe revisarla (destino: comprador de la RFQ). */
    EXTRACCION_REQUIERE_REVISION("Cotización por revisar"),
    /** Una adjudicación espera aprobación (destino: rol aprobador de la política). */
    ADJUDICACION_PENDIENTE_APROBACION("Adjudicación pendiente de aprobación"),
    /** Se aprobó o rechazó una adjudicación (destino: comprador que adjudicó). */
    ADJUDICACION_DECIDIDA("Decisión sobre la adjudicación"),
    /** La cotización del proveedor ganó (destino: usuarios del proveedor). */
    COTIZACION_SELECCIONADA("Su cotización fue seleccionada"),
    /** La cotización del proveedor no fue la elegida (spec 051; destino: correo del proveedor). */
    COTIZACION_NO_SELECCIONADA("Su cotización no fue seleccionada"),
    /** Compras envió la orden en PDF al correo del proveedor (spec 051; solo registro). */
    ORDEN_PDF_ENVIADO("Orden de compra en PDF"),
    /** Se emitió una orden de compra (destino: usuarios del proveedor). */
    ORDEN_EMITIDA("Nueva orden de compra"),
    /** La orden cambió de versión o se canceló (destino: usuarios del proveedor). */
    ORDEN_ACTUALIZADA("Orden de compra actualizada"),
    /** El proveedor aceptó, rechazó, preparó o despachó (destino: comprador que emitió). */
    ORDEN_RESPUESTA_PROVEEDOR("Respuesta del proveedor a la orden"),
    /** La orden fue despachada y llegará a bodega (destino: ALMACENISTA). */
    ORDEN_DESPACHADA("Mercancía despachada"),
    /** Se registró un pago de la orden (destino: usuarios del proveedor y comprador que emitió). */
    PAGO_REGISTRADO("Pago registrado"),
    /** Se anuló un pago de la orden (destino: usuarios del proveedor y comprador que emitió). */
    PAGO_ANULADO("Pago anulado"),
    /** Se recibió mercancía de la orden, con sus rechazos y faltantes (destino: proveedor y comprador que emitió). */
    RECEPCION_REGISTRADA("Mercancía recibida"),
    /** Llegó más de lo pedido y espera decisión (destino: COMPRADOR). */
    RECEPCION_EXCEDENTE("Mercancía de más por resolver"),
    /** Se cerró la recepción de la orden y se evaluó al proveedor (destino: proveedor y comprador que emitió). */
    RECEPCION_CERRADA("Recepción cerrada"),
    /** Una factura no cuadra con lo recibido y espera la decisión de compras (destino: ADMIN_COMPRAS). */
    FACTURA_EN_REVISION("Factura por revisar"),
    /** Compras aprobó o anularon una factura (destino: el administrativo que la registró). */
    FACTURA_DECIDIDA("Decisión sobre la factura"),
    /** Una solicitud pendiente va por el 80 % del tiempo para decidirse. */
    SOLICITUD_SLA_POR_VENCER("Solicitud por vencer en aprobación"),
    /** Una solicitud pendiente venció su tiempo y pasó a la política de mayor tramo. */
    SOLICITUD_ESCALADA("Solicitud escalada"),
    /** Un aprobador le delegó sus decisiones. */
    DELEGACION_ASIGNADA("Delegación de aprobación asignada"),
    /** El administrador de la empresa le pidió un informe de compras al área de compras. */
    INFORME_PEDIDO("Informe de compras pedido"),
    /** Alguien de la empresa avisó que necesita un producto (destino: COMPRADOR y ADMIN_COMPRAS). */
    PEDIDO_INTERNO("Pedido interno de un producto"),
    /** Compras respondió un pedido interno (destino: quien lo pidió). */
    PEDIDO_INTERNO_RESPONDIDO("Respuesta a tu pedido interno"),
    /** Un proveedor subió o actualizó su catálogo (destino: COMPRADOR y ADMIN_COMPRAS). */
    CATALOGO_ACTUALIZADO("Un proveedor actualizó su catálogo"),
    /** Se vendió un producto por debajo de su costo promedio (destino: ADMIN_SISTEMA y SUPERVISOR_VENTAS, spec 008). */
    PRECIO_BAJO_COSTO("Venta por debajo del costo"),
    /** Se intentó vender a crédito a un cliente en mora (destino: SUPERVISOR_VENTAS y ADMIN_SISTEMA, spec 007). */
    CREDITO_BLOQUEADO("Crédito bloqueado por mora"),
    /** Un cajero llegó en el día al umbral de anulaciones o de descuentos autorizados (destino: ADMIN_SISTEMA y
     *  SUPERVISOR_VENTAS, spec 010). */
    ALERTA_CAJERO("Alerta de cajero"),
    /** El área de compras envió un informe de compras al administrador de la empresa. */
    INFORME_RECIBIDO("Informe de compras recibido"),
    /** Un turno cerró con una diferencia de caja que pasa la tolerancia y espera la aprobación de un supervisor. */
    TURNO_DIFERENCIA("Diferencia de caja por aprobar"),
    /** El cuadre diario encontró ventas, inventario o caja que no cuadran (destino: ADMIN_SISTEMA, spec 009). */
    CUADRE_DESCUADRE("El cuadre diario encontró un descuadre"),
    /** Otra empresa del grupo envió mercancía que espera recepción (destino: quien recibe traslados, spec 035). */
    TRASLADO_GRUPO_ENVIADO("Traslado de mercancía por recibir"),
    /** Una orden pasó su fecha esperada sin llegar completa (destino: quien la emitió y ADMIN_COMPRAS, spec 057). */
    ENTREGA_ATRASADA("Entrega atrasada de una orden de compra"),
    /** Un indicador de compras del mes cerrado quedó por debajo de su meta (destino: ADMIN_SISTEMA y ADMIN_COMPRAS, spec 057). */
    INDICADOR_EN_ROJO("Indicador de compras por debajo de la meta"),
    /** Un producto crítico quedó con un solo proveedor activo (destino: quien gestiona la clasificación, spec 058). */
    FUENTE_UNICA("Producto crítico con un solo proveedor activo", false),
    /** Un proveedor quedó bajo el puntaje mínimo en un periodo y se abrió su plan de mejora (destino: ADMIN_SISTEMA,
     *  ADMINISTRADOR y ADMIN_COMPRAS, spec 059). */
    PLAN_MEJORA_ABIERTO("Plan de mejora de un proveedor abierto"),
    /** Un proveedor quedó en observación por dos periodos seguidos bajo el mínimo (destino: compras, spec 059). */
    PROVEEDOR_EN_OBSERVACION("Proveedor en observación"),
    /** Compras comunicó al proveedor su plan de mejora (spec 059; destino: correo del proveedor). */
    PLAN_MEJORA_COMUNICADO("Plan de mejora acordado"),
    /** Spec 061: la suscripción vence en 3 días o menos (destino: ADMIN_SISTEMA; obligatorio, la empresa no lo apaga). */
    SUSCRIPCION_POR_VENCER("Tu suscripción está por vencer", true),
    /** Spec 061: la suscripción venció y está en sus días de gracia (destino: ADMIN_SISTEMA; obligatorio). */
    SUSCRIPCION_EN_GRACIA("Tu suscripción venció", true),
    /** Spec 061: se suspendió el servicio por falta de pago (destino: ADMIN_SISTEMA; obligatorio). */
    SUSCRIPCION_SUSPENDIDA("Servicio suspendido por falta de pago", true);

    /** Asunto del correo. */
    private final String asunto;
    /** Si se entrega siempre, sin importar lo que la empresa configure. */
    private final boolean obligatorio;

    /**
     * @param asunto      asunto del correo
     * @param obligatorio {@code true} si la empresa no puede apagarlo
     */
    EventoNotificacion(String asunto, boolean obligatorio) {
        this.asunto = asunto;
        this.obligatorio = obligatorio;
    }

    /**
     * @param asunto asunto del correo
     */
    EventoNotificacion(String asunto) {
        this(asunto, false);
    }

    /**
     * Asunto legible para el correo.
     *
     * @return asunto
     */
    public String asunto() {
        return asunto;
    }

    /**
     * Indica si el evento se entrega siempre (bandeja y correo), fuera de la configuración de la empresa.
     *
     * @return {@code true} para los avisos de vencimiento de la suscripción
     */
    public boolean obligatorio() {
        return obligatorio;
    }
}
