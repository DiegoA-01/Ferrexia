package com.proyecto.supply_core.plataforma.dto;

import java.time.LocalDate;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.usuario.validation.ReglasPassword;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cuerpos de las operaciones de la plataforma sobre una empresa ya creada.
 */
public final class EmpresaCambiosRequests {

    /** Clase contenedora: no se instancia. */
    private EmpresaCambiosRequests() {
    }

    /**
     * Cambio de plan.
     *
     * @param planCodigo plan nuevo (activo)
     */
    public record CambiarPlan(
            @NotBlank(message = "es obligatorio")
            @Size(max = 30, message = "máximo 30 caracteres")
            String planCodigo) {
    }

    /**
     * Excepción de módulo para la empresa.
     *
     * @param habilitado {@code true} le da el módulo aunque su plan no lo incluya, {@code false} se lo quita aunque su
     *                   plan lo incluya, {@code null} quita la excepción y vuelve a mandar el plan
     */
    public record ModuloExcepcion(Boolean habilitado) {
    }

    /**
     * Cambio de estado de la suscripción.
     *
     * @param estado destino (PRUEBA no se puede volver a poner)
     * @param motivo obligatorio para MOROSA, SUSPENDIDA y CANCELADA
     */
    public record CambiarEstado(
            @NotNull(message = "es obligatorio")
            EstadoSuscripcion estado,

            @Size(max = 500, message = "máximo 500 caracteres")
            String motivo) {
    }

    /**
     * Edición de los datos de una empresa por el dueño del software (spec 060). El NIT solo se puede repetir con
     * empresas del mismo grupo.
     *
     * @param nombreComercial    marca que ve el cliente
     * @param razonSocial        nombre legal
     * @param nit                NIT
     * @param correoEmpresa      correo de contacto de la empresa (opcional; vacío = sin correo)
     * @param telefonoAdmin      teléfono del administrador
     * @param correoEmergencia   correo de emergencia (opcional)
     * @param subdominio         subdominio del POS (opcional)
     * @param direccionPrincipal dirección de la empresa
     */
    public record EditarEmpresa(
            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombreComercial,

            @NotBlank(message = "es obligatoria")
            @Size(max = 200, message = "máximo 200 caracteres")
            String razonSocial,

            @NotBlank(message = "es obligatorio")
            @Pattern(regexp = "^\\d{6,15}(-\\d)?$",
                    message = "solo números, con dígito de verificación opcional (ej. 900123456-7)")
            String nit,

            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correoEmpresa,

            @NotBlank(message = "es obligatorio")
            @Pattern(regexp = "^[0-9+()\\- ]{7,20}$", message = "entre 7 y 20 caracteres: números, +, ( ), - y espacios")
            String telefonoAdmin,

            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correoEmergencia,

            @Size(max = 63, message = "máximo 63 caracteres")
            @Pattern(regexp = "^$|^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$",
                    message = "solo letras, números y guiones, sin empezar ni terminar con guion")
            String subdominio,

            @NotBlank(message = "es obligatoria")
            @Size(max = 250, message = "máximo 250 caracteres")
            String direccionPrincipal) {
    }

    /**
     * Ajuste de la prueba mientras la empresa está en PRUEBA (spec 060). Java recalcula el fin.
     *
     * @param inicioPeriodo inicio del periodo
     * @param diasPrueba    días de prueba, de 1 a 90
     */
    public record AjustarPrueba(
            @NotNull(message = "es obligatorio")
            LocalDate inicioPeriodo,

            @NotNull(message = "es obligatorio")
            @Min(value = 1, message = "mínimo 1 día")
            @Max(value = 90, message = "máximo 90 días")
            Integer diasPrueba) {
    }

    /**
     * Restablecimiento de la contraseña de un administrador de la empresa por el dueño del software (spec 060).
     * La clave no se devuelve ni se audita.
     *
     * @param correo               correo del administrador (debe ser de esa empresa)
     * @param passwordNueva        clave nueva (fuerte: 12 a 72 con mayúscula, minúscula, número y símbolo)
     * @param passwordConfirmacion la misma clave, escrita otra vez
     * @param reiniciarMfa         si también se reinicia su segundo factor
     */
    public record RestablecerAdmin(
            @NotBlank(message = "es obligatorio")
            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correo,

            @NotBlank(message = "es obligatoria")
            @Size(max = ReglasPassword.MAXIMO, message = "máximo " + ReglasPassword.MAXIMO + " caracteres")
            String passwordNueva,

            @NotBlank(message = "es obligatoria")
            String passwordConfirmacion,

            boolean reiniciarMfa) {
    }

