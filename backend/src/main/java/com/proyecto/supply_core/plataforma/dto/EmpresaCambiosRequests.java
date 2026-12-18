package com.proyecto.supply_core.plataforma.dto;

import java.time.LocalDate;

import com.proyecto.supply_core.grupo.dto.GrupoDtos;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.usuario.validation.ReglasPassword;

import jakarta.validation.Valid;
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
     * @param correoEmpresa      correo de contacto de la empresa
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

            @NotBlank(message = "es obligatorio")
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
     * Super administrador que se crea al agregar la sede (spec 060, D55): mismas reglas que
     * {@link GrupoDtos.SuperAdminCrearRequest} más la confirmación del correo y de la clave.
     *
     * @param nombre               nombre completo
     * @param correo               correo de login
     * @param correoConfirmacion   el mismo correo, escrito otra vez
     * @param password             clave fuerte de 12 a 72 caracteres
     * @param passwordConfirmacion la misma clave, escrita otra vez
     */
    public record SuperAdminNuevo(
            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombre,

            @NotBlank(message = "es obligatorio")
            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correo,

            @NotBlank(message = "es obligatorio")
            String correoConfirmacion,

            @NotBlank(message = "es obligatoria")
            @Size(min = GrupoDtos.CLAVE_MINIMA, max = ReglasPassword.MAXIMO,
                    message = "debe tener entre 12 y 72 caracteres")
            @Pattern(regexp = ReglasPassword.PATRON, message = ReglasPassword.MENSAJE_PATRON)
            String password,

            @NotBlank(message = "es obligatoria")
            String passwordConfirmacion) {

        /**
         * @return la solicitud de alta del super administrador de la spec 035
         */
        public GrupoDtos.SuperAdminCrearRequest aCrear() {
            return new GrupoDtos.SuperAdminCrearRequest(nombre, correo, password, correoConfirmacion,
                    passwordConfirmacion);
        }
    }

    /**
     * Agregar una sede a un cliente (spec 060, D54 = c): una sede es una empresa más del grupo del cliente.
     *
     * @param sede        alta de la empresa nueva (nombre comercial, dirección, su administrador, suscripción...)
     * @param grupoNombre nombre del grupo si hay que crearlo (opcional; por defecto el nombre comercial de la empresa
     *                    de origen)
     * @param superAdmin  super administrador del grupo; obligatorio si el grupo no existe o no tiene uno activo,
     *                    y no debe venir si ya tiene uno
     */
    public record AgregarSede(
            @NotNull(message = "es obligatorio")
            @Valid
            EmpresaCrearRequest sede,

            @Size(max = 150, message = "máximo 150 caracteres")
            String grupoNombre,

            @Valid
            SuperAdminNuevo superAdmin) {
    }

    /**
     * Resultado de agregar una sede.
     *
     * @param sede         detalle de la empresa nueva
     * @param grupoId      grupo al que quedó la sede
     * @param grupoCreado  si el grupo se creó en este paso
     * @param superAdminId super administrador creado en este paso ({@code null} si no se creó ninguno)
     */
    public record SedeAgregadaResponse(EmpresaDetalleResponse sede, Long grupoId, boolean grupoCreado,
            Long superAdminId) {
    }
}
