package com.proyecto.supply_core.plataforma.dto;

import java.time.LocalDate;
import java.util.List;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.usuario.validation.ReglasPassword;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Alta de una empresa cliente con su dueño (spec 065). La plataforma crea el grupo propio de la empresa, la empresa, su
 * suscripción, su sede principal y la cuenta del dueño del negocio (los campos {@code admin*}: el JSON conserva ese
 * nombre para no romper clientes, pero la persona es el dueño, no un administrador cualquiera); el dueño crea luego a
 * su equipo. No crea ningún dato de negocio más. Para "Agregar sede" se usa {@link EmpresaCambiosRequests.SedeNueva}
 * (sin dueño: la sede queda vinculada al dueño del grupo).
 *
 * @param razonSocial               nombre legal
 * @param nombreComercial           marca que ve el cliente (spec 060)
 * @param nit                       NIT sin puntos, con dígito de verificación opcional; único salvo entre empresas del
 *                                  mismo grupo
 * @param correoEmpresa             correo de contacto de la empresa (opcional; vacío = sin correo; distinto del de ingreso
 *                                  del dueño)
 * @param direccionPrincipal        dirección de la empresa; también es la de su sede principal
 * @param subdominio                subdominio del POS, opcional (solo se guarda y valida); letras, números y guiones
 * @param correoEmergencia          correo de emergencia, opcional
 * @param codigoPublico             código interno de la empresa (enlace de registro de proveedores). Ya no se usa para
 *                                  entrar (spec 037) y la consola no lo pide: vacío = se genera a partir de la razón
 *                                  social (spec 020). Si se escribe: texto libre con espacios, mayúsculas y números;
 *                                  solo se excluyen {@code / \ ? # %} y los caracteres de control, que rompen la
 *                                  dirección del registro; único sin distinguir mayúsculas
 * @param planCodigo                plan guardado como dato (opcional desde la spec 024: ya no decide los módulos; vacío
 *                                  = el plan por defecto)
 * @param estadoInicial             PRUEBA o ACTIVA ({@code null} = PRUEBA)
 * @param adminNombre               nombre del dueño de la empresa
 * @param adminTelefono             teléfono del dueño, se guarda como contacto de la empresa
 * @param adminCorreo               correo con el que entra el dueño (único en todo el sistema)
 * @param adminCorreoConfirmacion   el mismo correo, escrito otra vez (D55); el servidor lo compara
 * @param adminPassword             contraseña inicial del dueño (8 a 72, con letra y número)
 * @param adminPasswordConfirmacion la misma contraseña, escrita otra vez; el servidor la compara
 * @param inicioPeriodo             inicio del periodo de la suscripción ({@code null} = hoy)
 * @param diasPrueba                días de prueba de 1 a 90, solo si empieza en PRUEBA ({@code null} = 15)
 * @param modulos                   módulos que se le habilitan (spec 024); {@code null} = todos. Los demás quedan
 *                                  apagados
 */
public record EmpresaCrearRequest(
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

        @Size(max = 40, message = "entre 3 y 40 caracteres")
        @Pattern(regexp = "^$|^[^/\\\\?#%\\p{Cntrl}]{3,}$",
                message = "entre 3 y 40 caracteres, sin / \\ ? # % ni caracteres de control")
        String codigoPublico,

        @Size(max = 30, message = "máximo 30 caracteres")
        String planCodigo,

        EstadoSuscripcion estadoInicial,

        @NotBlank(message = "es obligatorio")
        @Size(max = 150, message = "máximo 150 caracteres")
        String adminNombre,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^[0-9+()\\- ]{7,20}$", message = "entre 7 y 20 caracteres: números, +, ( ), - y espacios")
        String adminTelefono,

        @NotBlank(message = "es obligatorio")
        @Email(message = "no es un correo válido")
        @Size(max = 150, message = "máximo 150 caracteres")
        String adminCorreo,

        @NotBlank(message = "es obligatorio")
        String adminCorreoConfirmacion,

        @NotBlank(message = "es obligatoria")
        @Size(min = ReglasPassword.MINIMO, max = ReglasPassword.MAXIMO, message = ReglasPassword.MENSAJE_LARGO)
        @Pattern(regexp = ReglasPassword.PATRON, message = ReglasPassword.MENSAJE_PATRON)
        String adminPassword,

        @NotBlank(message = "es obligatoria")
        String adminPasswordConfirmacion,

        LocalDate inicioPeriodo,

        @Min(value = 1, message = "mínimo 1 día")
        @Max(value = 90, message = "máximo 90 días")
        Integer diasPrueba,

        @Size(max = 40, message = "demasiados módulos")
        List<String> modulos) {

    /**
     * Alta con todos los módulos y los datos nuevos de la spec 060 completados con valores neutros (lo usan las
     * pruebas): nombre comercial = razón social, correo de la empresa = correo del administrador, dirección
     * "Sin dirección", teléfono 3000000000, confirmaciones iguales y fechas sin fijar.
     *
     * @param razonSocial   nombre legal
     * @param nit           NIT
     * @param codigoPublico código interno (opcional)
     * @param planCodigo    plan guardado como dato
     * @param estadoInicial estado inicial
     * @param adminNombre   nombre del administrador
     * @param adminCorreo   correo del administrador
     * @param adminPassword contraseña inicial
     */
    public EmpresaCrearRequest(String razonSocial, String nit, String codigoPublico, String planCodigo,
            EstadoSuscripcion estadoInicial, String adminNombre, String adminCorreo, String adminPassword) {
        this(razonSocial, nit, codigoPublico, planCodigo, estadoInicial, adminNombre, adminCorreo, adminPassword, null);
    }

    /**
     * Igual que el constructor corto pero con la lista de módulos habilitados.
     *
     * @param razonSocial   nombre legal
     * @param nit           NIT
     * @param codigoPublico código interno (opcional)
     * @param planCodigo    plan guardado como dato
     * @param estadoInicial estado inicial
     * @param adminNombre   nombre del administrador
     * @param adminCorreo   correo del administrador
     * @param adminPassword contraseña inicial
     * @param modulos       módulos habilitados ({@code null} = todos)
     */
    public EmpresaCrearRequest(String razonSocial, String nit, String codigoPublico, String planCodigo,
            EstadoSuscripcion estadoInicial, String adminNombre, String adminCorreo, String adminPassword,
            List<String> modulos) {
        this(razonSocial, razonSocial == null || razonSocial.length() <= 150 ? razonSocial : razonSocial.substring(0, 150),
                nit, adminCorreo, "Sin dirección", null, null, codigoPublico, planCodigo,
                estadoInicial, adminNombre, "3000000000", adminCorreo, adminCorreo, adminPassword, adminPassword, null,
                null, modulos);
    }
}
