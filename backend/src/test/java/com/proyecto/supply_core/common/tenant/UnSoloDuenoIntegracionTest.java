package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;
import com.proyecto.supply_core.security.jwt.JwtUtil;

/**
 * Un solo dueño de punta a punta (spec 065) contra MySQL real y MockMvc: alta por la consola, ingreso único, elección y
 * cambio de sede, corte de sesiones por cambio de clave, restablecimiento y desactivación, y "agregar sede" sin dueño.
 * Cada caso crea y borra lo suyo, incluido su propio usuario de plataforma: no asume ninguna fila previa (en el CI la
 * base está vacía) ni el id 1.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UnSoloDuenoIntegracionTest {

    /** Clave del dueño de prueba (cumple la regla fuerte: 12 o más, mayúscula, minúscula, número y símbolo). */
    private static final String CLAVE = "Dueno#Prueba2026";
    /** Correo del usuario de plataforma de esta prueba. */
    private static final String PLATAFORMA = "plataforma065@x.com";
    private static final String CT = MediaType.APPLICATION_JSON_VALUE;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private JwtUtil jwtUtil;

    private final ObjectMapper json = new ObjectMapper();
    private final List<Long> empresas = new ArrayList<>();
    private String plataforma;

    /** Crea el usuario de plataforma propio de la prueba y su token. */
    @BeforeEach
    void preparar() {
        borrarTodo();
        jdbc.update("INSERT INTO usuario_plataforma (correo, nombre, hash_password) VALUES (?, 'Plataforma 065', 'sin-uso')", PLATAFORMA);
        Long id = jdbc.queryForObject("SELECT id FROM usuario_plataforma WHERE correo = ?", Long.class, PLATAFORMA);
        plataforma = "Bearer " + jwtUtil.generarPlataforma(new PlataformaAutenticada(id, PLATAFORMA, "Plataforma 065"));
    }

    /** Borra lo creado por el caso. */
    @AfterEach
    void limpiar() {
        borrarTodo();
    }

    /** Borra las empresas creadas (con sus grupos y dueños) y el usuario de plataforma. */
    private void borrarTodo() {
        List<Long> aBorrar = new ArrayList<>(empresas);
        aBorrar.addAll(jdbc.queryForList("SELECT id FROM empresa WHERE nit LIKE '90606%'", Long.class));
        for (Long e : aBorrar.stream().distinct().toList()) {
            borrarEmpresa(e);
        }
        empresas.clear();
        jdbc.update("DELETE FROM auditoria_plataforma WHERE usuario_plataforma_id IN "
                + "(SELECT id FROM usuario_plataforma WHERE correo = ?)", PLATAFORMA);
        jdbc.update("DELETE FROM usuario_plataforma WHERE correo = ?", PLATAFORMA);
    }

    /** Borra una empresa y, si su grupo queda vacío, las cuentas de dueño y el grupo. */
    private void borrarEmpresa(Long id) {
        List<Long> grupos = jdbc.queryForList("SELECT grupo_id FROM empresa WHERE id = ? AND grupo_id IS NOT NULL", Long.class, id);
        jdbc.update("DELETE FROM usuario_grupo_empresa WHERE empresa_id = ?", id);
        String deLaEmpresa = "(SELECT id FROM usuario WHERE empresa_id = ?)";
        jdbc.update("DELETE FROM refresh_token WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM notificacion WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM recuperacion_password WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM auditoria WHERE empresa_id = ? OR usuario_id IN " + deLaEmpresa, id, id);
        jdbc.update("DELETE FROM usuario_rol WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM usuario WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM config_pesos_evaluacion_detalle WHERE config_pesos_evaluacion_id IN "
                + "(SELECT id FROM config_pesos_evaluacion WHERE empresa_id = ?)", id);
        jdbc.update("DELETE FROM config_pesos_evaluacion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM empresa_modulo WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM centro_costo WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM producto WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM categoria_producto WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM sede WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM categoria_movimiento_caja WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM checklist_negociacion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM suscripcion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM empresa WHERE id = ?", id);
        for (Long g : grupos) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM empresa WHERE grupo_id = ?", Integer.class, g) == 0) {
                jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_grupo_id IN (SELECT id FROM usuario_grupo WHERE grupo_id = ?)", g);
                jdbc.update("DELETE FROM usuario_grupo WHERE grupo_id = ?", g);
                jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", g);
            }
        }
    }

    /** Alta por la consola de una empresa con su dueño; devuelve el id de la empresa. */
    private Long alta(String nombre, String nit, String correo) throws Exception {
        String cuerpo = "{\"razonSocial\":\"" + nombre + " S.A.S.\",\"nombreComercial\":\"" + nombre + "\",\"nit\":\"" + nit
                + "\",\"direccionPrincipal\":\"Calle 1 # 2-3\",\"estadoInicial\":\"ACTIVA\",\"adminNombre\":\"Dueño " + nombre
                + "\",\"adminTelefono\":\"3001234567\",\"adminCorreo\":\"" + correo + "\",\"adminCorreoConfirmacion\":\"" + correo
                + "\",\"adminPassword\":\"" + CLAVE + "\",\"adminPasswordConfirmacion\":\"" + CLAVE + "\"}";
        String r = mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                        .contentType(CT).content(cuerpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = json.readTree(r).get("empresa").get("id").asLong();
        empresas.add(id);
        return id;
    }

    /** "Agregar sede" por la consola; devuelve el id de la empresa de la sede. */
    private Long agregarSede(Long origen, String nombre, String nit) throws Exception {
        String r = mvc.perform(post("/api/plataforma/empresas/" + origen + "/sedes").header(HttpHeaders.AUTHORIZATION, plataforma)
                        .contentType(CT).content("{\"razonSocial\":\"" + nombre + " S.A.S.\",\"nombreComercial\":\"" + nombre
                                + "\",\"nit\":\"" + nit + "\",\"direccionPrincipal\":\"Calle 9 # 8-7\",\"estadoInicial\":\"ACTIVA\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = json.readTree(r).get("sede").get("empresa").get("id").asLong();
        empresas.add(id);
        return id;
    }

    /** Ingreso único con el correo y la clave; devuelve la respuesta. */
    private JsonNode login(String correo, String clave) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/login").contentType(CT)
                        .content("{\"correo\":\"" + correo + "\",\"password\":\"" + clave + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    /** Elige una sede con el comprobante. */
    private JsonNode elegir(JsonNode login, Long empresa) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/sedes/elegir").contentType(CT)
                        .content("{\"comprobante\":\"" + login.get("eleccionSede").get("comprobante").asText()
                                + "\",\"empresaId\":" + empresa + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    /** Header Authorization de una sesión. */
    private static String bearer(JsonNode sesion) {
        return "Bearer " + sesion.get("token").asText();
    }

    /** Dueño con dos sedes y una sesión abierta en cada una; devuelve {@code [empresaA, empresaB, sesionA, sesionB, grupoId, cuentaId]}. */
    private Object[] duenoConDosSedes(String correo, String nitA, String nitB) throws Exception {
        Long a = alta("Ferre065 " + nitA, nitA, correo);
        Long b = agregarSede(a, "Ferre065 sur " + nitB, nitB);
        JsonNode login = login(correo, CLAVE);
        Long grupo = jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, a);
        Long cuenta = jdbc.queryForObject("SELECT id FROM usuario_grupo WHERE correo = ?", Long.class, correo);
        return new Object[] { a, b, elegir(login, a), elegir(login, b), grupo, cuenta };
    }

    /** Caso 1: el alta crea grupo, cuenta y vínculo; el dueño entra directo con los permisos exactos del rol. */
    @Test
    void elAltaCreaAlDuenoYEntraDirectoConLosPermisosDeAdministrador() throws Exception {
        String correo = "dueno-065-uno@x.com";
        Long a = alta("Ferre065 uno", "906060001-1", correo);

        assertNotNull(jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, a));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo ug JOIN usuario_grupo_empresa uge "
                + "ON uge.usuario_grupo_id = ug.id WHERE ug.correo = ? AND uge.empresa_id = ?", Integer.class, correo, a));

        JsonNode sesion = login(correo, CLAVE);
        assertTrue(sesion.get("eleccionSede") == null || sesion.get("eleccionSede").isNull());
        assertTrue(sesion.get("usuario").get("dueno").asBoolean());
        assertEquals(a, jwtUtil.validar(sesion.get("token").asText()).empresaId());

        Set<String> esperados = Set.copyOf(jdbc.queryForList("SELECT p.codigo FROM rol_permiso rp JOIN rol r ON r.id = rp.rol_id "
                + "JOIN permiso p ON p.id = rp.permiso_id WHERE r.codigo = 'ADMIN_SISTEMA'", String.class));
        String respuesta = mvc.perform(get("/api/perfil/permisos").header(HttpHeaders.AUTHORIZATION, bearer(sesion)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Set<String> recibidos = new java.util.HashSet<>();
        json.readTree(respuesta).forEach(n -> recibidos.add(n.asText()));
        assertEquals(esperados, recibidos);
    }

    /** Caso 2: con una sede nueva elige entre las dos y cambia de sede; el refresh anterior queda revocado. */
    @Test
    void agregarSedeDaLaEleccionYCambiarDeSedeRevocaElRefreshAnterior() throws Exception {
        String correo = "dueno-065-dos@x.com";
        Long a = alta("Ferre065 dos", "906060002-1", correo);
        Long b = agregarSede(a, "Ferre065 dos sur", "906060003-1");

        JsonNode login = login(correo, CLAVE);
        assertEquals(2, login.get("eleccionSede").get("sedes").size());
        assertTrue(login.get("token") == null || login.get("token").isNull());
        JsonNode sesionA = elegir(login, a);
        String refreshA = sesionA.get("refreshToken").asText();

        JsonNode sesionB = json.readTree(mvc.perform(post("/api/auth/sedes/" + b + "/entrar")
                        .header(HttpHeaders.AUTHORIZATION, bearer(sesionA)).contentType(CT)
                        .content("{\"refreshToken\":\"" + refreshA + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(b, jwtUtil.validar(sesionB.get("token").asText()).empresaId());
        mvc.perform(post("/api/auth/refresh").contentType(CT).content("{\"refreshToken\":\"" + refreshA + "\"}"))
                .andExpect(status().isUnauthorized());

        // la sesión renovada por /refresh sigue pudiendo cambiar de sede
        JsonNode renovada = json.readTree(mvc.perform(post("/api/auth/refresh").contentType(CT)
                        .content("{\"refreshToken\":\"" + sesionB.get("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/auth/sedes/" + a + "/entrar").header(HttpHeaders.AUTHORIZATION, bearer(renovada))
                        .contentType(CT).content("{\"refreshToken\":\"" + renovada.get("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk());
    }

    /** Caso 3: cambiar la clave del dueño en su perfil corta las sesiones de las dos sedes. */
    @Test
    void cambiarLaClaveDelPerfilCortaLasSesionesDeLasDosSedes() throws Exception {
        String correo = "dueno-065-tres@x.com";
        Object[] d = duenoConDosSedes(correo, "906060004-1", "906060005-1");
        String tokenA = bearer((JsonNode) d[2]);
        String tokenB = bearer((JsonNode) d[3]);
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isOk());

        String nueva = "Dueno#Nueva2026x";
        mvc.perform(put("/api/perfil/password").header(HttpHeaders.AUTHORIZATION, tokenA).contentType(CT)
                        .content("{\"passwordActual\":\"" + CLAVE + "\",\"passwordNueva\":\"" + nueva + "\"}"))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenB)).andExpect(status().isUnauthorized());
        login(correo, nueva);
        mvc.perform(post("/api/auth/login").contentType(CT).content("{\"correo\":\"" + correo + "\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    /** Caso 4: restablecer la clave desde la consola reiniciando el segundo factor corta las sesiones y limpia el MFA. */
    @Test
    void restablecerLaClaveEnLaConsolaCortaLasSesionesYReiniciaElMfa() throws Exception {
        String correo = "dueno-065-cuatro@x.com";
        Object[] d = duenoConDosSedes(correo, "906060006-1", "906060007-1");
        String tokenA = bearer((JsonNode) d[2]);
        String tokenB = bearer((JsonNode) d[3]);
        jdbc.update("UPDATE usuario_grupo SET mfa_secreto = 'SECRETOPRUEBA', mfa_activo = 1 WHERE id = ?", d[5]);

        String nueva = "Nueva2026abc";
        mvc.perform(post("/api/plataforma/grupos/" + d[4] + "/super-admin/" + d[5] + "/clave")
                        .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(CT)
                        .content("{\"passwordNueva\":\"" + nueva + "\",\"passwordConfirmacion\":\"" + nueva + "\",\"reiniciarMfa\":true}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenB)).andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("SELECT mfa_activo FROM usuario_grupo WHERE id = ?", Integer.class, d[5]));
        assertEquals(null, jdbc.queryForObject("SELECT mfa_secreto FROM usuario_grupo WHERE id = ?", String.class, d[5]));
        login(correo, nueva);
    }

    /** Caso 5: desactivar al dueño en Grupos corta las sesiones de sus dos sedes. */
    @Test
    void desactivarAlDuenoCortaLasSesionesDeSusSedes() throws Exception {
        String correo = "dueno-065-cinco@x.com";
        Object[] d = duenoConDosSedes(correo, "906060008-1", "906060009-1");
        String tokenA = bearer((JsonNode) d[2]);
        String tokenB = bearer((JsonNode) d[3]);

        mvc.perform(patch("/api/plataforma/grupos/" + d[4] + "/super-admin/" + d[5]).header(HttpHeaders.AUTHORIZATION, plataforma)
                        .contentType(CT).content("{\"activo\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));

        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenB)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(CT).content("{\"correo\":\"" + correo + "\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    /** Caso 6: agregar sede a una empresa sin dueño responde 409 SIN_DUENO y no crea ninguna empresa. */
    @Test
    void agregarSedeSinDuenoDa409YNoCreaNada() throws Exception {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) "
                + "VALUES ('Sin dueño 065 S.A.S.', 'Sin dueño 065', '906060010-1', 'COP', 'sin-dueno-065')");
        Long id = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'sin-dueno-065'", Long.class);
        empresas.add(id);
        jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado) SELECT ?, id, 'ACTIVA' FROM plan WHERE codigo = 'EMPRESARIAL'", id);
        Integer antes = jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class);

        mvc.perform(post("/api/plataforma/empresas/" + id + "/sedes").header(HttpHeaders.AUTHORIZATION, plataforma)
                        .contentType(CT).content("{\"razonSocial\":\"Sede S.A.S.\",\"nombreComercial\":\"Sede 065\","
                                + "\"nit\":\"906060011-1\",\"direccionPrincipal\":\"Calle 9 # 8-7\",\"estadoInicial\":\"ACTIVA\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_DUENO"));

        assertEquals(antes, jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class));
    }
}
