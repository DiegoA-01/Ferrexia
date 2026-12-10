package com.proyecto.supply_core.plataforma.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;

/**
 * Validaciones compartidas por el alta, la edición y "Agregar sede" de la consola (spec 060): subdominio, confirmación
 * de correo y clave, fechas de la prueba y la regla del NIT repetido solo dentro de un grupo. Todo son funciones puras,
 * sin acceso a la base.
 */
public final class DatosEmpresa {

    /** Subdominios que no se pueden asignar a una empresa porque la plataforma los usa o podría usarlos. */
    static final Set<String> RESERVADOS = Set.of("www", "api", "app", "admin", "plataforma", "grupo", "portal",
            "ferrexia", "mail", "smtp", "static", "cdn", "soporte", "ayuda");

    /** Días hacia atrás y hacia adelante, respecto de hoy, que se aceptan para el inicio del periodo. */
    static final int RANGO_INICIO_DIAS = 90;

    /** Clase de utilidades: no se instancia. */
    private DatosEmpresa() {
    }

    /**
     * Deja el subdominio en minúsculas y sin espacios en los extremos.
     *
     * @param subdominio texto escrito ({@code null} o vacío = sin subdominio)
     * @return subdominio normalizado, o {@code null} si no se escribió
     */
    public static String normalizarSubdominio(String subdominio) {
        if (subdominio == null || subdominio.isBlank()) {
            return null;
        }
        return subdominio.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Rechaza los subdominios reservados de la plataforma.
     *
     * @param subdominio subdominio ya normalizado ({@code null} pasa)
     * @throws ParametroInvalidoException (400 {@code SUBDOMINIO_RESERVADO}) si está reservado
     */
    public static void exigirSubdominioPermitido(String subdominio) {
        if (subdominio != null && RESERVADOS.contains(subdominio.toLowerCase(Locale.ROOT))) {
            throw new ParametroInvalidoException("SUBDOMINIO_RESERVADO",
                    "subdominio: \"" + subdominio + "\" está reservado, escriba otro");
        }
    }

    /**
     * Exige que un valor y su confirmación coincidan. Los correos se comparan sin distinguir mayúsculas y sin los
     * espacios de los extremos; las claves, exactas.
     *
     * @param valor        valor escrito
     * @param confirmacion valor de confirmación
     * @param campo        nombre del campo para el mensaje
     * @param esCorreo     {@code true} compara como correo; {@code false}, exacto
     * @throws ParametroInvalidoException (400 {@code CONFIRMACION_NO_COINCIDE}) si no coinciden
     */
    public static void exigirConfirmacion(String valor, String confirmacion, String campo, boolean esCorreo) {
        boolean igual;
        if (valor == null || confirmacion == null) {
            igual = false;
        } else if (esCorreo) {
            igual = valor.trim().equalsIgnoreCase(confirmacion.trim());
        } else {
            igual = valor.equals(confirmacion);
        }
        if (!igual) {
            throw new ParametroInvalidoException("CONFIRMACION_NO_COINCIDE", campo + ": no coincide");
        }
    }

    /**
     * Primer día sin prueba: el inicio más los días de prueba.
     *
     * @param inicio inicio del periodo
     * @param dias   días de prueba
     * @return fecha en que termina la prueba
     */
    public static LocalDate finPrueba(LocalDate inicio, int dias) {
        return inicio.plusDays(dias);
    }

    /**
     * Exige que el inicio del periodo esté a no más de {@value #RANGO_INICIO_DIAS} días de hoy, hacia atrás o hacia
     * adelante.
     *
     * @param inicio inicio escrito
     * @param hoy    fecha de hoy
     * @throws ParametroInvalidoException (400 {@code INICIO_FUERA_DE_RANGO}) si queda fuera del rango
     */
    public static void exigirInicioRazonable(LocalDate inicio, LocalDate hoy) {
        if (inicio.isBefore(hoy.minusDays(RANGO_INICIO_DIAS)) || inicio.isAfter(hoy.plusDays(RANGO_INICIO_DIAS))) {
            throw new ParametroInvalidoException("INICIO_FUERA_DE_RANGO",
                    "inicioPeriodo: debe estar a menos de " + RANGO_INICIO_DIAS + " días de hoy");
        }
    }

    /**
     * Decide si un NIT se puede usar dado quién lo tiene ya. Se puede si toda empresa que lo usa es la permitida o
     * pertenece al grupo permitido; una lista vacía siempre pasa.
     *
     * @param conEseNit      empresas que ya tienen el NIT
     * @param grupoPermitido grupo con el que se puede repetir ({@code null} = ninguno)
     * @param idPermitido    empresa con la que se puede repetir ({@code null} = ninguna)
     * @return {@code true} si el NIT está permitido
     */
    public static boolean nitPermitido(List<Empresa> conEseNit, Long grupoPermitido, Long idPermitido) {
        return conEseNit.stream().allMatch(e -> e.getId().equals(idPermitido)
                || (grupoPermitido != null && grupoPermitido.equals(e.getGrupoId())));
    }
}
