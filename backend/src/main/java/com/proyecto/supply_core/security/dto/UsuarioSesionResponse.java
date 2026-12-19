package com.proyecto.supply_core.security.dto;

import java.util.Set;

import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Datos del usuario logueado que el frontend necesita para armar el menú.
 *
 * @param id          id del usuario
 * @param nombre      nombre completo
 * @param correo      correo
 * @param roles       códigos de rol
 * @param proveedorId id del proveedor o {@code null} si es interno
 * @param dueno       {@code true} si es el dueño del negocio (usuario vinculado a una cuenta de dueño activa); lo
 *                    decide el servidor, no el rol (spec 065)
 */
public record UsuarioSesionResponse(Long id, String nombre, String correo, Set<String> roles, Long proveedorId,
        boolean dueno) {

    /**
     * Construye la respuesta a partir de la sesión.
     *
     * @param u     usuario autenticado
     * @param dueno si el usuario es un dueño vigente en su empresa
     * @return DTO de sesión
     */
    public static UsuarioSesionResponse of(UsuarioAutenticado u, boolean dueno) {
        return new UsuarioSesionResponse(u.id(), u.nombre(), u.correo(), u.roles(), u.proveedorId(), dueno);
    }
}