    /**
     * Agregar una sede a un cliente (spec 060, D54; spec 065): una sede es una empresa más del grupo del cliente y
     * <b>solo trae los datos de la sede</b>. El grupo y su dueño ya existen (se crean al dar de alta la primera empresa
     * del cliente) y la sede queda vinculada a todos los dueños activos del grupo; no se crea ningún administrador.
     * Mismas validaciones que {@link EmpresaCrearRequest}.
     *
     * @param razonSocial        nombre legal
     * @param nombreComercial    marca que ve el cliente
     * @param nit                NIT; puede repetirse con el de las empresas del mismo grupo
     * @param correoEmpresa      correo de contacto de la sede (opcional)
     * @param direccionPrincipal dirección de la sede; también es la de su sede principal
     * @param subdominio         subdominio del POS (opcional)
     * @param correoEmergencia   correo de emergencia (opcional)
     * @param planCodigo         plan guardado como dato (vacío = el plan por defecto)
     * @param estadoInicial      PRUEBA o ACTIVA ({@code null} = PRUEBA)
     * @param inicioPeriodo      inicio del periodo ({@code null} = hoy)
     * @param diasPrueba         días de prueba de 1 a 90, solo si empieza en PRUEBA ({@code null} = 15)
     * @param modulos            módulos habilitados ({@code null} = todos)
     */
    public record SedeNueva(
            @NotBlank(message = "es obligatoria")
            @Size(max = 200, message = "máximo 200 caracteres")
            String razonSocial,

            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombreComercial,

            @NotBlank(message = "es obligatorio")
            @Pattern(regexp = "^\\d{6,15}(-\\d)?$",
                    message = "solo números, con dígito de verificación opcional (ej. 900123456-7)")
            String nit,

            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correoEmpresa,

            @NotBlank(message = "es obligatoria")
            @Size(max = 250, message = "máximo 250 caracteres")
            String direccionPrincipal,

            @Size(max = 63, message = "máximo 63 caracteres")
            @Pattern(regexp = "^$|^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$",
                    message = "solo letras, números y guiones, sin empezar ni terminar con guion")
            String subdominio,

            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correoEmergencia,

            @Size(max = 30, message = "máximo 30 caracteres")
            String planCodigo,

            EstadoSuscripcion estadoInicial,

            LocalDate inicioPeriodo,

            @Min(value = 1, message = "mínimo 1 día")
            @Max(value = 90, message = "máximo 90 días")
            Integer diasPrueba,

            @Size(max = 40, message = "demasiados módulos")
            java.util.List<String> modulos) {

        /**
         * Arma el alta interna de la empresa de la sede: los campos del administrador van en {@code null} (la sede no
         * crea ninguno; el alta de la base nunca los lee) salvo el teléfono, que es el de la empresa de origen. Lo arma
         * Java y no pasa por {@code @Valid}.
         *
         * @param telefono teléfono de contacto de la empresa de origen (puede ser {@code null})
         * @return alta interna sin administrador
         */
        public EmpresaCrearRequest aAlta(String telefono) {
            return new EmpresaCrearRequest(razonSocial, nombreComercial, nit, correoEmpresa, direccionPrincipal,
                    subdominio, correoEmergencia, null, planCodigo, estadoInicial, null, telefono, null, null, null,
                    null, inicioPeriodo, diasPrueba, modulos);
        }
    }

    /**
     * Resultado de agregar una sede.
     *
     * @param sede             detalle de la empresa nueva
     * @param grupoId          grupo al que quedó la sede
     * @param duenosVinculados correos de los dueños activos del grupo a los que quedó vinculada la sede
     */
    public record SedeAgregadaResponse(EmpresaDetalleResponse sede, Long grupoId, java.util.List<String> duenosVinculados) {
    }
}
