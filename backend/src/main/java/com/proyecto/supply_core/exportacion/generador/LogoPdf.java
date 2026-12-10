package com.proyecto.supply_core.exportacion.generador;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.lowagie.text.Image;

/**
 * Convierte los bytes del logo de la empresa en una imagen de OpenPDF (spec 062). El PDF nunca falla por el logo: si
 * los bytes no se pueden leer como imagen, se registra un aviso y el PDF sale sin logo.
 */
final class LogoPdf {

    private static final Logger log = LoggerFactory.getLogger(LogoPdf.class);

    private LogoPdf() {
    }

    /**
     * Arma la imagen alineada a la izquierda y escalada para caber en el recuadro dado.
     *
     * @param bytes contenido PNG o JPEG, o {@code null} si la empresa no tiene logo
     * @param ancho ancho máximo en puntos
     * @param alto  alto máximo en puntos
     * @return imagen lista para agregar al documento, o {@code null} si no hay logo o no se pudo leer
     */
    static Image imagen(byte[] bytes, float ancho, float alto) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            Image img = Image.getInstance(bytes);
            img.scaleToFit(ancho, alto);
            img.setAlignment(Image.LEFT);
            return img;
        } catch (Exception e) {
            log.warn("No se pudo leer el logo para el PDF; sale sin logo: {}", e.getMessage());
            return null;
        }
    }
}
