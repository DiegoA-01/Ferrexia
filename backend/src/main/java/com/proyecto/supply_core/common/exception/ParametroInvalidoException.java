package com.proyecto.supply_core.common.exception;

/**
 * Un parámetro de la petición no es aceptable (p. ej. ordenar por un campo no permitido).
 * Se responde con HTTP 400.
 */
public class ParametroInvalidoException extends RuntimeException {

    private final String codigo;

    /**
     * Crea la excepción.
     *
     * @param mensaje texto legible para el usuario
     */
    public ParametroInvalidoException(String mensaje) {
        this("PETICION_INVALIDA", mensaje);
    }

    /**
     * Crea la excepción con un código estable que el frontend puede interpretar.
     *
     * @param codigo  identificador corto en mayúsculas (p. ej. {@code OBSERVACION_AUTOAPROBACION})
     * @param mensaje texto legible para el usuario
     */
    public ParametroInvalidoException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    /**
     * @return código estable del error
     */
    public String getCodigo() {
        return codigo;
    }
}
