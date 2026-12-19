package com.proyecto.supply_core.grupo.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.usuario.validation.ReglasPassword;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos de entrada y de salida de los grupos de empresas (consola de la plataforma y zona del grupo). */
public final class GrupoDtos {

    /** Largo mínimo de la clave de un super administrador (más exigente que la de un usuario común). */
    public static final int CLAVE_MINIMA = 12;

    /** Clase de contenedores: no se instancia. */
    private GrupoDtos() {
    }

    /**
     * Alta de un grupo.
     *
     * @param nombre nombre del grupo
     */
    public record GrupoCrearRequest(
            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombre) {
    }

    /**
     * Cambio del nombre de un grupo (spec 064).
     *
     * @param nombre nombre nuevo, de 1 a 150 caracteres
     */
    public record GrupoRenombrarRequest(
            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombre) {
    }

    /**
     * Asignar una empresa a un grupo o sacarla de él.
     *
     * @param grupoId grupo al que va la empresa; {@code null} la saca de su grupo
     */
    public record AsignarGrupoRequest(Long grupoId) {
    }

    /**
     * Alta del super administrador de un grupo.
     *
     * @param nombre   nombre completo
     * @param correo   correo de login (único en toda la plataforma)
     * @param password clave fuerte de 12 o más caracteres con letras y números
     * @param confirmarCorreo   el mismo correo, escrito otra vez (D55); el servidor lo compara
     * @param confirmarPassword la misma clave, escrita otra vez; el servidor la compara
     */
    public record SuperAdminCrearRequest(
            @NotBlank(message = "es obligatorio")
            @Size(max = 150, message = "máximo 150 caracteres")
            String nombre,

            @NotBlank(message = "es obligatorio")
            @Email(message = "no es un correo válido")
            @Size(max = 150, message = "máximo 150 caracteres")
            String correo,

            @NotBlank(message = "es obligatoria")
            @Size(min = CLAVE_MINIMA, max = ReglasPassword.MAXIMO, message = "debe tener entre 12 y 72 caracteres")
            @Pattern(regexp = ReglasPassword.PATRON, message = ReglasPassword.MENSAJE_PATRON)
            String password,

            @NotBlank(message = "es obligatorio")
            String confirmarCorreo,

            @NotBlank(message = "es obligatoria")
            String confirmarPassword) {
    }

    /**
     * La plataforma restablece la clave de un dueño (spec 065, punto 19).
     *
     * @param passwordNueva        clave nueva (8 a 72 caracteres con letra y número)
     * @param passwordConfirmacion la misma clave, escrita otra vez; el servidor la compara
     * @param reiniciarMfa         si además se borra su segundo factor para que lo configure de nuevo en su siguiente ingreso
     */
    public record RestablecerDueno(
            @NotBlank(message = "es obligatoria")
            @Size(min = ReglasPassword.MINIMO, max = ReglasPassword.MAXIMO, message = ReglasPassword.MENSAJE_LARGO)
            @Pattern(regexp = ReglasPassword.PATRON, message = ReglasPassword.MENSAJE_PATRON)
            String passwordNueva,

            @NotBlank(message = "es obligatoria")
            String passwordConfirmacion,

            boolean reiniciarMfa) {
    }

    /**
     * Activar o desactivar a un super administrador.
     *
     * @param activo {@code true} lo activa, {@code false} lo desactiva y corta sus sesiones
     */
    public record SuperAdminEstadoRequest(@NotNull(message = "es obligatorio") Boolean activo) {
    }

    /**
     * Resultado de asignar una empresa a un grupo.
     *
     * @param empresaId empresa
     * @param grupoId   grupo actual de la empresa ({@code null} si quedó sin grupo)
     */
    public record AsignacionGrupoResponse(Long empresaId, Long grupoId) {
    }

    /**
     * Empresa dentro de un grupo.
     *
     * @param id            id de la empresa
     * @param razonSocial   nombre de la empresa
     */
    public record EmpresaDeGrupoResponse(Long id, String razonSocial) {

        /**
         * @param e empresa
         * @return su vista dentro del grupo
         */
        public static EmpresaDeGrupoResponse of(Empresa e) {
            return new EmpresaDeGrupoResponse(e.getId(), e.getRazonSocial());
        }
    }

    /**
     * Super administrador de un grupo (sin hash ni secretos).
     *
     * @param id        id
     * @param nombre    nombre
     * @param correo    correo de login
     * @param activo    si puede entrar
     * @param mfaActivo si ya vinculó su app de autenticación
     */
    public record SuperAdminResponse(Long id, String nombre, String correo, boolean activo, boolean mfaActivo) {

        /**
         * @param u super administrador
         * @return su vista pública
         */
        public static SuperAdminResponse of(UsuarioGrupo u) {
            return new SuperAdminResponse(u.getId(), u.getNombre(), u.getCorreo(), u.isActivo(), u.isMfaActivo());
        }
    }

    /**
     * Grupo con sus empresas y sus super administradores.
     *
     * @param id          id del grupo
     * @param nombre      nombre
     * @param activo      si el grupo está activo
     * @param empresas    empresas del grupo
     * @param superAdmins super administradores del grupo
     * @param tieneTraslados si el grupo tiene traslados entre sus empresas (impide eliminarlo)
     */
    public record GrupoResponse(Long id, String nombre, boolean activo, List<EmpresaDeGrupoResponse> empresas,
            List<SuperAdminResponse> superAdmins, boolean tieneTraslados) {

        /**
         * @param g              grupo
         * @param empresas       sus empresas
         * @param superAdmins    sus super administradores
         * @param tieneTraslados si tiene traslados
         * @return respuesta armada
         */
        public static GrupoResponse of(GrupoEmpresa g, List<Empresa> empresas, List<UsuarioGrupo> superAdmins,
                boolean tieneTraslados) {
            return new GrupoResponse(g.getId(), g.getNombre(), g.isActivo(),
                    empresas.stream().map(EmpresaDeGrupoResponse::of).toList(),
                    superAdmins.stream().map(SuperAdminResponse::of).toList(), tieneTraslados);
        }
    }

    /**
     * Cifras de una empresa en el tablero del grupo.
     *
     * @param empresaId            empresa
     * @param razonSocial          nombre
     * @param ventasNetas          ventas netas del periodo (ventas menos devoluciones)
     * @param compras              compras del periodo (órdenes vigentes, con impuestos)
     * @param inventarioValorizado stock actual por costo de referencia
     */
    public record TableroEmpresaResponse(Long empresaId, String razonSocial, BigDecimal ventasNetas, BigDecimal compras,
            BigDecimal inventarioValorizado) {
    }

    /**
     * Tablero del grupo: lo de cada empresa y el total.
     *
     * @param desde    primer día del periodo
     * @param hasta    último día del periodo
     * @param empresas cifras por empresa
     * @param total    suma de todas las empresas ({@code empresaId} y {@code razonSocial} vacíos)
     */
    public record TableroGrupoResponse(LocalDate desde, LocalDate hasta, List<TableroEmpresaResponse> empresas,
            TableroEmpresaResponse total) {
    }
}
