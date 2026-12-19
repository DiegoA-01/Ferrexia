package com.proyecto.supply_core.grupo.service;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Consultas del vínculo entre un usuario de empresa y su cuenta de dueño (spec 065). Cruza empresas a propósito: la
 * cuenta de dueño es global (spec 035) y un mismo dueño tiene un usuario interno en cada una de sus sedes, así que
 * estas consultas leen {@code usuario_grupo_empresa} con SQL explícito, sin el filtro de empresa de Hibernate.
 * <p><b>Nunca recibe un id del request sin comprobar el vínculo</b>: los métodos parten del usuario de la sesión (su
 * id y la empresa de su JWT) o de una cuenta de dueño ya autenticada. Solo depende de {@link JdbcTemplate} para no
 * formar ciclos de beans con los servicios de sesión.</p>
 */
@Component
public class DuenoVinculos {

    private final JdbcTemplate jdbc;

    /**
     * Sede de un dueño: la empresa, su usuario interno en ella y el estado de su suscripción.
     *
     * @param empresaId       empresa (sede)
     * @param usuarioId       usuario interno del dueño dentro de esa empresa
     * @param nombreComercial nombre comercial de la empresa
     * @param estado          estado de la suscripción, o {@code null} si la empresa no tiene suscripción
     */
    public record SedeDeDueno(Long empresaId, Long usuarioId, String nombreComercial, EstadoSuscripcion estado) {

        /**
         * Indica si la suscripción de la sede permite entrar.
         *
         * @return {@code true} si hay suscripción y su estado permite el acceso
         */
        public boolean permiteEntrar() {
            return estado != null && estado.permiteAcceso();
        }
    }

    /**
     * @param jdbc acceso SQL directo
     */
    public DuenoVinculos(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Cuenta de dueño a la que está vinculado un usuario en una empresa.
     *
     * @param usuarioId usuario interno
     * @param empresaId empresa del usuario
     * @return id de la cuenta de dueño, o vacío si el usuario no es un usuario interno de dueño
     */
    public Optional<Long> cuentaDe(Long usuarioId, Long empresaId) {
        return jdbc.queryForList("SELECT usuario_grupo_id FROM usuario_grupo_empresa WHERE usuario_id = ? AND empresa_id = ?",
                Long.class, usuarioId, empresaId).stream().findFirst();
    }

    /**
     * Indica si la cuenta de dueño ya activó su segundo factor (el del dueño vive en su cuenta, no en su usuario interno).
     *
     * @param usuarioGrupoId cuenta de dueño (la de la sesión, obtenida con {@link #cuentaDe})
     * @return {@code true} si la cuenta existe y tiene el segundo factor activo
     */
    public boolean mfaActivoDeCuenta(Long usuarioGrupoId) {
        Long cuenta = jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo WHERE id = ? AND mfa_activo = 1", Long.class,
                usuarioGrupoId);
        return cuenta != null && cuenta > 0;
    }

    /**
     * Indica si el usuario es un dueño vigente en la empresa: vínculo con una cuenta activa de un grupo activo.
     *
     * @param usuarioId usuario de la empresa
     * @param empresaId empresa del usuario
     * @return {@code true} si tiene vínculo, la cuenta está activa y su grupo también
     */
    public boolean esDuenoActivo(Long usuarioId, Long empresaId) {
        Long cuenta = jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo_empresa v "
                + "JOIN usuario_grupo g ON g.id = v.usuario_grupo_id AND g.activo = 1 "
                + "JOIN grupo_empresa ge ON ge.id = g.grupo_id AND ge.activo = 1 "
                + "WHERE v.usuario_id = ? AND v.empresa_id = ?", Long.class, usuarioId, empresaId);
        return cuenta != null && cuenta > 0;
    }

    /**
     * Indica si la persona de la sesión actual es el dueño: tiene el rol de administrador y es un dueño vigente en la
     * empresa de la sesión. Es lo que usan las excepciones de "el Dueño" (D72); un administrador sin vínculo no la tiene.
     *
     * @return {@code true} si la sesión es la de un dueño vigente
     */
    public boolean sesionEsDueno() {
        UsuarioAutenticado u = SesionActual.usuario();
        return u.roles().contains(Roles.ADMIN_SISTEMA) && esDuenoActivo(u.id(), EmpresaContexto.requerida());
    }

    /**
     * Usuarios internos de dueños de una empresa (para marcar "Dueño" en la lista de usuarios sin una consulta por fila).
     *
     * @param empresaId empresa a consultar (la de la sesión)
     * @return ids de los usuarios vinculados a una cuenta de dueño en esa empresa
     */
    public Set<Long> usuariosDuenos(Long empresaId) {
        return new HashSet<>(jdbc.queryForList("SELECT usuario_id FROM usuario_grupo_empresa WHERE empresa_id = ?",
                Long.class, empresaId));
    }

    /**
     * Sedes de una cuenta de dueño ya autenticada: las empresas donde su usuario interno está activo, de la más antigua
     * a la más nueva. Solo lee datos de la plataforma y {@code usuario.activo}; el filtro de "la suscripción permite
     * entrar" lo aplica quien llama con {@link SedeDeDueno#permiteEntrar()}.
     *
     * @param usuarioGrupoId cuenta de dueño (de la sesión o del ingreso ya verificado, nunca del request)
     * @return sedes con su usuario interno activo
     */
    public List<SedeDeDueno> sedes(Long usuarioGrupoId) {
        return jdbc.query("SELECT v.empresa_id, v.usuario_id, e.nombre_comercial, s.estado FROM usuario_grupo_empresa v "
                + "JOIN usuario u ON u.id = v.usuario_id AND u.empresa_id = v.empresa_id "
                + "JOIN empresa e ON e.id = v.empresa_id "
                + "LEFT JOIN suscripcion s ON s.empresa_id = v.empresa_id "
                + "WHERE v.usuario_grupo_id = ? AND u.activo = 1 ORDER BY e.id", (rs, n) -> {
                    String estado = rs.getString("estado");
                    return new SedeDeDueno(rs.getLong("empresa_id"), rs.getLong("usuario_id"),
                            rs.getString("nombre_comercial"), estado == null ? null : EstadoSuscripcion.valueOf(estado));
                }, usuarioGrupoId);
    }
}
