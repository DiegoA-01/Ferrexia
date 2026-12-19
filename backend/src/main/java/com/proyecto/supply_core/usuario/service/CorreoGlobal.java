package com.proyecto.supply_core.usuario.service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Consulta del correo de los usuarios en todas las empresas a la vez (spec 037). Va por JDBC con SQL explícito porque
 * la entidad {@code Usuario} filtra por empresa; solo lee el id del usuario y su empresa. Mira la columna
 * {@code correo_login} (V58), que no incluye al usuario interno del dueño de un grupo: ese repite su correo en cada
 * empresa y nunca entra por el login de usuarios. Desde la spec 065 la unicidad también cubre a las cuentas de dueño
 * ({@code usuario_grupo.correo}); la exige Java, sin índice en la base.
 */
@Component
public class CorreoGlobal {

    private final JdbcTemplate jdbc;

    /**
     * @param jdbc acceso SQL directo
     */
    public CorreoGlobal(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Empresa a la que pertenece el correo de ingreso.
     *
     * @param correo correo escrito por la persona (se normaliza)
     * @return id de la empresa, o vacío si ningún usuario de empresa lo tiene
     */
    public Optional<Long> empresaDe(String correo) {
        List<Long> filas = jdbc.queryForList("SELECT empresa_id FROM usuario WHERE correo_login = ?", Long.class,
                normalizar(correo));
        return filas.stream().findFirst();
    }

    /**
     * Indica si el correo ya lo usa otro usuario de cualquier empresa o una cuenta de dueño (spec 065): ni otro
     * usuario de empresa ni una cuenta de dueño pueden repetirlo, porque con él se entra por el mismo login.
     *
     * @param correo    correo a revisar (se normaliza)
     * @param excluirId usuario que se está editando (no cuenta contra sí mismo), o {@code null} en un alta
     * @return {@code true} si ya está en uso
     */
    public boolean enUso(String correo, Long excluirId) {
        String normal = normalizar(correo);
        Long cuenta = jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE correo_login = ? AND id <> ?",
                Long.class, normal, excluirId == null ? -1L : excluirId);
        if (cuenta != null && cuenta > 0) {
            return true;
        }
        Long duenos = jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo WHERE correo = ?", Long.class, normal);
        return duenos != null && duenos > 0;
    }

    /**
     * Indica si el correo lo usa algún usuario de empresa (solo {@code usuario.correo_login}), sin mirar las cuentas de
     * dueño. Sirve para reactivar a un dueño sin chocar con su propia cuenta.
     *
     * @param correo correo a revisar (se normaliza)
     * @return {@code true} si un usuario de empresa ya lo usa
     */
    public boolean enUsoPorUsuario(String correo) {
        Long cuenta = jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE correo_login = ?", Long.class,
                normalizar(correo));
        return cuenta != null && cuenta > 0;
    }

    /**
     * Empresa dueña del token de recuperación de clave (el token no lleva la empresa).
     *
     * @param tokenHash hash del token recibido
     * @return id de la empresa, o vacío si no existe
     */
    public Optional<Long> empresaDeRecuperacion(String tokenHash) {
        return jdbc.queryForList("SELECT empresa_id FROM recuperacion_password WHERE token_hash = ?", Long.class,
                tokenHash).stream().findFirst();
    }

    /**
     * Normaliza el correo como se guarda.
     *
     * @param correo correo escrito
     * @return en minúsculas y sin espacios en los extremos
     */
    private static String normalizar(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
}
