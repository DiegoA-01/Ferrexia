package com.proyecto.supply_core.proveedor.enums;

/** Cómo salió un aviso al proveedor (spec 051, columna {@code aviso_proveedor.medio}). */
public enum MedioAviso {
    /** Se envió al correo de contacto del proveedor. */
    EMAIL,
    /** El proveedor no tiene correo: compras copia el texto y lo manda por WhatsApp o por teléfono. */
    SIN_CORREO,
    /** La empresa apagó el correo de ese evento en la configuración de notificaciones. */
    CORREO_DESACTIVADO
}
