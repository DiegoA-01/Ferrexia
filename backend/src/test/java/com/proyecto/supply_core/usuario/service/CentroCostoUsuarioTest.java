package com.proyecto.supply_core.usuario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.proyecto.supply_core.common.tenant.EmpresaDePrueba;
import com.proyecto.supply_core.empresa.service.CentroCostoGeneral;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.usuario.entity.Permiso;
import com.proyecto.supply_core.usuario.entity.Rol;
import com.proyecto.supply_core.usuario.entity.Usuario;

/** Pruebas de la regla "quien puede solicitar tiene centro" (spec 063). */
@ExtendWith(EmpresaDePrueba.class)
class CentroCostoUsuarioTest {

    private static final long GENERAL = 100L;

    private final CentroCostoGeneral general = mock(CentroCostoGeneral.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CentroCostoUsuario regla = new CentroCostoUsuario(general, jdbc);

    /** Rol de prueba, con o sin el permiso de solicitar. */
    private static Rol rol(boolean solicita) {
        Rol r = new Rol();
        r.setCodigo(solicita ? "COMPRADOR" : "CAJERO");
        if (solicita) {
            Permiso p = new Permiso();
            p.setCodigo(Permisos.SOLICITUD_GESTIONAR);
            r.getPermisos().add(p);
        }
        return r;
    }

    /** Hace que la consulta del ajuste devuelva el valor dado (o ninguno si es null). */
    @SuppressWarnings("unchecked")
    private void ajuste(Boolean valor) {
        when(jdbc.query(contains("usuario_permiso"), any(RowMapper.class), anyLong(), anyLong(), anyString()))
                .thenReturn(valor == null ? List.of() : List.of(valor));
    }

    private static Usuario usuario(Rol rol) {
        Usuario u = new Usuario();
        u.setId(5L);
        u.getRoles().add(rol);
        return u;
    }

    @Test
    void puedeSolicitarSegunRolYAjuste() {
        assertTrue(CentroCostoUsuario.puedeSolicitar(Set.of(rol(true)), null));
        assertFalse(CentroCostoUsuario.puedeSolicitar(Set.of(rol(false)), null));
        assertTrue(CentroCostoUsuario.puedeSolicitar(Set.of(rol(false)), true));
        assertFalse(CentroCostoUsuario.puedeSolicitar(Set.of(rol(true)), false));
    }

    @Test
    void resolverSinPermisoDevuelveNullAunqueSePidaUnCentro() {
        ajuste(null);
        assertNull(regla.resolver(Set.of(rol(false)), 5L, 9L));
    }

    @Test
    void resolverConPermisoYSinPedidoDaGeneral() {
        ajuste(null);
        when(general.id()).thenReturn(GENERAL);
        assertEquals(GENERAL, regla.resolver(Set.of(rol(true)), 5L, null));
    }

    @Test
    void resolverConPermisoYPedidoDaElPedido() {
        ajuste(null);
        assertEquals(9L, regla.resolver(Set.of(rol(true)), null, 9L));
    }

    @Test
    void completarAsignaGeneralAQuienPuedeYNoTieneCentro() {
        ajuste(null);
        when(general.id()).thenReturn(GENERAL);
        Usuario u = usuario(rol(true));
        assertTrue(regla.completar(u));
        assertEquals(GENERAL, u.getCentroCostoId());
    }

    @Test
    void completarConAjusteSumadoAsignaAunqueElRolNoLoDe() {
        ajuste(true);
        when(general.id()).thenReturn(GENERAL);
        Usuario u = usuario(rol(false));
        assertTrue(regla.completar(u));
    }

    @Test
    void completarNoPisaUnCentroNiTocaProveedoresNiAQuienNoPuede() {
        ajuste(null);
        when(general.id()).thenReturn(GENERAL);
        Usuario conCentro = usuario(rol(true));
        conCentro.setCentroCostoId(9L);
        assertFalse(regla.completar(conCentro));
        assertEquals(9L, conCentro.getCentroCostoId());

        Usuario proveedor = usuario(rol(true));
        proveedor.setProveedorId(3L);
        assertFalse(regla.completar(proveedor));
        assertNull(proveedor.getCentroCostoId());

        Usuario cajero = usuario(rol(false));
        assertFalse(regla.completar(cajero));
        assertNull(cajero.getCentroCostoId());
    }

    @Test
    void sinUsuarioNoHayAjuste() {
        assertNull(regla.ajusteSolicitar(null));
    }
}
