package com.proyecto.supply_core.usuario.service;

import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.service.CentroCostoGeneral;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.usuario.entity.Rol;
import com.proyecto.supply_core.usuario.entity.Usuario;

/**
 * Regla única de la spec 063: quien puede hacer solicitudes de compra ({@code SOLICITUD_GESTIONAR} por sus roles o
 * sumado a mano, y no quitado a mano) tiene centro de costo; si no elige otro, queda en "General".
 */
@Component
public class CentroCostoUsuario {

    private final CentroCostoGeneral general;
    private final JdbcTemplate jdbc;

    /**
     * @param general centro General de la empresa
     * @param jdbc    lectura del ajuste de permisos de una persona
     */
    public CentroCostoUsuario(CentroCostoGeneral general, JdbcTemplate jdbc) {
        this.general = general;
        this.jdbc = jdbc;
    }

    /**
     * Decide si alguien puede solicitar: el ajuste a mano manda sobre lo que den los roles.
     *
     * @param roles  roles de la persona
     * @param ajuste ajuste a mano del permiso de solicitar ({@code true} sumado, {@code false} quitado,
     *               {@code null} sin ajuste)
     * @return {@code true} si puede hacer solicitudes
     */
    public static boolean puedeSolicitar(Set<Rol> roles, Boolean ajuste) {
        if (ajuste != null) {
            return ajuste;
        }
        return roles.stream().anyMatch(r -> r.getPermisos().stream()
                .anyMatch(p -> Permisos.SOLICITUD_GESTIONAR.equals(p.getCodigo())));
    }

    /**
     * Ajuste a mano del permiso de solicitar de una persona de la empresa del contexto.
     *
     * @param usuarioId persona ({@code null} si aún no existe)
     * @return {@code true} sumado, {@code false} quitado, {@code null} sin ajuste
     */
    public Boolean ajusteSolicitar(Long usuarioId) {
        if (usuarioId == null) {
            return null;
        }
        List<Boolean> filas = jdbc.query("SELECT up.concedido FROM usuario_permiso up JOIN permiso p "
                + "ON p.id = up.permiso_id WHERE up.usuario_id = ? AND up.empresa_id = ? AND p.codigo = ?",
                (rs, n) -> rs.getBoolean(1), usuarioId, EmpresaContexto.requerida(), Permisos.SOLICITUD_GESTIONAR);
        return filas.isEmpty() ? null : filas.get(0);
    }

    /**
     * Centro de costo con el que se guarda a una persona al crearla o editarla (D66): sin permiso de solicitar,
     * ninguno; con permiso, el pedido o, si no pidió, "General".
     *
     * @param roles     roles que tendrá
     * @param usuarioId persona que se edita ({@code null} si se está creando)
     * @param pedido    centro elegido en la pantalla ({@code null} si no eligió)
     * @return id del centro, o {@code null} si no puede solicitar
     */
    public Long resolver(Set<Rol> roles, Long usuarioId, Long pedido) {
        if (!puedeSolicitar(roles, ajusteSolicitar(usuarioId))) {
            return null;
        }
        return pedido != null ? pedido : general.id();
    }

    /**
     * Da "General" a quien puede solicitar y no tiene centro (permiso suelto, rol propio, vínculo de grupo). Nunca
     * borra ni cambia un centro existente y no toca a los usuarios de proveedor.
     *
     * @param u persona
     * @return {@code true} si se le asignó "General"
     */
    public boolean completar(Usuario u) {
        if (u.getProveedorId() != null || u.getCentroCostoId() != null
                || !puedeSolicitar(u.getRoles(), ajusteSolicitar(u.getId()))) {
            return false;
        }
        u.setCentroCostoId(general.id());
        return true;
    }
}
