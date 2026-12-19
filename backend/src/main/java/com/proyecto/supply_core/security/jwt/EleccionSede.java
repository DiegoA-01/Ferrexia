package com.proyecto.supply_core.security.jwt;

/**
 * Comprobante de elección de sede (spec 065): lo que se lee de un token {@code dsel}. Prueba que una cuenta de dueño ya
 * acertó su clave (y su segundo factor) y solo debe escoger a qué sede entra.
 *
 * @param usuarioGrupoId cuenta de dueño que se autenticó
 * @param versionSesion  versión de sesión de la cuenta al emitir el comprobante (si ya subió, no sirve)
 */
public record EleccionSede(Long usuarioGrupoId, int versionSesion) {
}
