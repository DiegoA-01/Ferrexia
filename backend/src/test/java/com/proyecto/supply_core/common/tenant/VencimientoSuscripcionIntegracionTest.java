package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoNuevo;
import com.proyecto.supply_core.plataforma.entity.UsuarioPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.MetodoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.UsuarioPlataformaRepository;
import com.proyecto.supply_core.plataforma.service.PagoSuscripcionService;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;
import com.proyecto.supply_core.plataforma.service.VencimientoSuscripcionPaso;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Vencimiento de la suscripción contra MySQL real (spec 061): el ciclo completo de avisos y suspensión sin repetir
 * nada al correrlo otra vez, los avisos solo al Dueño de la empresa, y que un pago recibido reactive la empresa
 * suspendida por falta de pago (también prueba las consultas de la lista y del resumen con filtros vacíos).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VencimientoSuscripcionIntegracionTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private VencimientoSuscripcionPaso paso;
    @Autowired private PagoSuscripcionService pagos;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UsuarioPlataformaRepository usuariosPlataforma;

    private Long empresa;
    private Long dueno;
    private Long cajero;
    private Long usuarioPlataforma;

    @BeforeAll
    void sembrar() {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "Vencimiento S.A.S.", "Vencimiento S.A.S.", "900000555-5", "venc-x");
        empresa = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'venc-x'", Long.class);
        jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado, vence_en) "
                + "SELECT ?, id, 'PRUEBA', ? FROM plan WHERE codigo = 'EMPRESARIAL'", empresa,
                LocalDate.now().minusDays(4));
        EmpresaContexto.como(empresa, () -> {
            dueno = usuario("dueno@venc-x.test", "ADMIN_SISTEMA");
            cajero = usuario("cajero@venc-x.test", "CAJERO");
        });
        usuarioPlataforma = EmpresaContexto.sinEmpresa(() -> {
            UsuarioPlataforma u = new UsuarioPlataforma();
            u.setCorreo("dueno-plataforma@venc-x.test");
            u.setNombre("Dueño de prueba");
            u.setHashPassword(passwordEncoder.encode("ClavePlataforma2026"));
            return usuariosPlataforma.save(u).getId();
        });
    }

    private Long usuario(String correo, String rol) {
        Usuario u = new Usuario();
        u.setNombreCompleto(rol + " de prueba");
        u.setCorreo(correo);
        u.setHashPassword(passwordEncoder.encode("Secreta123"));
        u.getRoles().add(roles.findByCodigo(rol).orElseThrow());
        return usuarios.save(u).getId();
    }

    @AfterAll
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        String e = String.valueOf(empresa);
        jdbc.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                for (String tabla : List.of("pago_suscripcion", "aviso_suscripcion", "auditoria_plataforma", "suscripcion",
                        "notificacion", "auditoria")) {
                    st.execute("DELETE FROM " + tabla + " WHERE empresa_id = " + e);
                }
                st.execute("DELETE FROM refresh_token WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM usuario_rol WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM usuario WHERE empresa_id = " + e);
                st.execute("DELETE FROM empresa WHERE id = " + e);
                st.execute("DELETE FROM usuario_plataforma WHERE id = " + usuarioPlataforma);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }

    private Accion revisar(LocalDate dia) {
        return EmpresaContexto.como(empresa, () -> paso.revisar(empresa, dia));
    }

    private int cuenta(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void cicloCompletoSinRepetirYSoloAlDuenoYUnPagoReactiva() {
        LocalDate vence = LocalDate.now().minusDays(4);

        assertEquals(Accion.AVISO_PREVIO, revisar(vence.minusDays(3)));
        assertEquals(Accion.AVISO_GRACIA, revisar(vence));
        assertEquals(Accion.NADA, revisar(vence), "el mismo día no repite el aviso");
        assertEquals(Accion.AVISO_GRACIA, revisar(vence.plusDays(1)));
        assertEquals(Accion.AVISO_GRACIA, revisar(vence.plusDays(3)));
        assertEquals("PRUEBA", jdbc.queryForObject("SELECT estado FROM suscripcion WHERE empresa_id = ?", String.class, empresa));

        assertEquals(Accion.SUSPENDER, revisar(vence.plusDays(4)));
        assertEquals("SUSPENDIDA", jdbc.queryForObject("SELECT estado FROM suscripcion WHERE empresa_id = ?", String.class, empresa));
        assertEquals(1, cuenta("SELECT suspension_automatica FROM suscripcion WHERE empresa_id = ?", empresa));

        int avisos = cuenta("SELECT COUNT(*) FROM aviso_suscripcion WHERE empresa_id = ?", empresa);
        int auditorias = cuenta("SELECT COUNT(*) FROM auditoria_plataforma WHERE empresa_id = ?", empresa);
        assertEquals(5, avisos);
        assertEquals(Accion.NADA, revisar(vence.plusDays(4)), "una suspendida no se vuelve a tocar");
        assertEquals(Accion.NADA, revisar(vence.plusDays(5)));
        assertEquals(avisos, cuenta("SELECT COUNT(*) FROM aviso_suscripcion WHERE empresa_id = ?", empresa));
        assertEquals(auditorias, cuenta("SELECT COUNT(*) FROM auditoria_plataforma WHERE empresa_id = ?", empresa));

        // solo el Dueño recibe los avisos; el cajero ninguno
        assertEquals(1, cuenta("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? AND evento = 'SUSCRIPCION_POR_VENCER'", dueno));
        assertEquals(3, cuenta("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? AND evento = 'SUSCRIPCION_EN_GRACIA'", dueno));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? AND evento = 'SUSCRIPCION_SUSPENDIDA'", dueno));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ?", cajero));

        EmpresaContexto.sinEmpresa(this::reciboUnPagoYSeReactiva); // la consola trabaja sin empresa
    }

    private void reciboUnPagoYSeReactiva() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(usuarioPlataforma, "d@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        LocalDate hoy = LocalDate.now();

        var pago = pagos.registrar(new PagoNuevo(empresa, new BigDecimal("150000.50"), MetodoPagoSuscripcion.TRANSFERENCIA,
                "REF-1", EstadoPagoSuscripcion.RECIBIDO, 1, hoy, null));

        assertEquals(hoy, pago.periodoDesde());
        assertEquals(hoy.plusMonths(1), pago.periodoHasta());
        assertEquals("ACTIVA", jdbc.queryForObject("SELECT estado FROM suscripcion WHERE empresa_id = ?", String.class, empresa));
        assertEquals(0, cuenta("SELECT suspension_automatica FROM suscripcion WHERE empresa_id = ?", empresa));
        assertEquals(hoy.plusMonths(1).toString(),
                jdbc.queryForObject("SELECT vence_en FROM suscripcion WHERE empresa_id = ?", String.class, empresa));

        // lista y resumen con filtros vacíos y con filtros
        var pagina = pagos.buscar(empresa, null, null, null, PageRequest.of(0, 20));
        assertEquals(1, pagina.totalElementos());
        assertEquals("Vencimiento S.A.S.", pagina.contenido().get(0).empresaNombre());
        assertTrue(pagos.buscar(null, EstadoPagoSuscripcion.PENDIENTE, hoy, hoy, PageRequest.of(0, 20)).contenido()
                .stream().noneMatch(p -> p.empresaId().equals(empresa)));
        var resumen = pagos.resumen(empresa, null, hoy.minusDays(1), hoy);
        assertEquals(new BigDecimal("150000.50"), resumen.totalRecibido());
        assertFalse(pagos.historialDe(empresa).isEmpty());

        // pago adelantado de 24 meses: el CHECK de la base (hasta 120) lo acepta y el periodo sigue el vencimiento vigente
        LocalDate venceAntes = hoy.plusMonths(1);
        var adelantado = pagos.registrar(new PagoNuevo(empresa, new BigDecimal("3600000"), MetodoPagoSuscripcion.TRANSFERENCIA,
                "REF-24", EstadoPagoSuscripcion.RECIBIDO, 24, hoy, null));
        assertEquals(24, adelantado.meses());
        assertEquals(venceAntes, adelantado.periodoDesde());
        assertEquals(venceAntes.plusMonths(24), adelantado.periodoHasta());
        assertEquals(24, cuenta("SELECT meses FROM pago_suscripcion WHERE empresa_id = ? AND referencia = 'REF-24'", empresa));
        assertEquals(venceAntes.plusMonths(24).toString(),
                jdbc.queryForObject("SELECT vence_en FROM suscripcion WHERE empresa_id = ?", String.class, empresa));
    }
}
