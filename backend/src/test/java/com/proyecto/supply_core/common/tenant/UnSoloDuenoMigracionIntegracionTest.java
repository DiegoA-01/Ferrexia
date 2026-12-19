package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Migración V81 (spec 065, D70) contra MySQL real: lee el procedimiento del propio archivo de la migración, lo crea,
 * lo llama por cada empresa de prueba (el mismo código que corre Flyway, limitado a lo que la prueba siembra) y lo
 * borra. Cada caso siembra y borra lo suyo: no asume ninguna fila previa (en el CI la base está vacía).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UnSoloDuenoMigracionIntegracionTest {

    /** Clave en claro de los administradores de prueba. */
    private static final String CLAVE = "Secreta123";
    /** Prefijo del código público de las empresas de esta prueba (así se borran). */
    private static final String PREFIJO = "v81-";

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired private PasswordEncoder passwordEncoder;

    private String hashClave;
    private String procedimiento;
    private long contador;

    /** Lee el procedimiento de la V81 (texto entre {@code DELIMITER //} y {@code //}). */
    @BeforeEach
    void preparar() throws IOException {
        borrarLoSembrado();
        hashClave = passwordEncoder.encode(CLAVE);
        String sql = new ClassPathResource("db/migration/V81__un_solo_dueno.sql")
                .getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
        int ini = sql.indexOf("DELIMITER //\n") + "DELIMITER //\n".length();
        int fin = sql.indexOf("//\nDELIMITER ;");
        procedimiento = sql.substring(ini, fin).trim();
    }

    /** Borra lo que la prueba sembró. */
    @AfterEach
    void limpiar() {
        borrarLoSembrado();
    }

    /** Quita empresas, usuarios, cuentas de dueño y grupos sembrados (por prefijo de código y de correo). */
    private void borrarLoSembrado() {
        List<Long> empresas = jdbc.queryForList("SELECT id FROM empresa WHERE codigo_publico LIKE ?", Long.class, PREFIJO + "%");
        List<Long> grupos = jdbc.queryForList("SELECT DISTINCT grupo_id FROM empresa WHERE codigo_publico LIKE ? "
                + "AND grupo_id IS NOT NULL", Long.class, PREFIJO + "%");
        grupos.addAll(jdbc.queryForList("SELECT id FROM grupo_empresa WHERE nombre LIKE 'V81 %'", Long.class));
        for (Long e : empresas) {
            jdbc.update("DELETE FROM auditoria WHERE empresa_id = ?", e);
            jdbc.update("DELETE FROM usuario_grupo_empresa WHERE empresa_id = ?", e);
            jdbc.update("DELETE FROM refresh_token WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = ?)", e);
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = ?)", e);
            jdbc.update("DELETE FROM usuario WHERE empresa_id = ?", e);
            jdbc.update("DELETE FROM suscripcion WHERE empresa_id = ?", e);
            jdbc.update("DELETE FROM empresa WHERE id = ?", e);
        }
        for (Long g : grupos.stream().distinct().toList()) {
            jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_grupo_id IN (SELECT id FROM usuario_grupo WHERE grupo_id = ?)", g);
            jdbc.update("DELETE FROM usuario_grupo WHERE grupo_id = ?", g);
            jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", g);
        }
    }

    /** Crea el procedimiento, lo llama para una empresa y lo borra (aunque falle). */
    private void migrar(Long empresaId) {
        jdbc.execute("DROP PROCEDURE IF EXISTS sp_v81_un_solo_dueno");
        jdbc.execute(procedimiento);
        try {
            jdbc.update("CALL sp_v81_un_solo_dueno(?)", empresaId);
        } finally {
            jdbc.execute("DROP PROCEDURE IF EXISTS sp_v81_un_solo_dueno");
        }
    }

    /** Siembra una empresa (con su suscripción) y devuelve su id; {@code grupoId} puede ser nulo. */
    private Long empresa(String nombreComercial, Long grupoId) {
        long n = ++contador;
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico, grupo_id) "
                + "VALUES (?, ?, ?, 'COP', ?, ?)", nombreComercial + " S.A.S.", nombreComercial, "9008" + System.nanoTime() % 100000 + n,
                PREFIJO + n + "-" + (System.nanoTime() % 100000), grupoId);
        Long id = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico LIKE ? ORDER BY id DESC LIMIT 1", Long.class,
                PREFIJO + n + "-%");
        jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado) SELECT ?, id, 'ACTIVA' FROM plan WHERE codigo = 'EMPRESARIAL'", id);
        return id;
    }

    /** Siembra un usuario de la empresa con el rol dado y devuelve su id. */
    private Long usuario(Long empresaId, String correo, String rol, boolean activo, boolean conCorreoLogin) {
        jdbc.update("INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password, activo, "
                + "mfa_secreto, mfa_activo, intentos_fallidos) VALUES (?, ?, ?, ?, ?, ?, 'SECRETOMFA', 1, 2)",
                empresaId, "Usuario " + correo, correo, conCorreoLogin ? correo.toLowerCase() : null, hashClave, activo ? 1 : 0);
        Long id = jdbc.queryForObject("SELECT id FROM usuario WHERE empresa_id = ? AND correo = ?", Long.class, empresaId, correo);
        jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = ?", id, rol);
        return id;
    }

    /** Siembra un refresh token vigente del usuario. */
    private void refresh(Long usuarioId, String hash) {
        jdbc.update("INSERT INTO refresh_token (usuario_id, familia, token_hash, expira_en) VALUES (?, UUID(), ?, "
                + "DATE_ADD(NOW(), INTERVAL 1 DAY))", usuarioId, hash.repeat(64).substring(0, 64));
    }

    private int cuentas(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /** Dos administradores activos: el de menor id queda dueño con su clave, MFA y bloqueo; el otro sigue igual. */
    @Test
    void elAdministradorMasAntiguoPasaADuenoYElOtroSigueComoAdministrador() {
        Long e = empresa("V81 Ferre", null);
        Long primero = usuario(e, "v81-uno@v81.test", "ADMIN_SISTEMA", true, true);
        Long segundo = usuario(e, "v81-dos@v81.test", "ADMIN_SISTEMA", true, true);
        refresh(primero, "a");

        migrar(e);

        Long grupo = jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, e);
        assertNotNull(grupo);
        assertEquals("V81 Ferre", jdbc.queryForObject("SELECT nombre FROM grupo_empresa WHERE id = ?", String.class, grupo));
        Map<String, Object> cuenta = jdbc.queryForMap("SELECT * FROM usuario_grupo WHERE grupo_id = ?", grupo);
        assertEquals("v81-uno@v81.test", cuenta.get("correo"));
        assertEquals(hashClave, cuenta.get("hash_password"));
        assertEquals("SECRETOMFA", cuenta.get("mfa_secreto"));
        assertEquals(2, ((Number) cuenta.get("intentos_fallidos")).intValue());
        assertEquals(1, cuentas("SELECT COUNT(*) FROM usuario_grupo_empresa WHERE usuario_grupo_id = ? AND empresa_id = ? "
                + "AND usuario_id = ?", cuenta.get("id"), e, primero));
        Map<String, Object> interno = jdbc.queryForMap("SELECT * FROM usuario WHERE id = ?", primero);
        assertNull(interno.get("correo_login"));
        assertEquals("!sin-clave-v81", interno.get("hash_password"));
        assertEquals(1, ((Number) interno.get("version_sesion")).intValue());
        assertEquals(Boolean.FALSE, interno.get("mfa_activo"));
        assertEquals(1, cuentas("SELECT COUNT(*) FROM refresh_token WHERE usuario_id = ? AND revocado_en IS NOT NULL", primero));
        Map<String, Object> otro = jdbc.queryForMap("SELECT * FROM usuario WHERE id = ?", segundo);
        assertEquals("v81-dos@v81.test", otro.get("correo_login"));
        assertEquals(hashClave, otro.get("hash_password"));
        assertEquals(0, cuentas("SELECT COUNT(*) FROM usuario_grupo_empresa WHERE usuario_id = ?", segundo));
    }

    /** Después de migrar, el dueño entra con la clave de siempre (una sola sede) y el otro administrador sigue entrando igual. */
    @Test
    void despuesDeMigrarElDuenoYElOtroAdministradorEntranConLaClaveDeSiempre() throws Exception {
        Long e = empresa("V81 Entra", null);
        Long primero = usuario(e, "v81-entra1@v81.test", "ADMIN_SISTEMA", true, true);
        Long segundo = usuario(e, "v81-entra2@v81.test", "ADMIN_SISTEMA", true, true);
        jdbc.update("UPDATE usuario SET mfa_activo = 0, mfa_secreto = NULL WHERE id IN (?, ?)", primero, segundo);

        migrar(e);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"v81-entra1@v81.test\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.usuario.dueno").value(true))
                .andExpect(jsonPath("$.eleccionSede").doesNotExist());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"v81-entra2@v81.test\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.dueno").value(false));
    }

    /** Dos empresas con el mismo nombre comercial: el segundo grupo lleva " 2". */
    @Test
    void elNombreRepetidoDelGrupoLlevaNumero() {
        Long a = empresa("V81 Repetida", null);
        Long b = empresa("V81 Repetida", null);

        migrar(a);
        migrar(b);

        assertEquals("V81 Repetida", jdbc.queryForObject("SELECT g.nombre FROM grupo_empresa g JOIN empresa e ON e.grupo_id = g.id "
                + "WHERE e.id = ?", String.class, a));
        assertEquals("V81 Repetida 2", jdbc.queryForObject("SELECT g.nombre FROM grupo_empresa g JOIN empresa e ON e.grupo_id = g.id "
                + "WHERE e.id = ?", String.class, b));
    }

    /** Una empresa que ya está en un grupo con dueño no se toca: ni grupo nuevo ni cuenta nueva. */
    @Test
    void laEmpresaDeUnGrupoConDuenoNoCambia() {
        jdbc.update("INSERT INTO grupo_empresa (nombre, activo) VALUES ('V81 Con dueno', 1)");
        Long grupo = jdbc.queryForObject("SELECT id FROM grupo_empresa WHERE nombre = 'V81 Con dueno'", Long.class);
        Long e = empresa("V81 Grupal", grupo);
        Long interno = usuario(e, "v81-interno@v81.test", "ADMIN_SISTEMA", true, false);
        jdbc.update("INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password) VALUES (?, 'Dueño', 'v81-duenog@v81.test', ?)",
                grupo, hashClave);
        Long cuenta = jdbc.queryForObject("SELECT id FROM usuario_grupo WHERE grupo_id = ?", Long.class, grupo);
        jdbc.update("INSERT INTO usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id) VALUES (?, ?, ?)", cuenta, e, interno);
        int gruposAntes = cuentas("SELECT COUNT(*) FROM grupo_empresa");
        int cuentasAntes = cuentas("SELECT COUNT(*) FROM usuario_grupo");

        migrar(e);

        assertEquals(grupo, jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, e));
        assertEquals(gruposAntes, cuentas("SELECT COUNT(*) FROM grupo_empresa"));
        assertEquals(cuentasAntes, cuentas("SELECT COUNT(*) FROM usuario_grupo"));
        assertEquals(1, cuentas("SELECT COUNT(*) FROM usuario_grupo_empresa WHERE usuario_id = ?", interno));
    }

    /** Sin ningún ADMIN_SISTEMA activo: grupo propio, sin cuenta de dueño. */
    @Test
    void sinAdministradorActivoQuedaElGrupoSinDueno() {
        Long e = empresa("V81 Sin admin", null);
        usuario(e, "v81-inactivo@v81.test", "ADMIN_SISTEMA", false, true);
        usuario(e, "v81-cajero@v81.test", "CAJERO", true, true);

        migrar(e);

        Long grupo = jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, e);
        assertNotNull(grupo);
        assertEquals(0, cuentas("SELECT COUNT(*) FROM usuario_grupo WHERE grupo_id = ?", grupo));
        assertEquals(0, cuentas("SELECT COUNT(*) FROM usuario_grupo_empresa WHERE empresa_id = ?", e));
        assertEquals(2, cuentas("SELECT COUNT(*) FROM usuario WHERE empresa_id = ? AND correo_login IS NOT NULL", e));
    }

    /** Conflicto 1: el correo del administrador que pasaría a dueño ya es de una cuenta de dueño. */
    @Test
    void seDetieneSiElCorreoDelAdministradorYaEsDeUnDueno() {
        jdbc.update("INSERT INTO grupo_empresa (nombre, activo) VALUES ('V81 Otro grupo', 1)");
        Long otro = jdbc.queryForObject("SELECT id FROM grupo_empresa WHERE nombre = 'V81 Otro grupo'", Long.class);
        jdbc.update("INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password) VALUES (?, 'Dueño', 'v81-choque@v81.test', ?)",
                otro, hashClave);
        Long e = empresa("V81 Choque uno", null);
        Long admin = usuario(e, "V81-Choque@v81.test", "ADMIN_SISTEMA", true, true);
        int gruposAntes = cuentas("SELECT COUNT(*) FROM grupo_empresa");
        int cuentasAntes = cuentas("SELECT COUNT(*) FROM usuario_grupo");

        DataAccessException ex = assertThrows(DataAccessException.class, () -> migrar(e));

        assertTrue(ex.getMessage().contains("V81:"), ex.getMessage());
        assertTrue(ex.getMessage().toLowerCase().contains("v81-choque@v81.test"), ex.getMessage());
        assertSinCambios(e, admin, gruposAntes, cuentasAntes);
    }

    /** Conflicto 2: el correo de una cuenta de dueño lo usa un usuario de esa empresa. */
    @Test
    void seDetieneSiElCorreoDeUnDuenoLoUsaUnUsuarioDeLaEmpresa() {
        jdbc.update("INSERT INTO grupo_empresa (nombre, activo) VALUES ('V81 Otro dos', 1)");
        Long otro = jdbc.queryForObject("SELECT id FROM grupo_empresa WHERE nombre = 'V81 Otro dos'", Long.class);
        jdbc.update("INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password) VALUES (?, 'Dueño', 'v81-choque2@v81.test', ?)",
                otro, hashClave);
        Long e = empresa("V81 Choque dos", null);
        Long usuario = usuario(e, "v81-choque2@v81.test", "CAJERO", true, true);
        int gruposAntes = cuentas("SELECT COUNT(*) FROM grupo_empresa");
        int cuentasAntes = cuentas("SELECT COUNT(*) FROM usuario_grupo");

        DataAccessException ex = assertThrows(DataAccessException.class, () -> migrar(e));

        assertTrue(ex.getMessage().contains("V81:"), ex.getMessage());
        assertTrue(ex.getMessage().contains("v81-choque2@v81.test"), ex.getMessage());
        assertSinCambios(e, usuario, gruposAntes, cuentasAntes);
    }

    /** La base queda igual tras el conflicto: sin grupo nuevo, sin cuenta nueva y el usuario intacto. */
    private void assertSinCambios(Long empresaId, Long usuarioId, int gruposAntes, int cuentasAntes) {
        assertNull(jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, empresaId));
        assertEquals(gruposAntes, cuentas("SELECT COUNT(*) FROM grupo_empresa"));
        assertEquals(cuentasAntes, cuentas("SELECT COUNT(*) FROM usuario_grupo"));
        Map<String, Object> u = jdbc.queryForMap("SELECT * FROM usuario WHERE id = ?", usuarioId);
        assertNotNull(u.get("correo_login"));
        assertEquals(hashClave, u.get("hash_password"));
        assertNotEquals("!sin-clave-v81", u.get("hash_password"));
    }
}
