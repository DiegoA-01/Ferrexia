package com.proyecto.supply_core.usuario.dto;

import java.time.LocalDateTime;
import java.util.Set;

import com.proyecto.supply_core.usuario.entity.Usuario;

/**
 * Usuario tal como lo ve la API. Nunca incluye {@code hash_password}.
 *
 * @param id             id
 * @param nombreCompleto nombre visible
 * @param correo         correo de login
 * @param activo         si puede iniciar sesión
 * @param roles          códigos de rol
 * @param centroCostoId  centro de costo o {@code null}
 * @param proveedorId    proveedor o {@code null}
 * @param ultimoAcceso   último login exitoso
 * @param creadoEn       fecha de creación
 * @param mfaActivo      si ya vinculó su app de autenticación (el login le pide el código)
 * @param tipoCredencial entra con CLAVE o con PIN de 6 dígitos (spec 022); la clave nunca se devuelve
 * @param dueno          usuario interno vinculado a una cuenta de dueño; lo marca el servidor (spec 065)
 */
public record UsuarioResponse(
        Long id,
        String nombreCompleto,
        String correo,
        boolean activo,
        Set<String> roles,
        Long centroCostoId,
        Long proveedorId,
        LocalDateTime ultimoAcceso,
        LocalDateTime creadoEn,
        boolean mfaActivo,
        com.proyecto.supply_core.usuario.enums.TipoCredencial tipoCredencial,
        boolean dueno) {

    /**
     * Convierte la entidad en DTO de un usuario que no es dueño (altas y ediciones: el dueño no se crea ni se edita aquí).
     *
     * @param u entidad con sus roles cargados
     * @return DTO de respuesta con {@code dueno = false}
     */
    public static UsuarioResponse of(Usuario u) {
        return of(u, false);
    }

    /**
     * Convierte la entidad en DTO con la marca de dueño.
     *
     * @param u     entidad con sus roles cargados
     * @param dueno si es el usuario interno de una cuenta de dueño
     * @return DTO de respuesta
     */
    public static UsuarioResponse of(Usuario u, boolean dueno) {
        return new UsuarioResponse(u.getId(), u.getNombreCompleto(), u.getCorreo(), u.isActivo(),
                u.codigosRoles(), u.getCentroCostoId(), u.getProveedorId(), u.getUltimoAcceso(),
                u.getCreadoEn(), u.isMfaActivo(), u.getTipoCredencial(), dueno);
    }

    /**
     * Copia con el estado del segundo factor que corresponde (el del dueño vive en su cuenta, no en su usuario interno).
     *
     * @param activo si el segundo factor está activo
     * @return copia con {@code mfaActivo} cambiado
     */
    public UsuarioResponse conMfaActivo(boolean activo) {
        return new UsuarioResponse(id, nombreCompleto, correo, this.activo, roles, centroCostoId, proveedorId, ultimoAcceso,
                creadoEn, activo, tipoCredencial, dueno);
    }
}
