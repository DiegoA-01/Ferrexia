package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

/**
 * Renombrar y eliminar grupos contra MySQL real (spec 064): el grupo vacío se borra de verdad, el que tiene una
 * empresa responde 409 y sigue ahí, y el nombre repetido choca. La consola no lee datos de negocio, por eso no hay
 * prueba de fuga entre empresas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GrupoMantenimientoIntegracionTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private GrupoPlataformaService service;

    private Long empresaId;
    /** Usuario de plataforma propio de la prueba: la auditoría exige que exista (no se asume el id 1). */
    private Long plataformaId;

    /** Borra restos de una corrida anterior que se haya cortado a medias (empresa y grupos de prueba). */
    @BeforeAll
    void limpiarRestos() {
        borrarLoCreado();
        jdbc.update("INSERT INTO usuario_plataforma (correo, nombre, hash_password) VALUES ('dueno064@x.com', 'Dueño 064', 'sin-uso')");
        plataformaId = jdbc.queryForObject("SELECT id FROM usuario_plataforma WHERE correo = 'dueno064@x.com'", Long.class);
    }

    /** Simula la petición de la consola: el servicio lee de ahí quién audita. */
    @BeforeEach
    void sesion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(plataformaId, "dueno064@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        // como el AuthFilter en /api/plataforma/**: sin empresa
        EmpresaContexto.fijarSinEmpresa();
    }

    /** Borra lo que la prueba creó. */
    @AfterAll
    void limpiar() {
        EmpresaContexto.limpiar();
        RequestContextHolder.resetRequestAttributes();
        borrarLoCreado();
    }

    /** Quita la empresa de prueba (por su código público) y los grupos de prueba (por su nombre). */
    private void borrarLoCreado() {
        jdbc.update("UPDATE empresa SET grupo_id = NULL WHERE codigo_publico = 'grupo-064'");
        jdbc.update("DELETE FROM empresa WHERE codigo_publico = 'grupo-064'");
        jdbc.update("DELETE FROM grupo_empresa WHERE nombre LIKE '%064%'");
        jdbc.update("DELETE FROM auditoria_plataforma WHERE usuario_plataforma_id IN "
                + "(SELECT id FROM usuario_plataforma WHERE correo = 'dueno064@x.com')");
        jdbc.update("DELETE FROM usuario_plataforma WHERE correo = 'dueno064@x.com'");
    }

    private int cuenta(Long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM grupo_empresa WHERE id = ?", Integer.class, id);
    }

    /** Un grupo vacío se elimina: la fila desaparece y queda en la auditoría. */
    @Test
    void eliminarUnGrupoVacioBorraLaFila() {
        Long id = service.crear("Vacío 064").id();
        assertEquals(1, cuenta(id));

        service.eliminar(id);

        assertEquals(0, cuenta(id));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria_plataforma WHERE accion = 'GRUPO_ELIMINAR' "
                + "AND detalle LIKE ?", Integer.class, "%grupo=" + id + ";%"));
    }

    /** Un grupo con una empresa responde 409 {@code GRUPO_CON_DATOS} y no se borra. */
    @Test
    void eliminarUnGrupoConEmpresaDa409YNoBorra() {
        Long id = service.crear("Con empresa 064").id();
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico, grupo_id) "
                + "VALUES ('Grupo064 S.A.S.', 'Grupo064', '900000064-4', 'COP', 'grupo-064', ?)", id);
        empresaId = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'grupo-064'", Long.class);

        var ex = assertThrows(NegocioException.class, () -> service.eliminar(id));

        assertEquals("GRUPO_CON_DATOS", ex.getCodigo());
        assertEquals(1, cuenta(id));
    }

    /** Renombrar cambia el nombre en la base; repetir el de otro grupo (con otras mayúsculas) da 409. */
    @Test
    void renombrarCambiaElNombreYRechazaElDeOtroGrupo() {
        Long a = service.crear("Alfa 064").id();
        service.crear("Beta 064");

        service.renombrar(a, "  Alfa   renombrado 064 ");

        assertEquals("Alfa renombrado 064", jdbc.queryForObject("SELECT nombre FROM grupo_empresa WHERE id = ?",
                String.class, a));
        var ex = assertThrows(NegocioException.class, () -> service.renombrar(a, "BETA 064"));
        assertEquals("GRUPO_DUPLICADO", ex.getCodigo());
        service.renombrar(a, "ALFA RENOMBRADO 064");
    }
}
