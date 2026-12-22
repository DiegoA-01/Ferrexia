package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.common.util.ConsecutivoGenerator;
import com.proyecto.supply_core.compra.solicitud.service.SlaAprobacionService;
import com.proyecto.supply_core.empresa.entity.CentroCosto;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.CentroCostoRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.inventario.entity.Bodega;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.BodegaRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Pruebas de FUGA entre empresas contra MySQL real (base {@code supply_core_test}, que se recrea sola).
 * Crean dos empresas con los MISMOS códigos, NIT y correos y comprueban que cada una solo ve y toca lo suyo,
 * tanto por los repositorios como por la API completa (filtro, JWT, servicios).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AislamientoEmpresasTest {

    private static final String CLAVE = "Secreta123";

    /** Recrea siempre la base de pruebas y se niega a tocar cualquier otra. */
    @TestConfiguration
    static class BaseDePruebaConfig {

        @Bean
        FlywayMigrationStrategy recrearBaseDePrueba(@Value("${spring.datasource.url}") String url) {
            return flyway -> {
                if (!url.contains("/supply_core_test")) {
                    throw new IllegalStateException("Estas pruebas solo pueden borrar supply_core_test, no " + url);
                }
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ConsecutivoGenerator consecutivos;
    @Autowired private ProductoRepository productos;
    @Autowired private CategoriaProductoRepository categorias;
    @Autowired private UnidadMedidaRepository unidades;
    @Autowired private ProveedorRepository proveedores;
    @Autowired private SedeRepository sedes;
    @Autowired private CentroCostoRepository centros;
    @Autowired private BodegaRepository bodegas;
    @Autowired private com.proyecto.supply_core.pedido.repository.PedidoInternoRepository pedidosInternos;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private StockProductoBodegaRepository stock;
    @Autowired private PlatformTransactionManager transacciones;
    @Autowired private SlaAprobacionService sla;
    @Autowired private com.proyecto.supply_core.plataforma.service.TotpService totp;
    @Autowired private com.proyecto.supply_core.plataforma.repository.UsuarioPlataformaRepository usuariosPlataforma;

    private Long empresaA;
    private Long empresaB;
    private Long productoA;
    private Long productoB;
    private Long usuarioA;
    private Long usuarioB;
    private Long categoriaA;
    private Long categoriaB;
    private Long bodegaA;
    private Long bodegaB;
    private Long proveedorA;
    private Long proveedorB;
    private Long ordenA;
    private Long ordenB;
    private Long lineaOrdenA;
    private Long lineaOrdenB;
    private Long usuarioA2;
    private Long ordenFacturaA;
    private Long lineaFacturaA;
    private Long ordenRevisionA;
    private Long lineaRevisionA;
    private Long ordenFacturaB;
    private Long lineaFacturaB;

    @BeforeAll
    void crearDosEmpresasConLosMismosDatos() {
        empresaA = jdbc.queryForObject("SELECT MIN(id) FROM empresa", Long.class);
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "Empresa B S.A.S.", "Empresa B S.A.S.", "900000999-9", "empresa-b");
        empresaB = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'empresa-b'", Long.class);
        jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado) SELECT ?, id, 'ACTIVA' FROM plan WHERE codigo = 'EMPRESARIAL'", empresaB);

        Long[] a = sembrar(empresaA, "Cable de la empresa A", "a@x.com");
        Long[] b = sembrar(empresaB, "Cable de la empresa B", "b@x.com");
        productoA = a[0]; usuarioA = a[1]; categoriaA = a[2]; bodegaA = a[3];
        productoB = b[0]; usuarioB = b[1]; categoriaB = b[2]; bodegaB = b[3];
        proveedorA = a[4];
        proveedorB = b[4];
        Long[] oa = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-FUGA-A");
        Long[] ob = sembrarOrden(empresaB, proveedorB, bodegaB, productoB, "OC-FUGA-B");
        ordenA = oa[0]; lineaOrdenA = oa[1];
        ordenB = ob[0]; lineaOrdenB = ob[1];
        Long[] fa = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-FUGA-FA");
        Long[] ra = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-FUGA-RA");
        Long[] fb = sembrarOrden(empresaB, proveedorB, bodegaB, productoB, "OC-FUGA-FB");
        ordenFacturaA = fa[0]; lineaFacturaA = fa[1];
        ordenRevisionA = ra[0]; lineaRevisionA = ra[1];
        ordenFacturaB = fb[0]; lineaFacturaB = fb[1];
        usuarioA2 = EmpresaContexto.como(empresaA, () -> {
            Usuario u = new Usuario();
            u.setNombreCompleto("Segundo usuario de A");
            u.setCorreo("segundo@mismo.com");
            u.setHashPassword(passwordEncoder.encode(CLAVE));
            u.getRoles().add(roles.findByCodigo("ADMIN_COMPRAS").orElseThrow());
            return usuarios.save(u).getId();
        });
    }

    /**
     * Completa el JSON de un alta de la consola con los datos que exige la spec 060 y no están escritos: nombre
     * comercial, correo de la empresa, dirección, teléfono y las confirmaciones del correo y la clave.
     *
     * @param json cuerpo con al menos razonSocial, adminCorreo y adminPassword
     * @return el mismo cuerpo con los campos que faltaban
     */
    private static String alta(String json) {
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var nodo = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(json);
            nodo.putIfAbsent("nombreComercial", nodo.get("razonSocial"));
            nodo.putIfAbsent("correoEmpresa", nodo.get("adminCorreo"));
            nodo.putIfAbsent("direccionPrincipal", mapper.getNodeFactory().textNode("Calle 1 # 2-3"));
            nodo.putIfAbsent("adminTelefono", mapper.getNodeFactory().textNode("3001234567"));
            nodo.putIfAbsent("adminCorreoConfirmacion", nodo.get("adminCorreo"));
            nodo.putIfAbsent("adminPasswordConfirmacion", nodo.get("adminPassword"));
            return mapper.writeValueAsString(nodo);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Crea en la empresa los mismos códigos, NIT y nombres: lo único que cambia es la empresa y el nombre. */
    private Long[] sembrar(Long empresa, String nombreProducto, String correo) {
        return EmpresaContexto.como(empresa, () -> {
            CategoriaProducto cat = new CategoriaProducto();
            cat.setNombre("Eléctricos");
            cat = categorias.save(cat);

            Producto p = new Producto();
            p.setCodigo("P-001");
            p.setNombre(nombreProducto);
            p.setCategoria(cat);
            p.setUnidadMedida(unidades.findAll().get(0));
            p = productos.save(p);

            Proveedor prov = new Proveedor();
            prov.setRazonSocial("Proveedor común");
            prov.setNit("800123456-1");
            prov = proveedores.save(prov);

            Sede sede = new Sede();
            sede.setNombre("Sede principal");
            sede = sedes.save(sede);

            CentroCosto cc = new CentroCosto();
            cc.setCodigo("CC-1");
            cc.setNombre("Ventas");
            centros.save(cc);

            Bodega bodega = new Bodega();
            bodega.setNombre("Bodega 1");
            bodega.setSede(sede);
            bodega = bodegas.save(bodega);

            Usuario u = new Usuario();
            u.setNombreCompleto("Admin " + correo);
            u.setCorreo(correo.startsWith("b") ? "admin@mismob.com" : "admin@mismo.com"); // spec 037: el correo es único en todo el sistema
            u.setHashPassword(passwordEncoder.encode(CLAVE));
            u.getRoles().add(roles.findByCodigo("ADMIN_SISTEMA").orElseThrow());
            u = usuarios.save(u);
            return new Long[] { p.getId(), u.getId(), cat.getId(), bodega.getId(), prov.getId() };
        });
    }

    /**
     * Inserta por SQL una orden DESPACHADA de 10 unidades a $ 100 con una sola línea. Se apaga la revisión de
     * llaves foráneas solo durante el INSERT porque la orden apunta a una adjudicación que estas pruebas no necesitan.
     */
    private Long[] sembrarOrden(Long empresa, Long proveedor, Long bodega, Long producto, String consecutivo) {
        return jdbc.execute((ConnectionCallback<Long[]>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                long ordenId;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO orden_compra (empresa_id, adjudicacion_id, "
                        + "proveedor_id, bodega_destino_id, consecutivo, version, subtotal, impuestos, total, lugar_entrega, "
                        + "fecha_entrega_esperada, estado) VALUES (?, 1, ?, ?, ?, 1, 1000, 0, 1000, 'Bodega', CURRENT_DATE, "
                        + "'DESPACHADA')", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, empresa);
                    ps.setLong(2, proveedor);
                    ps.setLong(3, bodega);
                    ps.setString(4, consecutivo);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        ordenId = rs.getLong(1);
                    }
                }
                long lineaId;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO orden_compra_linea (orden_compra_id, "
                        + "producto_id, cantidad, precio_unitario, impuesto_pct, subtotal) VALUES (?, ?, 10, 100, 0, 1000)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, ordenId);
                    ps.setLong(2, producto);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        lineaId = rs.getLong(1);
                    }
                }
                st.execute("SET FOREIGN_KEY_CHECKS=1");
                return new Long[] { ordenId, lineaId };
            }
        });
    }

    private String tokenProveedor(Long empresa, Long usuarioId, Long proveedorId) {
        return "Bearer " + jwtUtil.generar(new UsuarioAutenticado(usuarioId, "p@x.com", "P", Set.of("PROVEEDOR"),
                proveedorId, empresa));
    }

    private String token(Long empresa, Long usuarioId, String... rolesDelToken) {
        return "Bearer " + jwtUtil.generar(new UsuarioAutenticado(usuarioId, "t@x.com", "T", Set.of(rolesDelToken), null,
                empresa));
    }

    // ------------------------------------------------------------------ permisos (spec 022)

    @Autowired private com.proyecto.supply_core.security.service.PermisosService permisosService;

    /**
     * Accesos que se dieron a propósito después de la foto de la 022 ({@code rol:permiso}). Spec 025: el Dueño abre su
     * turno y cobra (V47).
     */
    private static final Set<String> CONCEDIDOS_DESPUES_022 = Set.of("ADMIN_SISTEMA:TURNO_OPERAR",
            "ADMIN_SISTEMA:VENTA_COBRAR", "ADMIN_SISTEMA:VENTA_COTIZAR", "ADMIN_SISTEMA:PEDIDO_INTERNO_GESTIONAR",
            "ADMIN_SISTEMA:SOLICITUD_GESTIONAR", "ADMIN_COMPRAS:SOLICITUD_GESTIONAR", "COMPRADOR:SOLICITUD_GESTIONAR",
            "ADMIN_SISTEMA:SOLICITUD_CANCELAR", "COMPRADOR:SOLICITUD_CANCELAR");

    /** Los 12 roles de siempre. */
    private static final List<String> ROLES = List.of("ADMIN_SISTEMA", "ADMIN_COMPRAS", "SOLICITANTE", "COMPRADOR",
            "APROBADOR", "ALMACENISTA", "ADMINISTRATIVO", "PROVEEDOR", "AUDITOR", "CAJERO", "SUPERVISOR_VENTAS", "VENDEDOR");

    /**
     * Equivalencia de acceso (spec 022): para cada endpoint y cada rol, lo que el rol podía hacer con
     * {@code @RequiereRol} (foto guardada en {@code seguridad/acceso-antes-022.tsv}) es exactamente lo que puede hacer
     * ahora con {@code @RequierePermiso} y los permisos que V43 dejó en la base.
     *
     * @throws Exception si no puede leer la foto
     */
    @Test
    void cadaRolConservaExactamenteSuAccesoConLosPermisos() throws Exception {
        java.util.Map<String, String> antes = new java.util.TreeMap<>();
        try (var in = getClass().getResourceAsStream("/seguridad/acceso-antes-022.tsv")) {
            for (String linea : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                if (!linea.isBlank() && !linea.startsWith("#")) {
                    String[] p = linea.split("\t");
                    antes.put(p[0], p[1].trim());
                }
            }
        }
        java.util.Map<String, String> despues = com.proyecto.supply_core.security.MapaAcceso.endpoints(
                com.proyecto.supply_core.security.annotation.RequierePermiso.class,
                com.proyecto.supply_core.security.annotation.RequierePermiso::value);
        java.util.Map<String, Set<String>> porRol = new java.util.HashMap<>();
        jdbc.query("SELECT r.codigo, p.codigo FROM rol_permiso rp JOIN rol r ON r.id = rp.rol_id JOIN permiso p ON p.id = rp.permiso_id",
                rs -> {
                    porRol.computeIfAbsent(rs.getString(1), k -> new java.util.HashSet<>()).add(rs.getString(2));
                });
        // los endpoints de la foto siguen todos; los nuevos (spec 022 Parte B en adelante) no tienen "antes"
        assertTrue(despues.keySet().containsAll(antes.keySet()), "falta algún endpoint de la foto");
        List<String> diferencias = new java.util.ArrayList<>();
        antes.forEach((endpoint, regla) -> {
            String[] a = regla.split("\\|");
            String[] d = despues.get(endpoint).split("\\|");
            if (a.length != d.length) {
                diferencias.add(endpoint + ": cambió la exigencia de usuario interno");
            }
            Set<String> rolesAntes = a[0].equals("-") ? null : Set.of(a[0].split(","));
            if ((rolesAntes == null) != d[0].equals("-")) {
                diferencias.add(endpoint + ": antes " + a[0] + ", ahora " + d[0]);
                return;
            }
            if (rolesAntes == null) {
                return;
            }
            for (String rol : ROLES) {
                boolean podia = rolesAntes.contains(rol);
                boolean puede = porRol.getOrDefault(rol, Set.of()).contains(d[0]);
                if (!podia && puede && (rol.equals("ADMIN_SISTEMA") || CONCEDIDOS_DESPUES_022.contains(rol + ":" + d[0]))) {
                    continue; // el Dueño tiene todos los permisos (V64, D25); el resto, cambios decididos después de la 022
                }
                if (podia != puede) {
                    diferencias.add(endpoint + " · " + rol + ": antes " + podia + ", ahora " + puede + " (" + d[0] + ")");
                }
            }
        });
        assertEquals(List.of(), diferencias);
        assertEquals(127, jdbc.queryForObject("SELECT COUNT(*) FROM permiso", Integer.class)); // 107 + 3 (V47) + 2 (V51) + 1 (V52) + 2 (V53) + 1 (V55) + 1 (V56) + 2 (V57) + 1 (V65) + 2 (V70) + 2 (V74) + 3 (V78)
        assertEquals(13, jdbc.queryForObject("SELECT COUNT(*) FROM rol WHERE es_plantilla AND empresa_id IS NULL", Integer.class));
    }

    /**
     * Permisos sueltos (spec 022): sumar o quitar un permiso a una persona cambia su acceso, y un permiso cargado con
     * la empresa de otra no le sirve.
     *
     * @throws Exception si falla la petición
     */
    @Test
    void losPermisosSueltosCambianElAccesoSoloDentroDeSuEmpresa() throws Exception {
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long auditoria = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'AUDITORIA_VER'", Long.class);
        Long cajas = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'CAJA_VER'", Long.class);
        try {
            mvc.perform(get("/api/auditoria").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
            // una fila con la empresa de B no le da nada a la persona en A
            jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, TRUE)",
                    usuarioA2, auditoria, empresaB);
            permisosService.limpiar();
            mvc.perform(get("/api/auditoria").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            // sumado en su empresa: ya entra
            jdbc.update("UPDATE usuario_permiso SET empresa_id = ? WHERE usuario_id = ? AND permiso_id = ?", empresaA, usuarioA2,
                    auditoria);
            permisosService.limpiar();
            mvc.perform(get("/api/auditoria").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isOk());
            // quitado a mano: el cajero deja de ver las cajas aunque su rol lo permita
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isOk());
            jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, FALSE)",
                    usuarioA2, cajas, empresaA);
            permisosService.limpiar();
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            // otro cajero de la empresa sigue igual
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO")))
                    .andExpect(status().isOk());
        } finally {
            jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ?", usuarioA2);
            permisosService.limpiar();
        }
    }

    /**
     * Parte B de la spec 022: roles propios, PIN del personal y permisos sueltos, sin cruzar empresas.
     *
     * @throws Exception si falla una petición
     */
    @Test
    void losRolesPropiosElPinYLosPermisosSueltosNoCruzanEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        Long nuevo = null;
        try {
            // las plantillas se ven en las dos empresas, Administrador incluida, y no se cambian
            String plantillas = mvc.perform(get("/api/roles").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.codigo=='ADMINISTRADOR')].plantilla").value(true))
                    .andExpect(jsonPath("$[?(@.codigo=='ADMIN_SISTEMA')].nombre").value("Dueño"))
                    .andReturn().getResponse().getContentAsString();
            long dueno = 0;
            for (var r : lector.readTree(plantillas)) {
                if (r.get("codigo").asText().equals("ADMIN_SISTEMA")) {
                    dueno = r.get("id").asLong();
                }
            }
            mvc.perform(put("/api/roles/" + dueno).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Dueño\",\"permisos\":[\"CAJA_VER\"]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PLANTILLA_SOLO_LECTURA"));

            // A crea un rol propio copiando parte de una plantilla
            String rol = "{\"nombre\":\"Cajero de noche\",\"permisos\":[\"TURNO_OPERAR\",\"CAJA_VER\",\"TURNO_VER\"]}";
            var creado = lector.readTree(mvc.perform(post("/api/roles").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(rol))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.plantilla").value(false))
                    .andReturn().getResponse().getContentAsString());
            long rolId = creado.get("id").asLong();
            String codigo = creado.get("codigo").asText();
            assertTrue(codigo.startsWith("E" + empresaA + "_"), codigo);
            mvc.perform(post("/api/roles").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json).content(rol))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ROL_DUPLICADO"));
            mvc.perform(post("/api/roles").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Portal\",\"permisos\":[\"PORTAL_PROVEEDOR\"]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PERMISO_NO_PERMITIDO"));
            mvc.perform(post("/api/roles").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR"))
                            .contentType(json).content("{\"nombre\":\"Otro\",\"permisos\":[\"CAJA_VER\"]}"))
                    .andExpect(status().isForbidden());

            // B no ve el rol de A, no lo cambia, no lo borra y no se lo puede dar a nadie
            mvc.perform(get("/api/roles").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$[?(@.id==" + rolId + ")]").isEmpty());
            mvc.perform(put("/api/roles/" + rolId).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json).content(rol))
                    .andExpect(status().isNotFound());
            mvc.perform(delete("/api/roles/" + rolId).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                            .content("{\"nombreCompleto\":\"Intruso\",\"correo\":\"intruso@b.com\",\"password\":\"482913\","
                                    + "\"roles\":[\"" + codigo + "\"]}"))
                    .andExpect(status().isBadRequest());

            // A le da el rol a una cajera con PIN de 6 dígitos: entra con el PIN y nada devuelve la clave
            String alta = mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombreCompleto\":\"Cajera Noche\",\"correo\":\"noche@a.com\",\"password\":\"482913\","
                                    + "\"roles\":[\"" + codigo + "\"]}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.tipoCredencial").value("PIN"))
                    .andReturn().getResponse().getContentAsString();
            assertFalse(alta.contains("482913") || alta.toLowerCase().contains("hash"), "la API no devuelve la clave");
            nuevo = lector.readTree(alta).get("id").asLong();
            String login = mvc.perform(post("/api/auth/login").contentType(json)
                            .content("{\"correo\":\"noche@a.com\",\"password\":\"482913\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String cajera = "Bearer " + lector.readTree(login).get("token").asText();
            // el permiso del rol propio sirve; lo que el rol no da, no
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, cajera)).andExpect(status().isOk());
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, cajera)).andExpect(status().isForbidden());
            // el PIN no lo cambia ella
            mvc.perform(put("/api/perfil/password").header(HttpHeaders.AUTHORIZATION, cajera).contentType(json)
                            .content("{\"passwordActual\":\"482913\",\"passwordNueva\":\"OtraClave99\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PIN_ASIGNADO"));
            // el dueño se lo restablece y queda en la auditoría sin el valor
            mvc.perform(put("/api/usuarios/" + nuevo + "/password").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"passwordNueva\":\"771204\"}"))
                    .andExpect(status().isNoContent());
            String detalle = jdbc.queryForObject("SELECT detalle FROM auditoria WHERE empresa_id = ? AND accion = "
                    + "'USUARIO_RESTABLECER_PASSWORD' AND entidad_id = ? ORDER BY id DESC LIMIT 1", String.class, empresaA, nuevo);
            assertTrue(detalle.contains("tipo=PIN") && !detalle.contains("771204"), detalle);
            // a un administrador no se le acepta una clave débil ni un PIN
            mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombreCompleto\":\"Admin débil\",\"correo\":\"debil@a.com\",\"password\":\"Clave1234\","
                                    + "\"roles\":[\"ADMINISTRADOR\"]}"))
                    .andExpect(status().isBadRequest());

            // un rol que alguien tiene no se borra
            mvc.perform(delete("/api/roles/" + rolId).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ROL_EN_USO"));

            // permisos sueltos: se le quita ver cajas y se le suma la auditoría (entra con el PIN nuevo: el
            // restablecimiento cortó sus sesiones)
            String tokenNuevo = "Bearer " + lector.readTree(mvc.perform(post("/api/auth/login").contentType(json)
                            .content("{\"correo\":\"noche@a.com\",\"password\":\"771204\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
            mvc.perform(get("/api/usuarios/" + nuevo + "/permisos").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$[?(@.codigo=='CAJA_VER')].delRol").value(true))
                    .andExpect(jsonPath("$[?(@.codigo=='AUDITORIA_VER')].efectivo").value(false));
            mvc.perform(put("/api/usuarios/" + nuevo + "/permisos").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"ajustes\":[{\"permiso\":\"CAJA_VER\",\"concedido\":false},"
                                    + "{\"permiso\":\"AUDITORIA_VER\",\"concedido\":true}]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.codigo=='CAJA_VER')].ajuste").value("QUITADO"))
                    .andExpect(jsonPath("$[?(@.codigo=='AUDITORIA_VER')].efectivo").value(true));
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, tokenNuevo)).andExpect(status().isForbidden());
            mvc.perform(get("/api/auditoria").header(HttpHeaders.AUTHORIZATION, tokenNuevo)).andExpect(status().isOk());
            // nadie cambia sus propios permisos, y B no ve ni toca los de una persona de A
            mvc.perform(put("/api/usuarios/" + usuarioA + "/permisos").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"ajustes\":[]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTO_PERMISOS"));
            mvc.perform(get("/api/usuarios/" + nuevo + "/permisos").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/usuarios/" + nuevo + "/permisos").header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                            .content("{\"ajustes\":[{\"permiso\":\"USUARIO_GESTIONAR\",\"concedido\":true}]}"))
                    .andExpect(status().isNotFound());
        } finally {
            if (nuevo != null) {
                jdbc.update("DELETE FROM refresh_token WHERE usuario_id = ?", nuevo);
                jdbc.update("DELETE FROM auditoria WHERE usuario_id = ?", nuevo);
                jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ?", nuevo);
                jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", nuevo);
                jdbc.update("DELETE FROM usuario WHERE id = ?", nuevo);
            }
            jdbc.update("DELETE FROM rol_permiso WHERE rol_id IN (SELECT id FROM rol WHERE empresa_id IN (?, ?))", empresaA, empresaB);
            jdbc.update("DELETE FROM rol WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            permisosService.limpiar();
        }
    }

    // ------------------------------------------------------------------ repositorios

    @Test
    void losProveedoresQueSeEligenEnUnaSolicitudSonSoloDeSuEmpresa() throws Exception {
        jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id IN (?, ?)", proveedorA, proveedorB);
        try {
            String duenoA = token(empresaA, usuarioA, "SOLICITANTE");
            String cuerpo = mvc.perform(get("/api/solicitudes/proveedores").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertTrue(cuerpo.contains("\"id\":" + proveedorA));
            assertFalse(cuerpo.contains("\"id\":" + proveedorB + ","));
            // la validación de la solicitud busca el proveedor por id: el de la otra empresa no aparece (404)
            assertTrue(EmpresaContexto.como(empresaA, () -> proveedores.findById(proveedorB)).isEmpty());
            // el recorrido de una solicitud que no es de la empresa no se ve
            mvc.perform(get("/api/solicitudes/999999/recorrido").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
        } finally {
            jdbc.update("UPDATE proveedor SET estado = 'PENDIENTE' WHERE id IN (?, ?)", proveedorA, proveedorB);
        }
    }

    @Autowired private com.proyecto.supply_core.proveedor.repository.AvisoProveedorRepository avisosProveedor;

    @Test
    void losAvisosAlProveedorSoloLosVeSuEmpresa() {
        jdbc.update("INSERT INTO aviso_proveedor (empresa_id, proveedor_id, evento, medio, asunto, mensaje) "
                + "VALUES (?, ?, 'RFQ_CANCELADA', 'SIN_CORREO', 'Solicitud de cotización cancelada', 'Aviso de A')",
                empresaA, proveedorA);
        try {
            assertTrue(EmpresaContexto.como(empresaA, () -> avisosProveedor.findAll()).stream()
                    .anyMatch(x -> "Aviso de A".equals(x.getMensaje())));
            assertTrue(EmpresaContexto.como(empresaB, () -> avisosProveedor.findAll()).stream()
                    .noneMatch(x -> "Aviso de A".equals(x.getMensaje())));
        } finally {
            jdbc.update("DELETE FROM aviso_proveedor WHERE empresa_id = ?", empresaA);
        }
    }

    @Test
    void cadaEmpresaSoloVeSusProductosYNoPuedeLeerPorIdLosDeLaOtra() {
        List<Producto> deA = EmpresaContexto.como(empresaA, () -> productos.findAll());
        List<Producto> deB = EmpresaContexto.como(empresaB, () -> productos.findAll());

        assertEquals(List.of("Cable de la empresa A"), deA.stream().map(Producto::getNombre).toList());
        assertEquals(List.of("Cable de la empresa B"), deB.stream().map(Producto::getNombre).toList());
        assertTrue(EmpresaContexto.como(empresaA, () -> productos.findById(productoB)).isEmpty());
        assertTrue(EmpresaContexto.como(empresaB, () -> productos.findById(productoA)).isEmpty());
        assertEquals(1L, EmpresaContexto.como(empresaA, () -> productos.count()));
    }

    @Test
    void elMismoCodigoNitYCorreoSePuedenUsarEnDosEmpresasPeroNoDosVecesEnUna() {
        // sembrar() ya los repitió entre empresas sin error; dentro de una empresa sí chocan
        assertThrows(DataIntegrityViolationException.class, () -> EmpresaContexto.como(empresaA, () -> {
            Producto repetido = new Producto();
            repetido.setCodigo("P-001");
            repetido.setNombre("Repetido");
            repetido.setCategoria(categorias.findById(categoriaA).orElseThrow());
            repetido.setUnidadMedida(unidades.findAll().get(0));
            return productos.saveAndFlush(repetido);
        }));
    }

    @Test
    void guardarAsignaLaEmpresaDelContextoSinQueElCodigoLaIndique() {
        Long empresaDelProducto = jdbc.queryForObject("SELECT empresa_id FROM producto WHERE id = ?", Long.class, productoB);
        assertEquals(empresaB, empresaDelProducto);
        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM sede WHERE id = (SELECT MIN(id) FROM sede WHERE empresa_id = ?)",
                Long.class, empresaA));
    }

    @Test
    void cadaUsuarioEsDeSuEmpresaYUnCorreoNoSeVeDesdeLaOtra() {
        Usuario deA = EmpresaContexto.como(empresaA, () -> usuarios.findByCorreoIgnoreCase("admin@mismo.com").orElseThrow());
        Usuario deB = EmpresaContexto.como(empresaB, () -> usuarios.findByCorreoIgnoreCase("admin@mismob.com").orElseThrow());
        assertTrue(EmpresaContexto.como(empresaB, () -> usuarios.findByCorreoIgnoreCase("admin@mismo.com")).isEmpty());
        assertTrue(EmpresaContexto.como(empresaA, () -> usuarios.findByCorreoIgnoreCase("admin@mismob.com")).isEmpty());

        assertEquals(usuarioA, deA.getId());
        assertEquals(usuarioB, deB.getId());
        assertEquals(1, EmpresaContexto.como(empresaA, () -> usuarios.findByActivoTrueAndRoles_Codigo("ADMIN_SISTEMA")).size());
        assertTrue(EmpresaContexto.como(empresaA, () -> usuarios.findById(usuarioB)).isEmpty());
    }

    @Test
    void cadaEmpresaLlevaSuPropiaNumeracion() {
        String a1 = EmpresaContexto.como(empresaA, () -> consecutivos.siguiente(ConsecutivoGenerator.SOLICITUD));
        String a2 = EmpresaContexto.como(empresaA, () -> consecutivos.siguiente(ConsecutivoGenerator.SOLICITUD));
        String b1 = EmpresaContexto.como(empresaB, () -> consecutivos.siguiente(ConsecutivoGenerator.SOLICITUD));

        assertNotEquals(a1, a2);
        assertEquals("SOL-000001", b1);
    }

    @Test
    void elSqlNativoDelStockEscribeLaEmpresaDelContexto() {
        EmpresaContexto.como(empresaB, () -> new TransactionTemplate(transacciones)
                .executeWithoutResult(estado -> stock.crearSiNoExiste(productoB, bodegaB)));

        assertEquals(empresaB, jdbc.queryForObject(
                "SELECT empresa_id FROM stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", Long.class,
                productoB, bodegaB));
        assertEquals(0, EmpresaContexto.como(empresaA, () -> stock.buscar(productoB, bodegaB)).size());
    }

    @Test
    void sinEmpresaEnElContextoNoSePuedeAbrirUnaSesion() {
        EmpresaContexto.limpiar();
        assertThrows(RuntimeException.class, () -> productos.count());
    }

    @Test
    void soloElModoRaizVeLasDosEmpresas() {
        long total = EmpresaContexto.sinEmpresa(() -> productos.count());
        assertTrue(total >= 2);
    }

    // ------------------------------------------------------------------ API completa

    @Test
    void laApiListaSoloLosProductosDeLaEmpresaDelToken() throws Exception {
        String interno = "ADMIN_COMPRAS";
        mvc.perform(get("/api/productos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, interno)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido.length()").value(1))
                .andExpect(jsonPath("$.contenido[0].nombre").value("Cable de la empresa A"));
        mvc.perform(get("/api/productos").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, interno)))
                .andExpect(jsonPath("$.contenido[0].nombre").value("Cable de la empresa B"));
    }

    /** Spec 043 (D26): el consecutivo del código generado es por empresa; las dos pueden tener ELE-0001 a la vez. */
    @Test
    void elCodigoGeneradoSinCodigoLlevaSuConsecutivoPorEmpresa() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String comprasB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        String sinCodigo = "{\"nombre\":\"Sin codigo\",\"categoriaId\":%d,\"unidadMedidaId\":%d,\"stockMinimo\":0}";
        try {
            // la categoría "Eléctricos" da el prefijo ELE; en cada empresa el primero es 0001
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json)
                            .content(sinCodigo.formatted(categoriaA, unidad)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.codigo").value("ELE-0001"));
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, comprasB).contentType(json)
                            .content(sinCodigo.formatted(categoriaB, unidad)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.codigo").value("ELE-0001"));
            // el segundo de A sigue la cuenta de A, sin contar el de B
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json)
                            .content(sinCodigo.formatted(categoriaA, unidad)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.codigo").value("ELE-0002"));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE empresa_id = ? AND codigo LIKE 'ELE-%'",
                    Integer.class, empresaA));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE empresa_id = ? AND codigo LIKE 'ELE-%'",
                    Integer.class, empresaB));
        } finally {
            jdbc.update("DELETE FROM producto WHERE codigo LIKE 'ELE-%'");
        }
    }

    /**
     * Spec 044: el conteo de productos activos por categoría es solo de la empresa de la sesión, y la regla de
     * desactivar cuenta solo sus productos; la categoría de otra empresa responde 404.
     */
    @Test
    void elConteoDeProductosPorCategoriaEsDeLaEmpresaYDesactivarRespetaLaRegla() throws Exception {
        EmpresaContexto.como(empresaB, () -> {
            for (int i = 1; i <= 3; i++) {
                Producto p = new Producto();
                p.setCodigo("CNT-" + i);
                p.setNombre("Conteo " + i);
                p.setCategoria(categorias.findById(categoriaB).orElseThrow());
                p.setUnidadMedida(unidades.findAll().get(0));
                p.setActivo(i != 3); // el tercero inactivo no cuenta
                productos.save(p);
            }
            return null;
        });
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String comprasB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        try {
            // A solo cuenta su producto; B cuenta el suyo más dos activos
            mvc.perform(get("/api/categorias").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + categoriaA + ")].productosActivos").value(org.hamcrest.Matchers.contains(1)))
                    .andExpect(jsonPath("$[?(@.id == " + categoriaB + ")]").isEmpty());
            mvc.perform(get("/api/categorias").header(HttpHeaders.AUTHORIZATION, comprasB))
                    .andExpect(jsonPath("$[?(@.id == " + categoriaB + ")].productosActivos").value(org.hamcrest.Matchers.contains(3)))
                    .andExpect(jsonPath("$[?(@.id == " + categoriaA + ")]").isEmpty());
            // la categoría de B no existe para A
            mvc.perform(get("/api/categorias/" + categoriaB).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            mvc.perform(patch("/api/categorias/" + categoriaB + "/desactivar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            // con productos activos no se desactiva, y el mensaje dice cuántos son
            mvc.perform(patch("/api/categorias/" + categoriaB + "/desactivar").header(HttpHeaders.AUTHORIZATION, comprasB))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_CON_PRODUCTOS"))
                    .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("3 productos activos")));
            // sin productos activos sí se puede
            jdbc.update("UPDATE producto SET activo = 0 WHERE categoria_producto_id = ?", categoriaB);
            mvc.perform(patch("/api/categorias/" + categoriaB + "/desactivar").header(HttpHeaders.AUTHORIZATION, comprasB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        } finally {
            jdbc.update("UPDATE categoria_producto SET activo = 1 WHERE id = ?", categoriaB);
            jdbc.update("UPDATE producto SET activo = 1 WHERE id = ?", productoB);
            jdbc.update("DELETE FROM producto WHERE codigo LIKE 'CNT-%'");
        }
    }

    /** Spec 043: el texto busca también por código de barras, solo dentro de la empresa, y el tamaño de página tiene tope. */
    @Test
    void laBusquedaPorCodigoDeBarrasEsDeLaEmpresaYLaPaginaTieneTope() throws Exception {
        jdbc.update("UPDATE producto SET codigo_barras = '7700043001' WHERE id = ?", productoB);
        try {
            mvc.perform(get("/api/productos?texto=700043").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(1))
                    .andExpect(jsonPath("$.contenido[0].id").value(productoB));
            mvc.perform(get("/api/productos?texto=700043").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(0));
        } finally {
            jdbc.update("UPDATE producto SET codigo_barras = NULL WHERE id = ?", productoB);
        }
        mvc.perform(get("/api/productos?size=1000").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tamano").value(100));
    }

    @Test
    void laApiRespondeNoEncontradoAlPedirPorIdUnDatoDeOtraEmpresa() throws Exception {
        mvc.perform(get("/api/productos/" + productoB)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/usuarios/" + usuarioB)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/usuarios/" + usuarioA)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                .andExpect(status().isOk());
    }

    @Test
    void lasExportacionesSoloLlevanDatosDeLaEmpresaDelTokenYQuedanAuditadas() throws Exception {
        String compradorA = token(empresaA, usuarioA, "COMPRADOR");
        mvc.perform(get("/api/exportaciones/ordenes/" + ordenB + "?formato=pdf").header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/exportaciones/ordenes/" + ordenB + "/correo?formato=pdf")
                        .header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isNotFound());

        byte[] pdf = mvc.perform(get("/api/exportaciones/ordenes/" + ordenA + "?formato=pdf")
                        .header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String texto = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
            assertTrue(texto.contains("OC-FUGA-A"));
            assertTrue(texto.contains("NIT del proveedor"), texto);
            assertFalse(texto.contains("Empresa B"));
        }

        byte[] xlsx = mvc.perform(get("/api/exportaciones/inventario/stock?formato=xlsx")
                        .header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook libro = new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                new java.io.ByteArrayInputStream(xlsx))) {
            for (org.apache.poi.ss.usermodel.Row fila : libro.getSheetAt(0)) {
                for (org.apache.poi.ss.usermodel.Cell celda : fila) {
                    assertFalse(celda.toString().contains("empresa B"), celda.toString());
                }
            }
        }
        mvc.perform(get("/api/exportaciones/inventario/kardex?formato=xlsx&productoId=" + productoB)
                        .header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isOk());

        Integer auditadasA = jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE accion = 'EXPORTAR_ARCHIVO'"
                + " AND empresa_id = ? AND entidad_id = ?", Integer.class, empresaA, ordenA);
        Integer auditadasB = jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE accion = 'EXPORTAR_ARCHIVO'"
                + " AND empresa_id = ?", Integer.class, empresaB);
        assertEquals(1, auditadasA);
        assertEquals(0, auditadasB);
    }

    @Test
    void elAdminDeUnaEmpresaSoloListaSusUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido.length()").value(2))
                .andExpect(jsonPath("$.contenido[?(@.id == " + usuarioB + ")]").isEmpty());
    }

    @Test
    void elLoginEncuentraLaEmpresaPorElCorreoYNuncaEntraAOtra() throws Exception {
        String cuerpoA = "{\"correo\":\"admin@mismo.com\",\"password\":\"" + CLAVE + "\"}";
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(cuerpoA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.id").value(usuarioA.intValue()));

        String cuerpoB = "{\"correo\":\"admin@mismob.com\",\"password\":\"" + CLAVE + "\"}";
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(cuerpoB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.id").value(usuarioB.intValue()));

        String claveMala = "{\"correo\":\"admin@mismo.com\",\"password\":\"ClaveQueNoEs2026\"}";
        String correoInexistente = "{\"correo\":\"no-existe@mismo.com\",\"password\":\"" + CLAVE + "\"}";
        // correo inexistente y clave mala: el mismo 401 y el mismo mensaje (no revela si el correo existe)
        String cuerpoMalo = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(claveMala))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("Credenciales inválidas")).andReturn().getResponse().getContentAsString();
        String cuerpoInexistente = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(correoInexistente))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("Credenciales inválidas")).andReturn().getResponse().getContentAsString();
        assertEquals(new com.fasterxml.jackson.databind.ObjectMapper().readTree(cuerpoMalo).get("mensaje"),
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(cuerpoInexistente).get("mensaje"));

        // la clave de A con el correo de B no entra a ninguna: cada correo pertenece a una sola empresa
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"admin@mismob.com\",\"password\":\"ClaveQueNoEs2026\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unCorreoNoSePuedeRepetirEntreEmpresasNiAlCrearNiAlEditarNiAlDarDeAltaUnaEmpresa() throws Exception {
        String ct = MediaType.APPLICATION_JSON_VALUE;
        String adminB = token(empresaB, usuarioB, "ADMIN_SISTEMA");

        // crear en B un usuario con el correo de un usuario de A: rechazado, sin decir de qué empresa es
        mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, adminB).contentType(ct)
                        .content("{\"nombreCompleto\":\"Intruso\",\"correo\":\"Admin@Mismo.com\",\"password\":\"" + CLAVE
                                + "\",\"roles\":[\"COMPRADOR\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles[?(@ == 'correo: ya está registrado por otro usuario')]").isNotEmpty());
        // editar a un usuario de B para ponerle el correo de A: también
        mvc.perform(put("/api/usuarios/" + usuarioB).header(HttpHeaders.AUTHORIZATION, adminB).contentType(ct)
                        .content("{\"nombreCompleto\":\"Admin B\",\"correo\":\"admin@mismo.com\",\"roles\":[\"ADMIN_SISTEMA\"]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CORREO_DUPLICADO"))
                .andExpect(jsonPath("$.mensaje").value("Ese correo ya está registrado"));
        // y la base lo respalda aunque alguien se salte al servicio
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () -> jdbc.update(
                "INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password) VALUES (?, 'X', ?, ?, 'x')",
                empresaB, "otro@mismo.com", "admin@mismo.com"));
        // un correo de B sigue libre para B mismo (editar sin cambiar el correo no choca consigo)
        mvc.perform(put("/api/usuarios/" + usuarioB).header(HttpHeaders.AUTHORIZATION, adminB).contentType(ct)
                        .content("{\"nombreCompleto\":\"Admin B\",\"correo\":\"admin@mismob.com\",\"roles\":[\"ADMIN_SISTEMA\"]}"))
                .andExpect(status().isOk());

        // dar de alta una empresa con el correo de un administrador existente: rechazado antes de crear nada
        Integer empresasAntes = jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class);
        String correoDueno = "dueno-correo-unico@plataforma.test";
        try {
            String plataforma = entrarALaPlataforma(correoDueno);
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(alta("{\"razonSocial\":\"Repetida\",\"nit\":\"901999000-1\",\"adminNombre\":\"X\","
                                    + "\"adminCorreo\":\"ADMIN@mismo.com\",\"adminPassword\":\"ClaveDeC2026\"}")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CORREO_DUPLICADO"));
            assertEquals(empresasAntes, jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class));
        } finally {
            borrarDuenoDePrueba(correoDueno);
        }
    }

    @Test
    void elTokenDeRefrescoDevuelveSesionDeLaMismaEmpresa() throws Exception {
        String cuerpo = "{\"correo\":\"admin@mismob.com\",\"password\":\"" + CLAVE + "\"}";
        String respuesta = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andReturn().getResponse().getContentAsString();
        String refresh = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta).get("refreshToken").asText();

        String renovada = mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String jwt = new com.fasterxml.jackson.databind.ObjectMapper().readTree(renovada).get("token").asText();

        assertEquals(empresaB, jwtUtil.validar(jwt).empresaId());
    }

    @Test
    void elRegistroPublicoDeProveedoresCaeEnLaEmpresaDeLaRutaYNoVeCategoriasAjenas() throws Exception {
        long antesA = EmpresaContexto.como(empresaA, () -> proveedores.count());
        long antesB = EmpresaContexto.como(empresaB, () -> proveedores.count());

        String conCategoriaDeB = "{\"razonSocial\":\"Nuevo SAS\",\"nit\":\"810000111-2\",\"telefono\":\"+57 300 123 4567\","
                + "\"categoriaIds\":[" + categoriaB + "],\"nombreContacto\":\"Laura\",\"correo\":\"reg@b.com\","
                + "\"password\":\"Clave1234\"}";
        mvc.perform(post("/api/portal/registro/empresa-b").contentType(MediaType.APPLICATION_JSON).content(conCategoriaDeB))
                .andExpect(status().isCreated());

        assertEquals(antesB + 1, EmpresaContexto.como(empresaB, () -> proveedores.count()));
        assertEquals(antesA, EmpresaContexto.como(empresaA, () -> proveedores.count()));

        // la categoría de la empresa A no existe para la B
        String conCategoriaDeA = conCategoriaDeB.replace("[" + categoriaB + "]", "[" + categoriaA + "]")
                .replace("810000111-2", "810000222-3").replace("reg@b.com", "otro@b.com");
        mvc.perform(post("/api/portal/registro/empresa-b").contentType(MediaType.APPLICATION_JSON).content(conCategoriaDeA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void laAuditoriaDeUnaEmpresaNoApareceEnLaOtra() throws Exception {
        // los inicios de sesión de las pruebas anteriores se auditaron en su empresa
        String sinFiltro = mvc.perform(get("/api/auditoria?size=100")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(sinFiltro.contains("\"usuarioId\":" + usuarioB + ","), "la auditoría de A no debe incluir al usuario de B");
    }

    // ------------------------------------------------------------------ recepción (paso 17)

    private String recibir(Long orden, String token, String lineas) throws Exception {
        return mvc.perform(post("/api/ordenes/" + orden + "/recepciones").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lineas\":[" + lineas + "]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void laRecepcionDeExtremoAExtremoSumaStockEvaluaYQuedaEnSuEmpresa() throws Exception {
        String almacen = token(empresaA, usuarioA, "ALMACENISTA");
        String compras = token(empresaA, usuarioA, "COMPRADOR");
        String cierra = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        java.math.BigDecimal stockInicial = stockDe(productoA, bodegaA);

        // 1) llegan 8, 3 dañadas: entran 5 y faltan 5
        recibir(ordenA, almacen, "{\"ordenLineaId\":" + lineaOrdenA + ",\"cantidadRecibida\":8,\"cantidadRechazada\":3,"
                + "\"motivoRechazo\":\"DANADO\",\"observacionCalidad\":\"Caja mojada\"}");
        assertEquals("RECIBIDA_PARCIAL", jdbc.queryForObject("SELECT estado FROM orden_compra WHERE id = ?", String.class, ordenA));
        assertEquals(0, stockInicial.add(new java.math.BigDecimal("5")).compareTo(stockDe(productoA, bodegaA)));

        // 2) llegan 7 buenas: entran 5 (completa el pedido) y 2 quedan de excedente en revisión
        String segunda = recibir(ordenA, almacen, "{\"ordenLineaId\":" + lineaOrdenA + ",\"cantidadRecibida\":7}");
        assertEquals("RECIBIDA_TOTAL", jdbc.queryForObject("SELECT estado FROM orden_compra WHERE id = ?", String.class, ordenA));
        Long lineaExcedente = new com.fasterxml.jackson.databind.ObjectMapper().readTree(segunda).get("lineas").get(0).get("id").asLong();

        // 3) con excedente sin resolver no se cierra
        mvc.perform(post("/api/ordenes/" + ordenA + "/recepciones/cerrar").header(HttpHeaders.AUTHORIZATION, cierra)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EXCEDENTE_SIN_RESOLVER"));

        // 4) compras devuelve el excedente: el stock no cambia
        mvc.perform(post("/api/recepciones/lineas/" + lineaExcedente + "/resolver-exceso")
                        .header(HttpHeaders.AUTHORIZATION, compras).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"DEVOLVER\",\"motivo\":\"No lo necesitamos\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EXCEDENTE_DEVUELTO"));

        // 5) cierre: la orden queda CERRADA y el proveedor evaluado
        mvc.perform(post("/api/ordenes/" + ordenA + "/recepciones/cerrar").header(HttpHeaders.AUTHORIZATION, cierra)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoOrden").value("CERRADA"));

        assertEquals(0, stockInicial.add(new java.math.BigDecimal("10")).compareTo(stockDe(productoA, bodegaA)));
        assertEquals(0, new java.math.BigDecimal("100").compareTo(jdbc.queryForObject(
                "SELECT costo_referencia FROM producto WHERE id = ?", java.math.BigDecimal.class, productoA)));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE tipo = 'ENTRADA_COMPRA' "
                + "AND referencia_tipo = 'RECEPCION' AND empresa_id = ? AND referencia_id IN "
                + "(SELECT id FROM recepcion WHERE orden_compra_id = ?)", Integer.class, empresaA, ordenA));
        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM evaluacion_proveedor WHERE orden_compra_id = ?",
                Long.class, ordenA));
        assertTrue(jdbc.queryForObject("SELECT score_actual FROM proveedor WHERE id = ?", java.math.BigDecimal.class,
                proveedorA).signum() > 0);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM recepcion WHERE orden_compra_id = ? AND empresa_id = ?",
                Integer.class, ordenA, empresaA));
    }

    @Test
    void unaEmpresaNoPuedeRecibirConsultarNiCerrarLasOrdenesDeOtra() throws Exception {
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        String comprasA = token(empresaA, usuarioA, "COMPRADOR", "ADMIN_COMPRAS");

        // la empresa B recibe 12 de 10: queda un excedente que solo B puede resolver
        String respuesta = recibir(ordenB, token(empresaB, usuarioB, "ALMACENISTA"),
                "{\"ordenLineaId\":" + lineaOrdenB + ",\"cantidadRecibida\":12}");
        com.fasterxml.jackson.databind.JsonNode recepcionB = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta);
        long recepcionBId = recepcionB.get("id").asLong();
        long lineaBId = recepcionB.get("lineas").get(0).get("id").asLong();

        // la empresa A no ve nada de eso
        mvc.perform(post("/api/ordenes/" + ordenB + "/recepciones").header(HttpHeaders.AUTHORIZATION, almacenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"ordenLineaId\":" + lineaOrdenB + ",\"cantidadRecibida\":1}]}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/ordenes/" + ordenB + "/recepciones").header(HttpHeaders.AUTHORIZATION, comprasA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/recepciones/" + recepcionBId).header(HttpHeaders.AUTHORIZATION, comprasA))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/ordenes/" + ordenB + "/recepciones/cerrar").header(HttpHeaders.AUTHORIZATION, comprasA)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/recepciones/lineas/" + lineaBId + "/resolver-exceso")
                        .header(HttpHeaders.AUTHORIZATION, comprasA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\",\"motivo\":\"Intento de otra empresa\"}"))
                .andExpect(status().isNotFound());

        // el excedente de B sigue intacto y B sí puede resolverlo
        assertEquals("EN_REVISION", jdbc.queryForObject("SELECT estado FROM recepcion_linea WHERE id = ?", String.class, lineaBId));
        mvc.perform(get("/api/recepciones/" + recepcionBId)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/recepciones/lineas/" + lineaBId + "/resolver-exceso")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\",\"motivo\":\"Nos sirve para la obra\"}"))
                .andExpect(status().isOk());

        // todo lo de la orden B quedó en la empresa B
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM recepcion WHERE orden_compra_id = ? AND empresa_id <> ?",
                Integer.class, ordenB, empresaB));
    }

    @Test
    void elProveedorSoloVeLasRecepcionesDeSuEmpresaYDeSusOrdenes() throws Exception {
        // un proveedor de la empresa A pidiendo una orden de la B no la encuentra
        mvc.perform(get("/api/portal/ordenes/" + ordenB + "/recepciones")
                        .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaA, usuarioA, proveedorA)))
                .andExpect(status().isNotFound());
        // y el proveedor de la B sí ve las suyas
        mvc.perform(get("/api/portal/ordenes/" + ordenB + "/recepciones")
                        .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaB, usuarioB, proveedorB)))
                .andExpect(status().isOk());
        // un proveedor de otra empresa con el mismo id de proveedor no ve la orden ajena
        mvc.perform(get("/api/portal/ordenes/" + ordenB + "/recepciones")
                        .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaB, usuarioB, proveedorA)))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ factura y pago final (paso 17-bis)

    private java.math.BigDecimal stockDe(Long producto, Long bodega) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega WHERE producto_id = ? "
                + "AND bodega_id = ?", java.math.BigDecimal.class, producto, bodega);
    }

    private String hoy() {
        return java.time.LocalDate.now().toString();
    }

    private String pagar(Long orden, String token, String tipo, String valor) throws Exception {
        return mvc.perform(post("/api/ordenes/" + orden + "/pagos").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"" + tipo + "\",\"valor\":" + valor
                                + ",\"fechaPago\":\"" + hoy() + "\",\"referencia\":\"T-1\"}"))
                .andReturn().getResponse().getContentAsString();
    }

    private org.springframework.test.web.servlet.ResultActions facturar(Long orden, String token, String numero, String total)
            throws Exception {
        return mvc.perform(post("/api/ordenes/" + orden + "/facturas").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"" + numero + "\",\"fechaFactura\":\"" + hoy() + "\",\"subtotal\":" + total
                        + ",\"impuestos\":0,\"total\":" + total + "}"));
    }

    @Test
    void elAnticipoTieneTopeYElPagoFinalSeHaceContraFacturaQueCuadra() throws Exception {
        String almacen = token(empresaA, usuarioA, "ALMACENISTA");
        String administrativo = token(empresaA, usuarioA, "ADMINISTRATIVO");
        recibir(ordenFacturaA, almacen, "{\"ordenLineaId\":" + lineaFacturaA + ",\"cantidadRecibida\":10}");

        // anticipo: tope del 50 % de $ 1.000
        mvc.perform(post("/api/ordenes/" + ordenFacturaA + "/pagos").header(HttpHeaders.AUTHORIZATION, administrativo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"ANTICIPO\",\"valor\":500.01,\"fechaPago\":\""
                                + hoy() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ANTICIPO_EXCEDE_TOPE"));
        assertTrue(pagar(ordenFacturaA, administrativo, "ANTICIPO", "500.00").contains("\"tipo\":\"ANTICIPO\""));

        // el pago final exige factura
        mvc.perform(post("/api/ordenes/" + ordenFacturaA + "/pagos").header(HttpHeaders.AUTHORIZATION, administrativo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"PAGO_FINAL\",\"valor\":100,\"fechaPago\":\"" + hoy() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FACTURA_REQUERIDA"));

        // la factura cuadra con lo recibido (10 x $ 100) y no se puede registrar otra vigente
        facturar(ordenFacturaA, administrativo, "FE-OK-1", "1000.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CUADRADA"))
                .andExpect(jsonPath("$.esperadoTotal").value(1000.0));
        facturar(ordenFacturaA, administrativo, "FE-OK-2", "1000.00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FACTURA_EXISTENTE"));

        // pago final: descuenta el anticipo (saldo 500)
        mvc.perform(post("/api/ordenes/" + ordenFacturaA + "/pagos").header(HttpHeaders.AUTHORIZATION, administrativo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"PAGO_FINAL\",\"valor\":500.01,\"fechaPago\":\"" + hoy() + "\"}"))
                .andExpect(status().isConflict());
        assertTrue(pagar(ordenFacturaA, administrativo, "PAGO_FINAL", "500.00").contains("\"tipo\":\"PAGO_FINAL\""));

        // con un pago final registrado la factura ya no se anula
        Long facturaId = jdbc.queryForObject("SELECT id FROM factura_proveedor WHERE orden_compra_id = ?", Long.class, ordenFacturaA);
        mvc.perform(post("/api/facturas/" + facturaId + "/anular").header(HttpHeaders.AUTHORIZATION, administrativo)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Intento de anular\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FACTURA_CON_PAGO"));

        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM factura_proveedor WHERE id = ?", Long.class, facturaId));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM pago WHERE orden_compra_id = ? AND empresa_id = ?",
                Integer.class, ordenFacturaA, empresaA));
        assertEquals("PAGO_FINAL", jdbc.queryForObject("SELECT tipo FROM pago WHERE orden_compra_id = ? ORDER BY id DESC LIMIT 1",
                String.class, ordenFacturaA));
    }

    @Test
    void unaFacturaQueNoCuadraEsperaALaAprobacionDeComprasYNoSeAutoaprueba() throws Exception {
        String almacen = token(empresaA, usuarioA, "ALMACENISTA");
        String administrativo = token(empresaA, usuarioA, "ADMINISTRATIVO");
        String compras = token(empresaA, usuarioA2, "ADMIN_COMPRAS");
        recibir(ordenRevisionA, almacen, "{\"ordenLineaId\":" + lineaRevisionA + ",\"cantidadRecibida\":10}");

        // facturó $ 1.300 y lo recibido vale $ 1.000: queda en revisión
        facturar(ordenRevisionA, administrativo, "FE-REV-1", "1300.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.diferencia").value(300.0));
        Long facturaId = jdbc.queryForObject("SELECT id FROM factura_proveedor WHERE orden_compra_id = ?", Long.class, ordenRevisionA);

        mvc.perform(post("/api/ordenes/" + ordenRevisionA + "/pagos").header(HttpHeaders.AUTHORIZATION, administrativo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"PAGO_FINAL\",\"valor\":100,\"fechaPago\":\"" + hoy() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FACTURA_EN_REVISION"));

        // quien la registró no la aprueba; otra persona de compras sí
        mvc.perform(post("/api/facturas/" + facturaId + "/aprobar")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Me autorizo yo mismo\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/facturas/" + facturaId + "/aprobar").header(HttpHeaders.AUTHORIZATION, compras)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"El flete estaba pactado por correo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"));

        // aprobada, ya se puede pagar
        assertTrue(pagar(ordenRevisionA, administrativo, "PAGO_FINAL", "1000.00").contains("\"tipo\":\"PAGO_FINAL\""));
    }

    @Test
    void unaEmpresaNoPuedeFacturarPagarNiAprobarLoDeOtra() throws Exception {
        String administrativoB = token(empresaB, usuarioB, "ADMINISTRATIVO");
        recibir(ordenFacturaB, token(empresaB, usuarioB, "ALMACENISTA"),
                "{\"ordenLineaId\":" + lineaFacturaB + ",\"cantidadRecibida\":10}");
        facturar(ordenFacturaB, administrativoB, "FE-B-1", "1300.00").andExpect(status().isCreated());
        Long facturaB = jdbc.queryForObject("SELECT id FROM factura_proveedor WHERE orden_compra_id = ?", Long.class, ordenFacturaB);

        String administrativoA = token(empresaA, usuarioA, "ADMINISTRATIVO");
        String comprasA = token(empresaA, usuarioA2, "ADMIN_COMPRAS");
        facturar(ordenFacturaB, administrativoA, "FE-A-X", "1000.00").andExpect(status().isNotFound());
        mvc.perform(get("/api/ordenes/" + ordenFacturaB + "/facturas").header(HttpHeaders.AUTHORIZATION, administrativoA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/facturas/" + facturaB).header(HttpHeaders.AUTHORIZATION, administrativoA))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/facturas/" + facturaB + "/aprobar").header(HttpHeaders.AUTHORIZATION, comprasA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Intento de otra empresa\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/facturas/" + facturaB + "/anular").header(HttpHeaders.AUTHORIZATION, administrativoA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Intento de otra empresa\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/facturas/" + facturaB + "/recruzar").header(HttpHeaders.AUTHORIZATION, administrativoA))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/ordenes/" + ordenFacturaB + "/pagos").header(HttpHeaders.AUTHORIZATION, administrativoA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodo\":\"TRANSFERENCIA\",\"tipo\":\"PAGO_FINAL\",\"valor\":100,\"fechaPago\":\"" + hoy() + "\"}"))
                .andExpect(status().isNotFound());

        // el listado de A no incluye la factura de B, y la factura de B sigue intacta
        String listadoA = mvc.perform(get("/api/facturas?size=100").header(HttpHeaders.AUTHORIZATION, administrativoA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(listadoA.contains("FE-B-1"), "el listado de A no debe incluir facturas de B");
        assertEquals("EN_REVISION", jdbc.queryForObject("SELECT estado FROM factura_proveedor WHERE id = ?", String.class, facturaB));

        // el proveedor de A no ve las facturas de una orden de B
        mvc.perform(get("/api/portal/ordenes/" + ordenFacturaB + "/facturas")
                        .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaA, usuarioA, proveedorA)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/portal/ordenes/" + ordenFacturaB + "/facturas")
                        .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaB, usuarioB, proveedorB)))
                .andExpect(status().isOk());
    }

    @Test
    void lasVariantesYSusAtributosSonDeSuEmpresaYElProductoGeneralNoSeMueve() throws Exception {
        // Spec 028: se crea en B (en A hay pruebas que cuentan los productos); A no ve ni cambia nada de B
        String comprasB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoB);
        mvc.perform(post("/api/productos/con-variantes").header(HttpHeaders.AUTHORIZATION, comprasB)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"VAR-FUGA","nombre":"Cable con variantes","categoriaId":%d,"unidadMedidaId":%d,
                                 "atributos":[{"nombre":"Color","valores":["Rojo","Azul"]}],
                                 "variantes":[{"valores":{"Color":"Rojo"},"codigo":"VAR-FUGA-R","codigoBarras":"77028001","stockMinimo":1},
                                              {"valores":{"Color":"Azul"},"codigo":"VAR-FUGA-A","stockMinimo":1}]}"""
                                .formatted(categoriaB, unidad)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variantes.length()").value(2))
                .andExpect(jsonPath("$.variantes[0].nombre").value("Cable con variantes · Rojo"));
        Long general = jdbc.queryForObject("SELECT id FROM producto WHERE codigo = 'VAR-FUGA'", Long.class);
        Long rojo = jdbc.queryForObject("SELECT id FROM producto WHERE codigo = 'VAR-FUGA-R'", Long.class);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE empresa_id = ? AND agrupador_id = ?",
                Integer.class, empresaB, general));
        assertTrue(jdbc.queryForObject("SELECT atributos FROM producto WHERE id = ?", String.class, general)
                .contains("Rojo"));

        // A no ve el general, sus variantes ni sus atributos, y no los puede cambiar
        mvc.perform(get("/api/productos/" + general + "/variantes").header(HttpHeaders.AUTHORIZATION, comprasA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/productos/" + rojo).header(HttpHeaders.AUTHORIZATION, comprasA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/productos").param("texto", "VAR-FUGA").header(HttpHeaders.AUTHORIZATION, comprasA))
                .andExpect(jsonPath("$.contenido.length()").value(0));
        mvc.perform(put("/api/productos/" + general + "/variantes").header(HttpHeaders.AUTHORIZATION, comprasA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atributos\":[{\"nombre\":\"Color\",\"valores\":[\"Rojo\"]}],\"variantes\":[]}"))
                .andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject("SELECT activo FROM producto WHERE codigo = 'VAR-FUGA-A'", Integer.class));

        // en B: los selectores no traen el general, y el general no se mueve; la variante sí
        mvc.perform(get("/api/productos").param("texto", "VAR-FUGA").param("agrupadores", "false")
                        .header(HttpHeaders.AUTHORIZATION, comprasB))
                .andExpect(jsonPath("$.contenido.length()").value(2));
        String bodegueroB = token(empresaB, usuarioB, "ALMACENISTA");
        String ajuste = "{\"productoId\":%d,\"tipo\":\"AJUSTE_POSITIVO\",\"bodegaDestinoId\":%d,\"cantidad\":5,"
                + "\"motivo\":\"Conteo inicial\"}";
        mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, bodegueroB)
                        .contentType(MediaType.APPLICATION_JSON).content(ajuste.formatted(general, bodegaB)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRODUCTO_AGRUPADOR"));
        mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, bodegueroB)
                        .contentType(MediaType.APPLICATION_JSON).content(ajuste.formatted(rojo, bodegaB)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/productos/" + general + "/variantes").header(HttpHeaders.AUTHORIZATION, comprasB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupador.stockTotal").value(5.0))
                .andExpect(jsonPath("$.variantes[?(@.codigo == 'VAR-FUGA-A')].stockTotal").value(0.0))
                .andExpect(jsonPath("$.variantes[?(@.codigo == 'VAR-FUGA-R')].stockTotal").value(5.0));
    }

    @Test
    void laSedeConEnlaceDeMapaEsDeSuEmpresa() throws Exception {
        // Spec 020: la ubicación de la sede es un enlace de Google Maps (columna enlace_mapa de la V41).
        // Spec 060: la empresa ya no crea sedes (POST /api/sedes se quitó); se edita la "Sede principal" que trae.
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String adminB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String listaA = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sedes")
                        .header(HttpHeaders.AUTHORIZATION, adminA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(listaA).get(0).get("id").asLong();
        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM sede WHERE id = ?", Long.class, id));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/sedes/" + id)
                        .header(HttpHeaders.AUTHORIZATION, adminA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Sede con mapa\",\"enlaceMapa\":\"https://maps.app.goo.gl/AbC123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enlaceMapa").value("https://maps.app.goo.gl/AbC123"));
        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM sede WHERE id = ?", Long.class, id));
        assertEquals("https://maps.app.goo.gl/AbC123",
                jdbc.queryForObject("SELECT enlace_mapa FROM sede WHERE id = ?", String.class, id));


        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sedes")
                        .header(HttpHeaders.AUTHORIZATION, adminB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nombre == 'Sede con mapa')]").isEmpty());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sedes/" + id)
                        .header(HttpHeaders.AUTHORIZATION, adminB))
                .andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/sedes/" + id)
                        .header(HttpHeaders.AUTHORIZATION, adminB).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Robada\",\"enlaceMapa\":\"https://maps.app.goo.gl/Otro\"}"))
                .andExpect(status().isNotFound());
        assertEquals("Sede con mapa", jdbc.queryForObject("SELECT nombre FROM sede WHERE id = ?", String.class, id));
    }

    @Test
    void laConfiguracionDeAnticipoYToleranciaEsDeCadaEmpresa() throws Exception {
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/empresa")
                        .header(HttpHeaders.AUTHORIZATION, adminA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreComercial\":\"Empresa Demo\",\"monedaBase\":\"COP\","
                                + "\"topeAnticipoPct\":30,\"toleranciaFacturaPct\":2.5,\"toleranciaFacturaMonto\":1500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topeAnticipoPct").value(30.0))
                .andExpect(jsonPath("$.toleranciaFacturaPct").value(2.5));

        assertEquals(0, new java.math.BigDecimal("30").compareTo(jdbc.queryForObject(
                "SELECT tope_anticipo_pct FROM empresa WHERE id = ?", java.math.BigDecimal.class, empresaA)));
        assertEquals(0, new java.math.BigDecimal("50").compareTo(jdbc.queryForObject(
                "SELECT tope_anticipo_pct FROM empresa WHERE id = ?", java.math.BigDecimal.class, empresaB)));
        assertEquals(0, new java.math.BigDecimal("1").compareTo(jdbc.queryForObject(
                "SELECT tolerancia_factura_pct FROM empresa WHERE id = ?", java.math.BigDecimal.class, empresaB)));

        // devolver la configuración de A para no afectar otras pruebas
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/empresa")
                        .header(HttpHeaders.AUTHORIZATION, adminA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreComercial\":\"Empresa Demo\",\"monedaBase\":\"COP\","
                                + "\"topeAnticipoPct\":50,\"toleranciaFacturaPct\":1,\"toleranciaFacturaMonto\":0}"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ reportes

    @Test
    void elGastoSumaSoloLasOrdenesDeLaEmpresaDelToken() throws Exception {
        // A tiene 3 órdenes de $ 1.000 y B tiene 2: la base agrupa y suma, y cada una ve solo lo suyo
        mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes").value(3))
                .andExpect(jsonPath("$.subtotal").value(3000.0))
                .andExpect(jsonPath("$.porProveedor.length()").value(1))
                .andExpect(jsonPath("$.porProveedor[0].id").value(proveedorA))
                .andExpect(jsonPath("$.porCategoria[0].id").value(categoriaA))
                .andExpect(jsonPath("$.porMes.length()").value(1));
        mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "AUDITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes").value(2))
                .andExpect(jsonPath("$.subtotal").value(2000.0))
                .andExpect(jsonPath("$.porProveedor[0].id").value(proveedorB));
    }

    @Test
    void filtrarElGastoPorProveedorOCategoriaAjenosNoDevuelveNadaNiError() throws Exception {
        String auditorA = token(empresaA, usuarioA, "AUDITOR");

        mvc.perform(get("/api/reportes/gasto?categoriaId=" + categoriaB).header(HttpHeaders.AUTHORIZATION, auditorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes").value(0))
                .andExpect(jsonPath("$.porProveedor").isEmpty());
        mvc.perform(get("/api/reportes/gasto?proveedorId=" + proveedorB).header(HttpHeaders.AUTHORIZATION, auditorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes").value(0))
                .andExpect(jsonPath("$.total").value(0.0));
        mvc.perform(get("/api/reportes/gasto?desde=2000-01-01&hasta=2000-01-31").header(HttpHeaders.AUTHORIZATION, auditorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes").value(0));
    }

    @Test
    void elInventarioYElRankingSoloMuestranLoDeLaEmpresa() throws Exception {
        mvc.perform(get("/api/reportes/inventario").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ALMACENISTA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].nombre").value("Cable de la empresa A"))
                .andExpect(jsonPath("$.items[0].productoId").value(productoA));
        mvc.perform(get("/api/reportes/inventario").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ALMACENISTA")))
                .andExpect(jsonPath("$.items[0].nombre").value("Cable de la empresa B"))
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get("/api/reportes/inventario?categoriaId=" + categoriaB)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ALMACENISTA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        mvc.perform(get("/api/reportes/proveedores").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].proveedorId").value(proveedorA))
                .andExpect(jsonPath("$[0].ordenes").value(3));
    }

    @Test
    void laRotacionSoloMuestraLosProductosYLasSalidasDeLaEmpresa() throws Exception {
        // la empresa B consume 777 unidades de su producto; la A no debe ver nada de eso
        jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, cantidad, "
                + "stock_resultante, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_CONSUMO', 777, 0, NOW())",
                empresaB, productoB, bodegaB, usuarioB);

        mvc.perform(get("/api/reportes/rotacion").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productoId").value(productoA))
                .andExpect(jsonPath("$.items[0].salidas").value(0.0));
        mvc.perform(get("/api/reportes/rotacion").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productoId").value(productoB))
                .andExpect(jsonPath("$.items[0].salidas").value(777.0))
                .andExpect(jsonPath("$.items[0].diasSinSalida").value(0));
        // una categoría de la otra empresa no devuelve nada
        mvc.perform(get("/api/reportes/rotacion?categoriaId=" + categoriaB)
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void losCandidatosDeDelegacionSoloSonLosUsuariosDeLaMismaEmpresa() throws Exception {
        Long otroDeA = usuarioInternoDeA("candidato.delegacion@a.com", "COMPRADOR");
        crearPoliticaSolicitud(empresaA, "ADMIN_COMPRAS", "0", "1000000");      // sin una política que apruebe no se puede delegar
        try {
            mvc.perform(get("/api/delegaciones/candidatos")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + otroDeA + ")]").isNotEmpty())   // un usuario de su empresa sí
                    .andExpect(jsonPath("$[?(@.id == " + usuarioB + ")]").isEmpty())     // uno de la otra empresa no
                    .andExpect(jsonPath("$[?(@.id == " + usuarioA + ")]").isEmpty());    // y no se ofrece a sí mismo
            // la empresa B no tiene ninguna política que apruebe: no puede ver candidatos
            mvc.perform(get("/api/delegaciones/candidatos")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SIN_ROL_APROBADOR"));
        } finally {
            jdbc.update("UPDATE politica_aprobacion SET activo = 0 WHERE empresa_id = ?", empresaA);
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", otroDeA);
            jdbc.update("DELETE FROM usuario WHERE id = ?", otroDeA);
        }
    }

    @Test
    void losInformesDeComprasSonDeCadaEmpresa() throws Exception {
        jdbc.update("INSERT INTO informe_compras (empresa_id, estado, periodo_desde, periodo_hasta, mensaje_pedido, "
                + "pedido_por_usuario_id, pedido_en) VALUES (?, 'PEDIDO', '2026-11-01', '2026-11-30', 'Informe de B', ?, NOW())",
                empresaB, usuarioB);
        Long informeB = jdbc.queryForObject("SELECT MAX(id) FROM informe_compras WHERE empresa_id = ?", Long.class, empresaB);
        String jefeA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String duenoA = token(empresaA, usuarioA2, "ADMIN_SISTEMA");
        try {
            // A no ve, no lee y no responde el pedido de B
            mvc.perform(get("/api/informes-compras").header(HttpHeaders.AUTHORIZATION, jefeA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.id == " + informeB + ")]").isEmpty());
            mvc.perform(get("/api/informes-compras/" + informeB).header(HttpHeaders.AUTHORIZATION, jefeA))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/informes-compras/" + informeB + "/leido").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/informes-compras").header(HttpHeaders.AUTHORIZATION, jefeA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"desde\":\"2026-11-01\",\"hasta\":\"2026-11-30\",\"analisis\":\"Responde un pedido ajeno\","
                                    + "\"pedidoId\":" + informeB + "}"))
                    .andExpect(status().isNotFound());

            // el dueño de A pide y su jefe de compras le responde: queda en A y el pedido de B sigue intacto
            String pedido = mvc.perform(post("/api/informes-compras/pedir").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"desde\":\"2026-11-01\",\"hasta\":\"2026-11-30\",\"mensaje\":\"Como vamos\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            Long informeA = Long.valueOf(pedido.replaceAll(".*\"id\":(\\d+).*", "$1"));
            mvc.perform(post("/api/informes-compras").header(HttpHeaders.AUTHORIZATION, jefeA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"desde\":\"2026-11-01\",\"hasta\":\"2026-11-30\",\"analisis\":\"Todo en orden este mes\","
                                    + "\"pedidoId\":" + informeA + "}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("ENVIADO"))
                    .andExpect(jsonPath("$.contenido.resumen.solicitudes").isNumber());
            assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM informe_compras WHERE id = ?", Long.class, informeA));
            assertEquals("PEDIDO", jdbc.queryForObject("SELECT estado FROM informe_compras WHERE id = ?", String.class, informeB));
            // el jefe de compras no pide ni marca leído; el dueño (D25, todos los permisos) también puede preparar el informe
            mvc.perform(post("/api/informes-compras/" + informeA + "/leido").header(HttpHeaders.AUTHORIZATION, jefeA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/informes-compras/vista-previa?desde=2026-11-01&hasta=2026-11-30")
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk());
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento IN ('INFORME_PEDIDO', 'INFORME_RECIBIDO')");
            jdbc.update("DELETE FROM informe_compras WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void lasCategoriasQueVeUnProveedorSonSoloLasDeSuEmpresa() throws Exception {
        mvc.perform(get("/api/portal/proveedor/categorias").header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaA, usuarioA, proveedorA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + categoriaB + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id == " + categoriaA + ")]").isNotEmpty());
    }

    @Test
    void elEstadoDeCuentaDeUnProveedorDeOtraEmpresaEsNoEncontrado() throws Exception {
        mvc.perform(get("/api/reportes/proveedores/" + proveedorB + "/estado-cuenta")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/reportes/proveedores/" + proveedorA + "/estado-cuenta")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.razonSocial").value("Proveedor común"))
                .andExpect(jsonPath("$.ordenes.length()").value(3))
                .andExpect(jsonPath("$.totalOrdenado").value(3000.0));
        mvc.perform(get("/api/reportes/proveedores/" + proveedorB + "/estado-cuenta")
                        .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "AUDITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenes.length()").value(2))
                .andExpect(jsonPath("$.totalOrdenado").value(2000.0));
    }

    // ------------------------------------------------------------------ presupuesto (18-a)

    private Long centroDe(Long empresa) {
        return jdbc.queryForObject("SELECT id FROM centro_costo WHERE empresa_id = ? AND codigo = 'CC-1'", Long.class,
                empresa);
    }

    private static String presupuestoJson(Long centro, int anio, int mes, int monto) {
        return "{\"centroCostoId\":" + centro + ",\"anio\":" + anio + ",\"mes\":" + mes + ",\"monto\":" + monto + "}";
    }

    @Test
    void cadaEmpresaDefineYVeSoloSusPresupuestos() throws Exception {
        Long centroA = centroDe(empresaA);
        Long centroB = centroDe(empresaB);
        String adminA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String adminB = token(empresaB, usuarioB, "ADMIN_COMPRAS");

        mvc.perform(post("/api/presupuestos").header(HttpHeaders.AUTHORIZATION, adminA)
                        .contentType(MediaType.APPLICATION_JSON).content(presupuestoJson(centroA, 2026, 11, 10000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comprometido").value(0.0));
        // A no puede ponerle presupuesto a un centro de costo de B
        mvc.perform(post("/api/presupuestos").header(HttpHeaders.AUTHORIZATION, adminA)
                        .contentType(MediaType.APPLICATION_JSON).content(presupuestoJson(centroB, 2026, 11, 10000)))
                .andExpect(status().isNotFound());
        // el mismo mes en B no choca con el de A, pero repetirlo dentro de A sí
        mvc.perform(post("/api/presupuestos").header(HttpHeaders.AUTHORIZATION, adminB)
                        .contentType(MediaType.APPLICATION_JSON).content(presupuestoJson(centroB, 2026, 11, 777)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/presupuestos").header(HttpHeaders.AUTHORIZATION, adminA)
                        .contentType(MediaType.APPLICATION_JSON).content(presupuestoJson(centroA, 2026, 11, 5)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRESUPUESTO_DUPLICADO"));

        mvc.perform(get("/api/presupuestos?anio=2026").header(HttpHeaders.AUTHORIZATION, adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].centroCostoId").value(centroA))
                .andExpect(jsonPath("$[0].monto").value(10000.0));
        mvc.perform(get("/api/presupuestos?anio=2026").header(HttpHeaders.AUTHORIZATION, adminB))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].centroCostoId").value(centroB))
                .andExpect(jsonPath("$[0].monto").value(777.0));

        Long presupuestoB = jdbc.queryForObject("SELECT id FROM presupuesto WHERE empresa_id = ?", Long.class,
                empresaB);
        mvc.perform(get("/api/presupuestos/" + presupuestoB).header(HttpHeaders.AUTHORIZATION, adminA))
                .andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/presupuestos/" + presupuestoB).header(HttpHeaders.AUTHORIZATION, adminA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"monto\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void elControlDePresupuestoYDeDuplicadasUsaLaBaseRealYSoloCuentaLaEmpresaDeLaSesion() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        java.math.BigDecimal costoOriginal = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        Long centroOriginal = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class,
                usuarioA);
        String adminA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        String json = MediaType.APPLICATION_JSON_VALUE;
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);
            mvc.perform(post("/api/presupuestos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(presupuestoJson(centroA, 2099, 1, 5000)))
                    .andExpect(status().isCreated());

            // 1) 4 x $ 1.000 = $ 4.000 dentro de $ 5.000 y sin política: queda aprobada
            Long s1 = crearSolicitud(solicitanteA, productoA, unidad, 4);
            mvc.perform(post("/api/solicitudes/" + s1 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"))
                    .andExpect(jsonPath("$.montoEstimado").value(4000.0));

            // 2) $ 1.000 más llega justo al tope, pero repite el producto de la solicitud aprobada
            Long s2 = crearSolicitud(solicitanteA, productoA, unidad, 1);
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_DUPLICADA"));
            // spec 033 (D21): el solicitante no puede saltarla aunque la justifique; el dueño sí
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA)
                            .contentType(json).content("{\"justificacionExcepcion\":\"Es para otra obra\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_DUPLICADA"));
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "SOLICITANTE", "ADMIN_SISTEMA"))
                            .contentType(json).content("{\"justificacionExcepcion\":\"Es para otra obra\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"))
                    .andExpect(jsonPath("$.excedePresupuesto").value(false))
                    .andExpect(jsonPath("$.justificacionExcepcion").value("Es para otra obra"));

            // 3) con $ 5.000 ya comprometidos, otra de $ 1.000 excede; sin política que la autorice no hay excepción
            Long s3 = crearSolicitud(solicitanteA, productoA, unidad, 1);
            mvc.perform(post("/api/solicitudes/" + s3 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRESUPUESTO_EXCEDIDO"));
            mvc.perform(post("/api/solicitudes/" + s3 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA)
                            .contentType(json).content("{\"justificacionExcepcion\":\"Urgente\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRESUPUESTO_EXCEDIDO"));

            // 4) la base suma lo comprometido; B no ve nada de esto
            mvc.perform(get("/api/presupuestos?anio=2099").header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].comprometido").value(5000.0))
                    .andExpect(jsonPath("$[0].disponible").value(0.0))
                    .andExpect(jsonPath("$[0].usoPct").value(100.0));
            mvc.perform(get("/api/presupuestos?anio=2099")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        } finally {
            // las solicitudes de la prueba no deben dejar compras abiertas que choquen con otras pruebas
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoOriginal, productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroOriginal, usuarioA);
        }
    }

    /** Crea una solicitud en BORRADOR de una sola línea para el 15 de enero de 2099 y devuelve su id. */
    private Long crearSolicitud(String bearer, Long producto, Long unidad, int cantidad) throws Exception {
        return crearSolicitud(bearer, producto, unidad, cantidad, "2099-01-15");
    }

    /** Igual que {@link #crearSolicitud(String, Long, Long, int)} pero para la fecha requerida indicada. */
    private Long crearSolicitud(String bearer, Long producto, Long unidad, int cantidad, String fecha) throws Exception {
        String cuerpo = "{\"motivo\":\"Prueba de presupuesto\",\"fechaRequerida\":\"" + fecha + "\",\"lineas\":[{"
                + "\"productoId\":" + producto + ",\"unidadMedidaId\":" + unidad + ",\"cantidad\":" + cantidad + "}]}";
        String respuesta = mvc.perform(post("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta).get("id").asLong();
    }

    // ------------------------------------------------------------------ contratos y orden directa (18-b)

    private static String contratoJson(Long proveedor, String numero, Long producto, String precio, String tope,
            java.time.LocalDate desde, java.time.LocalDate hasta) {
        return "{\"proveedorId\":" + proveedor + ",\"numero\":\"" + numero + "\",\"vigenteDesde\":\"" + desde
                + "\",\"vigenteHasta\":\"" + hasta + "\",\"precios\":[{\"productoId\":" + producto
                + ",\"precioUnitario\":" + precio + ",\"impuestoPct\":19" + (tope == null ? "" : ",\"cantidadMaxima\":" + tope)
                + "}]}";
    }

    @Test
    void cadaEmpresaDefineYVeSoloSusContratosYElSolapeSeDetectaEnLaBase() throws Exception {
        String estadoA = jdbc.queryForObject("SELECT estado FROM proveedor WHERE id = ?", String.class, proveedorA);
        String estadoB = jdbc.queryForObject("SELECT estado FROM proveedor WHERE id = ?", String.class, proveedorB);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String adminA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String adminB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        try {
            jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id IN (?, ?)", proveedorA, proveedorB);

            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorA, "ct-fuga", productoA, "900", "10", hoy, hoy.plusDays(30))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.numero").value("CT-FUGA"))
                    .andExpect(jsonPath("$.vigente").value(true));
            // A no puede firmar con un proveedor de B ni poner un producto de B
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorB, "CT-X", productoA, "900", null, hoy, hoy.plusDays(30))))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorA, "CT-Y", productoB, "900", null, hoy, hoy.plusDays(30))))
                    .andExpect(status().isBadRequest());
            // el mismo número en B no choca con el de A, pero repetirlo dentro de A sí
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminB).contentType(json)
                            .content(contratoJson(proveedorB, "CT-FUGA", productoB, "800", null, hoy, hoy.plusDays(30))))
                    .andExpect(status().isCreated());
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorA, "ct-fuga", productoA, "900", null, hoy.plusDays(60), hoy.plusDays(90))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("NUMERO_DUPLICADO"));
            // otro contrato activo del mismo proveedor y producto con fechas que se cruzan
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorA, "CT-SOLAPE", productoA, "850", null, hoy.plusDays(10), hoy.plusDays(40))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CONTRATO_SOLAPADO"));
            // en fechas que no se cruzan sí se puede
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA).contentType(json)
                            .content(contratoJson(proveedorA, "CT-SIGUIENTE", productoA, "850", null, hoy.plusDays(31), hoy.plusDays(90))))
                    .andExpect(status().isCreated());

            mvc.perform(get("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.numero=='CT-FUGA')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.numero=='CT-SIGUIENTE')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.proveedorId != " + proveedorA + ")]").isEmpty());
            mvc.perform(get("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(jsonPath("$.contenido.length()").value(1))
                    .andExpect(jsonPath("$.contenido[0].proveedorId").value(proveedorB));
            Long contratoB = jdbc.queryForObject("SELECT id FROM contrato_proveedor WHERE empresa_id = ?", Long.class,
                    empresaB);
            mvc.perform(get("/api/contratos/" + contratoB).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isNotFound());
            mvc.perform(patch("/api/contratos/" + contratoB + "/anular").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(json).content("{\"motivo\":\"Intento desde otra empresa\"}"))
                    .andExpect(status().isNotFound());
        } finally {
            // se borran solo los contratos de esta prueba: así no se cruzan en fechas con los de otras
            jdbc.update("DELETE FROM contrato_precio WHERE contrato_id IN (SELECT id FROM contrato_proveedor "
                    + "WHERE numero IN ('CT-FUGA', 'CT-SIGUIENTE'))");
            jdbc.update("DELETE FROM contrato_proveedor WHERE numero IN ('CT-FUGA', 'CT-SIGUIENTE')");
            jdbc.update("UPDATE proveedor SET estado = ? WHERE id = ?", estadoA, proveedorA);
            jdbc.update("UPDATE proveedor SET estado = ? WHERE id = ?", estadoB, proveedorB);
        }
    }

    @Test
    void laOrdenDirectaDeContratoUsaLaBaseRealRespetaElTopeYNoCruzaEmpresas() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        java.math.BigDecimal costoOriginal = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        Long centroOriginal = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class,
                usuarioA);
        String estadoA = jdbc.queryForObject("SELECT estado FROM proveedor WHERE id = ?", String.class, proveedorA);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String adminA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        String compradorA = token(empresaA, usuarioA2, "COMPRADOR");
        String compradorB = token(empresaB, usuarioB, "COMPRADOR");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);
            jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id = ?", proveedorA);
            // precio pactado $ 900 (el de referencia es $ 1.000), con tope de 10 unidades
            String respuestaContrato = mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(json).content(contratoJson(proveedorA, "CT-DIRECTA", productoA, "900", "10",
                                    hoy.minusDays(1), hoy.plusDays(30))))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            Long contrato = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuestaContrato).get("id").asLong();

            // 4 unidades: se aprueban por $ 4.000 (sin política) y al precio pactado cuestan $ 3.600 + 19 %
            Long s1 = crearSolicitud(solicitanteA, productoA, unidad, 4, "2098-03-10");
            mvc.perform(post("/api/solicitudes/" + s1 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"));
            mvc.perform(get("/api/contratos/ofertas?solicitudId=" + s1).header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].contratoId").value(contrato))
                    .andExpect(jsonPath("$[0].puedeEmitirse").value(true))
                    .andExpect(jsonPath("$[0].subtotal").value(3600.0));

            String directa = "{\"solicitudId\":" + s1 + ",\"contratoId\":" + contrato + ",\"bodegaDestinoId\":" + bodegaA
                    + ",\"lugarEntrega\":\"Bodega 1\",\"fechaEntregaEsperada\":\"" + hoy.plusDays(7) + "\"}";
            // el solicitante no puede emitir la orden de su propia solicitud
            mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR"))
                            .contentType(json).content(directa))
                    .andExpect(status().isForbidden());
            // otra empresa no ve ni la solicitud ni el contrato
            mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, compradorB).contentType(json)
                            .content(directa))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/contratos/ofertas?solicitudId=" + s1).header(HttpHeaders.AUTHORIZATION, compradorB))
                    .andExpect(status().isNotFound());

            String orden = mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content(directa))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.adjudicacionId").doesNotExist())
                    .andExpect(jsonPath("$.contratoId").value(contrato))
                    .andExpect(jsonPath("$.solicitudId").value(s1))
                    .andExpect(jsonPath("$.subtotal").value(3600.0))
                    .andExpect(jsonPath("$.total").value(4284.0))
                    .andReturn().getResponse().getContentAsString();
            Long ordenId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(orden).get("id").asLong();
            assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM orden_compra WHERE id = ?", Long.class, ordenId));
            assertEquals("ADJUDICADA", jdbc.queryForObject("SELECT estado FROM solicitud_compra WHERE id = ?", String.class, s1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM orden_compra_linea WHERE orden_compra_id = ? "
                    + "AND contrato_precio_id IS NOT NULL", Integer.class, ordenId));
            // la solicitud ya no se puede comprar otra vez y el tope descontó lo pedido
            mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json)
                            .content(directa))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_NO_APROBADA"));
            mvc.perform(get("/api/contratos/" + contrato).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(jsonPath("$.precios[0].consumido").value(4.0))
                    .andExpect(jsonPath("$.precios[0].disponible").value(6.0));

            // 7 unidades pasan del tope (quedan 6)
            Long s2 = crearSolicitud(solicitanteA, productoA, unidad, 7, "2098-03-10");
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json)
                            .content(directa.replace("\"solicitudId\":" + s1, "\"solicitudId\":" + s2)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CONTRATO_TOPE_EXCEDIDO"));

            // cancelar la orden libera el tope y devuelve la solicitud a APROBADA
            mvc.perform(post("/api/ordenes/" + ordenId + "/cancelar").header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content("{\"observacion\":\"El proveedor no entrega\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CANCELADA"));
            assertEquals("APROBADA", jdbc.queryForObject("SELECT estado FROM solicitud_compra WHERE id = ?", String.class, s1));
            mvc.perform(get("/api/contratos/" + contrato).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(jsonPath("$.precios[0].consumido").value(0.0))
                    .andExpect(jsonPath("$.precios[0].disponible").value(10.0));

            // un contrato anulado ya no se aplica
            mvc.perform(patch("/api/contratos/" + contrato + "/anular").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(json).content("{\"motivo\":\"Termina la relación\"}"))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/ordenes/directa").header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json)
                            .content(directa))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CONTRATO_NO_VIGENTE"));
        } finally {
            // las solicitudes de la prueba no deben dejar compras abiertas que choquen con otras pruebas
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoOriginal, productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroOriginal, usuarioA);
            jdbc.update("UPDATE proveedor SET estado = ? WHERE id = ?", estadoA, proveedorA);
        }
    }

    // ------------------------------------------------------------------ delegación y SLA (18-c)

    private Long rolId(String codigo) {
        return jdbc.queryForObject("SELECT id FROM rol WHERE codigo = ?", Long.class, codigo);
    }

    private Long crearPoliticaSolicitud(Long empresa, String rol, String desde, String hasta) {
        jdbc.update("INSERT INTO politica_aprobacion (empresa_id, tipo, rol_aprobador_id, monto_desde, monto_hasta, "
                + "activo) VALUES (?, 'SOLICITUD', ?, ?, ?, 1)", empresa, rolId(rol), desde, hasta);
        return jdbc.queryForObject("SELECT MAX(id) FROM politica_aprobacion WHERE empresa_id = ?", Long.class, empresa);
    }

    private Long usuarioInternoDeA(String correo, String rol) {
        return EmpresaContexto.como(empresaA, () -> {
            Usuario u = new Usuario();
            u.setNombreCompleto("Usuario " + correo);
            u.setCorreo(correo);
            u.setHashPassword(passwordEncoder.encode(CLAVE));
            u.getRoles().add(roles.findByCodigo(rol).orElseThrow());
            return usuarios.save(u).getId();
        });
    }

    private static String decision(String valor) {
        return "{\"decision\":\"" + valor + "\",\"observaciones\":\"ok\"}";
    }

    @Test
    void laDelegacionPermiteDecidirSoloMientrasValeYNoSaltaLaSegregacionNiCruzaEmpresas() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        java.math.BigDecimal costoOriginal = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        Long centroUsuarioA = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA);
        Long centroUsuarioA2 = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA2);
        Long delegadoA = usuarioInternoDeA("delegado@a.com", "ALMACENISTA");
        String json = MediaType.APPLICATION_JSON_VALUE;
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        String solicitanteA2 = token(empresaA, usuarioA2, "SOLICITANTE");
        String deleganteA = token(empresaA, usuarioA2, "ADMIN_COMPRAS");
        String delegado = token(empresaA, delegadoA, "ALMACENISTA");
        String justificacion = "{\"justificacionExcepcion\":\"Prueba de delegación\"}";
        // spec 033 (D21): repetir el producto con justificación solo lo puede quien tiene SOLICITUD_EXCEPCION
        String exceptuaA = token(empresaA, usuarioA, "SOLICITANTE", "ADMIN_SISTEMA");
        String exceptuaA2 = token(empresaA, usuarioA2, "SOLICITANTE", "ADMIN_SISTEMA");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        Long politica = null;
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id IN (?, ?)", centroA, usuarioA, usuarioA2);
            politica = crearPoliticaSolicitud(empresaA, "ADMIN_COMPRAS", "0", null);

            Long s1 = crearSolicitud(solicitanteA, productoA, unidad, 4, "2097-05-05");
            mvc.perform(post("/api/solicitudes/" + s1 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_APROBACION"));

            // sin delegación, un almacenista no decide
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision").header(HttpHeaders.AUTHORIZATION, delegado)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isForbidden());
            // la delegación la crea quien tiene un rol que aprueba; otra empresa no la ve ni la revoca
            String creada = mvc.perform(post("/api/delegaciones").header(HttpHeaders.AUTHORIZATION, deleganteA)
                            .contentType(json).content("{\"delegadoId\":" + delegadoA + ",\"vigenteDesde\":\"" + hoy
                                    + "\",\"vigenteHasta\":\"" + hoy.plusDays(1) + "\",\"motivo\":\"Vacaciones\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.vigente").value(true))
                    .andReturn().getResponse().getContentAsString();
            Long delegacion = new com.fasterxml.jackson.databind.ObjectMapper().readTree(creada).get("id").asLong();
            mvc.perform(patch("/api/delegaciones/" + delegacion + "/revocar")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/delegaciones/otorgadas")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(jsonPath("$").isEmpty());
            mvc.perform(post("/api/delegaciones").header(HttpHeaders.AUTHORIZATION, solicitanteA).contentType(json)
                            .content("{\"delegadoId\":" + delegadoA + ",\"vigenteDesde\":\"" + hoy + "\",\"vigenteHasta\":\""
                                    + hoy + "\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SIN_ROL_APROBADOR"));

            // con la delegación vigente la ve en su bandeja y decide
            mvc.perform(get("/api/delegaciones/recibidas").header(HttpHeaders.AUTHORIZATION, delegado))
                    .andExpect(jsonPath("$[0].deleganteId").value(usuarioA2));
            mvc.perform(get("/api/solicitudes/pendientes-aprobacion").header(HttpHeaders.AUTHORIZATION, delegado))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.id==" + s1 + ")]").isNotEmpty());
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision").header(HttpHeaders.AUTHORIZATION, delegado)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"));
            assertEquals(delegacion, jdbc.queryForObject(
                    "SELECT delegacion_id FROM aprobacion_solicitud WHERE solicitud_compra_id = ?", Long.class, s1));
            assertEquals(delegadoA, jdbc.queryForObject(
                    "SELECT usuario_aprobador_id FROM aprobacion_solicitud WHERE solicitud_compra_id = ?", Long.class, s1));

            // segregación: no decide lo que pidió quien le delegó
            Long s2 = crearSolicitud(solicitanteA2, productoA, unidad, 4, "2097-05-05");
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar").header(HttpHeaders.AUTHORIZATION, exceptuaA2)
                            .contentType(json).content(justificacion))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_APROBACION"));
            mvc.perform(post("/api/solicitudes/" + s2 + "/decision").header(HttpHeaders.AUTHORIZATION, delegado)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isForbidden());

            // revocada la delegación, deja de poder decidir
            Long s3 = crearSolicitud(solicitanteA, productoA, unidad, 4, "2097-05-05");
            mvc.perform(post("/api/solicitudes/" + s3 + "/enviar").header(HttpHeaders.AUTHORIZATION, exceptuaA)
                            .contentType(json).content(justificacion))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_APROBACION"));
            mvc.perform(patch("/api/delegaciones/" + delegacion + "/revocar").header(HttpHeaders.AUTHORIZATION, deleganteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("REVOCADA"));
            mvc.perform(post("/api/solicitudes/" + s3 + "/decision").header(HttpHeaders.AUTHORIZATION, delegado)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/api/delegaciones/" + delegacion + "/revocar").header(HttpHeaders.AUTHORIZATION, deleganteA))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("DELEGACION_REVOCADA"));
        } finally {
            jdbc.update("UPDATE politica_aprobacion SET activo = 0 WHERE empresa_id = ?", empresaA);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            // el usuario delegado de la prueba se borra con lo suyo, para no alterar los conteos de otras pruebas
            jdbc.update("DELETE FROM aprobacion_solicitud WHERE usuario_aprobador_id = ?", delegadoA);
            jdbc.update("DELETE FROM delegacion_aprobacion WHERE empresa_id = ?", empresaA);
            jdbc.update("DELETE FROM notificacion WHERE usuario_id = ?", delegadoA);
            jdbc.update("DELETE FROM auditoria WHERE usuario_id = ?", delegadoA);
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", delegadoA);
            jdbc.update("DELETE FROM usuario WHERE id = ?", delegadoA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoOriginal, productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA, usuarioA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA2, usuarioA2);
        }
    }

    @Test
    void elSlaAvisaYEscalaSoloLaEmpresaQueCorresponde() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        java.math.BigDecimal costoOriginal = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        Long centroUsuarioA = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);
            Long bajo = crearPoliticaSolicitud(empresaA, "ADMIN_COMPRAS", "0", "1000000");
            Long alto = crearPoliticaSolicitud(empresaA, "ADMIN_SISTEMA", "1000000", null);
            assertEquals(24, jdbc.queryForObject("SELECT sla_aprobacion_horas FROM empresa WHERE id = ?", Integer.class,
                    empresaA));

            Long s1 = crearSolicitud(solicitanteA, productoA, unidad, 4, "2097-06-06");
            mvc.perform(post("/api/solicitudes/" + s1 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_APROBACION"));
            assertEquals(bajo, jdbc.queryForObject("SELECT politica_aprobacion_id FROM solicitud_compra WHERE id = ?",
                    Long.class, s1));

            // 20 h de 24 (más del 80 %): avisa una sola vez
            ponerEnviadoHace(s1, 20);
            assertEquals(0, EmpresaContexto.como(empresaB, () -> sla.procesar(java.time.LocalDateTime.now())).avisadas());
            assertEquals(1, EmpresaContexto.como(empresaA, () -> sla.procesar(java.time.LocalDateTime.now())).avisadas());
            assertEquals(0, EmpresaContexto.como(empresaA, () -> sla.procesar(java.time.LocalDateTime.now())).avisadas());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM solicitud_compra WHERE id = ? "
                    + "AND sla_aviso_en IS NOT NULL AND escalada_en IS NULL", Integer.class, s1));
            assertEquals(bajo, jdbc.queryForObject("SELECT politica_aprobacion_id FROM solicitud_compra WHERE id = ?",
                    Long.class, s1));

            // 25 h: la empresa B no la toca; la A la escala a la política de mayor tramo
            ponerEnviadoHace(s1, 25);
            assertEquals(0, EmpresaContexto.como(empresaB, () -> sla.procesar(java.time.LocalDateTime.now())).escaladas());
            assertEquals(bajo, jdbc.queryForObject("SELECT politica_aprobacion_id FROM solicitud_compra WHERE id = ?",
                    Long.class, s1));
            assertEquals(1, EmpresaContexto.como(empresaA, () -> sla.procesar(java.time.LocalDateTime.now())).escaladas());
            assertEquals(0, EmpresaContexto.como(empresaA, () -> sla.procesar(java.time.LocalDateTime.now())).escaladas());
            assertEquals(alto, jdbc.queryForObject("SELECT politica_aprobacion_id FROM solicitud_compra WHERE id = ?",
                    Long.class, s1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM solicitud_compra WHERE id = ? "
                    + "AND escalada_en IS NOT NULL", Integer.class, s1));
            // usuarioA recibe el aviso como solicitante y, por ser ADMIN_SISTEMA, el del rol al que se escaló
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? "
                    + "AND evento = 'SOLICITUD_ESCALADA'", Integer.class, usuarioA) >= 1);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE entidad = 'SOLICITUD_COMPRA' "
                    + "AND entidad_id = ? AND accion = 'SOLICITUD_ESCALAR'", Integer.class, s1));

            // tras escalar, el rol de abajo ya no decide y el de arriba sí
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "ADMIN_COMPRAS"))
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "ADMIN_SISTEMA"))
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"));
        } finally {
            jdbc.update("UPDATE politica_aprobacion SET activo = 0 WHERE empresa_id = ?", empresaA);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoOriginal, productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA, usuarioA);
        }
    }

    /**
     * Spec 050 (D30): la solicitud del Dueño le aparece en sus pendientes aunque la política sea de otro rol; la decide
     * con observación (sin ella 400), queda como autoaprobación en la auditoría, otro rol sigue con 403 y el Dueño de
     * otra empresa no la ve ni la decide (404).
     */
    @Test
    void elDuenoApruebaSuPropiaSolicitudConObservacionYNoFugaEntreEmpresas() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        java.math.BigDecimal costoOriginal = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        Long centroUsuarioA = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA);
        Long centroUsuarioA2 = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA2);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String duenoA = token(empresaA, usuarioA, "SOLICITANTE", "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String comprasA = token(empresaA, usuarioA2, "ADMIN_COMPRAS");
        Long[] vinculoA = vincularComoDueno("solicitudA", empresaA, usuarioA);
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);
            crearPoliticaSolicitud(empresaA, "ADMIN_COMPRAS", "0", null);

            Long s1 = crearSolicitud(duenoA, productoA, unidad, 4, "2097-06-06");
            mvc.perform(post("/api/solicitudes/" + s1 + "/enviar").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_APROBACION"))
                    .andExpect(jsonPath("$.apruebaDueno").value(true));

            // le aparece al Dueño; al de otra empresa y al jefe de compras no
            mvc.perform(get("/api/solicitudes/pendientes-aprobacion").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + s1 + ")]").isNotEmpty());
            mvc.perform(get("/api/solicitudes/pendientes-aprobacion").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + s1 + ")]").isEmpty());
            mvc.perform(get("/api/solicitudes/pendientes-aprobacion").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + s1 + ")]").isEmpty());

            // sin observación: 400 con código claro; la solicitud sigue pendiente
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"decision\":\"APROBADA\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("OBSERVACION_AUTOAPROBACION"));
            // otro Dueño (otra empresa) no la encuentra
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision").header(HttpHeaders.AUTHORIZATION, duenoB)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isNotFound());
            // con observación, aprueba
            mvc.perform(post("/api/solicitudes/" + s1 + "/decision").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADA"));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE entidad = 'SOLICITUD_COMPRA' "
                    + "AND entidad_id = ? AND accion = 'SOLICITUD_DECIDIR' AND detalle LIKE '%autoaprobacion=true%'",
                    Integer.class, s1));

            // quien no es el Dueño sigue sin aprobar lo suyo
            String solicitanteA2 = token(empresaA, usuarioA2, "SOLICITANTE", "ADMIN_COMPRAS");
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA2);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE id = ?", s1); // evita el aviso de duplicada
            Long s2 = crearSolicitud(solicitanteA2, productoA, unidad, 5, "2097-07-07");
            mvc.perform(post("/api/solicitudes/" + s2 + "/enviar").header(HttpHeaders.AUTHORIZATION, solicitanteA2))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/solicitudes/" + s2 + "/decision").header(HttpHeaders.AUTHORIZATION, solicitanteA2)
                            .contentType(json).content(decision("APROBADA")))
                    .andExpect(status().isForbidden());
        } finally {
            desvincularDueno(vinculoA);
            jdbc.update("UPDATE politica_aprobacion SET activo = 0 WHERE empresa_id = ?", empresaA);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoOriginal, productoA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA, usuarioA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA2, usuarioA2);
        }
    }

    /**
     * Inserta por SQL una adjudicación PENDIENTE_APROBACION de un usuario sobre una RFQ y una cotización nuevas (spec 056).
     *
     * @return {adjudicación, RFQ, cotización}
     */
    private Long[] sembrarAdjudicacionPendiente(Long empresa, Long proveedor, Long producto, Long usuario,
            String consecutivo) {
        Long rfq = sembrarRfqConEnlace(empresa, proveedor, producto, consecutivo, 5)[0];
        return jdbc.execute((ConnectionCallback<Long[]>) con -> {
            try (Statement st = con.createStatement()) {
                // analisis_cotizacion_id = 1 es un valor de relleno (no se siembra el análisis): hace falta saltar las llaves
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                try {
                    long cotizacion;
                    try (PreparedStatement ps = con.prepareStatement("INSERT INTO cotizacion (empresa_id, rfq_id, "
                            + "proveedor_id, estado, origen, total) VALUES (?, ?, ?, 'EN_ANALISIS', 'FORMULARIO', 5950)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setLong(1, empresa);
                        ps.setLong(2, rfq);
                        ps.setLong(3, proveedor);
                        ps.executeUpdate();
                        try (ResultSet rs = ps.getGeneratedKeys()) {
                            rs.next();
                            cotizacion = rs.getLong(1);
                        }
                    }
                    long adjudicacion;
                    try (PreparedStatement ps = con.prepareStatement("INSERT INTO adjudicacion (empresa_id, rfq_id, "
                            + "analisis_cotizacion_id, cotizacion_seleccionada_id, usuario_id, monto_total, "
                            + "sigue_recomendacion, estado) VALUES (?, ?, 1, ?, ?, 5950, 1, 'PENDIENTE_APROBACION')",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setLong(1, empresa);
                        ps.setLong(2, rfq);
                        ps.setLong(3, cotizacion);
                        ps.setLong(4, usuario);
                        ps.executeUpdate();
                        try (ResultSet rs = ps.getGeneratedKeys()) {
                            rs.next();
                            adjudicacion = rs.getLong(1);
                        }
                    }
                    return new Long[] { adjudicacion, rfq, cotizacion };
                } finally {
                    st.execute("SET FOREIGN_KEY_CHECKS=1");
                }
            }
        });
    }

    /**
     * Spec 056 (D35): la adjudicación pendiente del Dueño le aparece en su bandeja aunque no haya política; a quien no es
     * Dueño no le aparece la suya; la empresa B no ve la de A ni la decide (404).
     */
    @Test
    void laBandejaDelDuenoIncluyeSusAdjudicacionesYNoLasDeOtraEmpresa() throws Exception {
        Long[] a = sembrarAdjudicacionPendiente(empresaA, proveedorA, productoA, usuarioA, "RFQ-ADJ-A");
        Long[] b = sembrarAdjudicacionPendiente(empresaB, proveedorB, productoB, usuarioB, "RFQ-ADJ-B");
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String compradorA = token(empresaA, usuarioA, "COMPRADOR", "APROBADOR");
        Long[] vinculoA = vincularComoDueno("bandejaA", empresaA, usuarioA);
        Long[] vinculoB = vincularComoDueno("bandejaB", empresaB, usuarioB);
        try {
            mvc.perform(get("/api/adjudicaciones/pendientes").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.id==" + a[0] + ")]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.id==" + b[0] + ")]").isEmpty());
            mvc.perform(get("/api/adjudicaciones/pendientes").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + b[0] + ")]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.id==" + a[0] + ")]").isEmpty());
            // quien no es Dueño no ve la suya
            mvc.perform(get("/api/adjudicaciones/pendientes").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + a[0] + ")]").isEmpty());
            // el Dueño de B no la encuentra ni la decide
            mvc.perform(post("/api/adjudicaciones/" + a[0] + "/decision").header(HttpHeaders.AUTHORIZATION, duenoB)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true,\"observaciones\":\"Aprobada\"}"))
                    .andExpect(status().isNotFound());
        } finally {
            desvincularDueno(vinculoA);
            desvincularDueno(vinculoB);
            // la adjudicación referencia la cotización y viceversa en el orden de borrado: se borra sin revisar llaves foráneas
            jdbc.execute((ConnectionCallback<Void>) con -> {
                try (Statement st = con.createStatement()) {
                    st.execute("SET FOREIGN_KEY_CHECKS=0");
                    try {
                        st.execute("DELETE FROM adjudicacion WHERE id IN (" + a[0] + ", " + b[0] + ")");
                        st.execute("DELETE FROM cotizacion WHERE id IN (" + a[2] + ", " + b[2] + ")");
                    } finally {
                        st.execute("SET FOREIGN_KEY_CHECKS=1");
                    }
                }
                return null;
            });
        }
    }

    /** Hace que la solicitud parezca enviada hace las horas indicadas. */
    private void ponerEnviadoHace(Long solicitud, int horas) {
        jdbc.update("UPDATE solicitud_compra SET enviado_en = ? WHERE id = ?",
                java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusHours(horas)), solicitud);
    }

    // ------------------------------------------------------------------ reorden y carga masiva (18-d)

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** Arma un .xlsx en memoria: la primera fila es el encabezado y las demás son datos. */
    private static org.springframework.mock.web.MockMultipartFile excel(String[] encabezado, Object[]... filas)
            throws java.io.IOException {
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook libro = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
                java.io.ByteArrayOutputStream salida = new java.io.ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Sheet hoja = libro.createSheet("datos");
            org.apache.poi.ss.usermodel.Row cabecera = hoja.createRow(0);
            for (int j = 0; j < encabezado.length; j++) {
                cabecera.createCell(j).setCellValue(encabezado[j]);
            }
            for (int i = 0; i < filas.length; i++) {
                org.apache.poi.ss.usermodel.Row fila = hoja.createRow(i + 1);
                for (int j = 0; j < filas[i].length; j++) {
                    if (filas[i][j] instanceof Number n) {
                        fila.createCell(j).setCellValue(n.doubleValue());
                    } else if (filas[i][j] != null) {
                        fila.createCell(j).setCellValue(filas[i][j].toString());
                    }
                }
            }
            libro.write(salida);
            return new org.springframework.mock.web.MockMultipartFile("archivo", "productos.xlsx", XLSX,
                    salida.toByteArray());
        }
    }

    @Test
    void laCargaMasivaCreaYActualizaSoloEnLaEmpresaDelTokenYEsDeTodoONada() throws Exception {
        String unidad = jdbc.queryForObject("SELECT codigo FROM unidad_medida WHERE id = (SELECT unidad_medida_id "
                + "FROM producto WHERE id = ?)", String.class, productoA);
        String[] cabecera = { "codigo", "nombre", "categoria", "unidad", "stock_minimo", "stock_maximo",
                "costo_referencia" };
        String adminA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String adminB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        try {
            var deA = excel(cabecera, new Object[] { "cm-1", "Cable de carga", "Carga masiva", unidad, 5, 20, 1500 },
                    new Object[] { "CM-2", "Tubo de carga", "carga masiva", unidad, null, null, 320 });

            // revisar no guarda nada
            mvc.perform(multipart("/api/productos/carga-masiva").file(deA).param("soloValidar", "true")
                            .header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(false))
                    .andExpect(jsonPath("$.creados").value(2))
                    .andExpect(jsonPath("$.categoriasCreadas").value(1));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE codigo LIKE 'CM-%'", Integer.class));

            // carga real en A: se crean los productos y la categoría, solo en A
            mvc.perform(multipart("/api/productos/carga-masiva").file(deA).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(true))
                    .andExpect(jsonPath("$.creados").value(2))
                    .andExpect(jsonPath("$.errores").isEmpty());
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE codigo LIKE 'CM-%' AND empresa_id = ?",
                    Integer.class, empresaA));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM categoria_producto WHERE nombre = 'Carga masiva' "
                    + "AND empresa_id = ?", Integer.class, empresaA));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE codigo LIKE 'CM-%' AND empresa_id = ?",
                    Integer.class, empresaB));

            // B sube los mismos códigos con otro precio: no choca con A ni le cambia nada
            var deB = excel(cabecera, new Object[] { "CM-1", "Cable de B", "Carga masiva", unidad, 1, 2, 999 });
            mvc.perform(multipart("/api/productos/carga-masiva").file(deB).header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.creados").value(1))
                    .andExpect(jsonPath("$.actualizados").value(0));
            assertEquals(0, new java.math.BigDecimal("1500").compareTo(jdbc.queryForObject(
                    "SELECT costo_referencia FROM producto WHERE codigo = 'CM-1' AND empresa_id = ?",
                    java.math.BigDecimal.class, empresaA)));
            assertEquals(0, new java.math.BigDecimal("999").compareTo(jdbc.queryForObject(
                    "SELECT costo_referencia FROM producto WHERE codigo = 'CM-1' AND empresa_id = ?",
                    java.math.BigDecimal.class, empresaB)));

            // un archivo de solo precios actualiza el costo y deja lo demás como estaba
            var precios = excel(new String[] { "codigo", "costo_referencia" }, new Object[] { "CM-1", 1750 });
            mvc.perform(multipart("/api/productos/carga-masiva").file(precios).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.actualizados").value(1))
                    .andExpect(jsonPath("$.creados").value(0));
            assertEquals(0, new java.math.BigDecimal("1750").compareTo(jdbc.queryForObject(
                    "SELECT costo_referencia FROM producto WHERE codigo = 'CM-1' AND empresa_id = ?",
                    java.math.BigDecimal.class, empresaA)));
            assertEquals("Cable de carga", jdbc.queryForObject(
                    "SELECT nombre FROM producto WHERE codigo = 'CM-1' AND empresa_id = ?", String.class, empresaA));

            // todo o nada: con una fila mala no se guarda ni la buena
            var conError = excel(cabecera, new Object[] { "CM-3", "Bueno", "Carga masiva", unidad, 1, 2, 10 },
                    new Object[] { "CM-4", "Malo", "Carga masiva", "NOEXISTE", 1, 2, 10 });
            mvc.perform(multipart("/api/productos/carga-masiva").file(conError).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(false))
                    .andExpect(jsonPath("$.errores[0].fila").value(3));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE codigo IN ('CM-3', 'CM-4')",
                    Integer.class));

            mvc.perform(multipart("/api/productos/carga-masiva").file(deA)
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM producto WHERE codigo LIKE 'CM-%'");
            jdbc.update("DELETE FROM categoria_producto WHERE nombre = 'Carga masiva'");
        }
    }

    @Test
    void laReordenSugiereSoloLoDeLaEmpresaYElBorradorNoCompraNada() throws Exception {
        Long centroA = centroDe(empresaA);
        Long centroUsuarioA = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA);
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        String json = MediaType.APPLICATION_JSON_VALUE;
        try {
            // el stock mínimo enorme deja a los dos productos bajo el mínimo
            jdbc.update("UPDATE producto SET stock_minimo = 1000000, stock_maximo = 2000000 WHERE id IN (?, ?)",
                    productoA, productoB);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);

            String respuesta = mvc.perform(get("/api/reorden/sugerencias").header(HttpHeaders.AUTHORIZATION, solicitanteA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.productoId==" + productoB + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.productoId==" + productoA + ")]").isNotEmpty())
                    .andReturn().getResponse().getContentAsString();
            var nodo = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta).get(0);
            java.math.BigDecimal maximo = new java.math.BigDecimal(nodo.get("stockMaximo").asText());
            java.math.BigDecimal esperado = maximo.subtract(new java.math.BigDecimal(nodo.get("stockActual").asText()))
                    .subtract(new java.math.BigDecimal(nodo.get("enOrdenes").asText()))
                    .subtract(new java.math.BigDecimal(nodo.get("enSolicitudes").asText()));
            assertEquals(0, esperado.compareTo(new java.math.BigDecimal(nodo.get("cantidadSugerida").asText())));
            assertTrue(esperado.signum() > 0);

            mvc.perform(get("/api/reorden/sugerencias").header(HttpHeaders.AUTHORIZATION,
                            token(empresaB, usuarioB, "COMPRADOR")))
                    .andExpect(jsonPath("$[?(@.productoId==" + productoA + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.productoId==" + productoB + ")]").isNotEmpty());

            // el borrador queda en BORRADOR, del solicitante, con la cantidad sugerida
            String borrador = mvc.perform(post("/api/reorden/borrador").header(HttpHeaders.AUTHORIZATION, solicitanteA)
                            .contentType(json).content("{\"fechaRequerida\":\"2096-02-02\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("BORRADOR"))
                    .andExpect(jsonPath("$.lineas[0].productoId").value(productoA))
                    .andReturn().getResponse().getContentAsString();
            var lineas = new com.fasterxml.jackson.databind.ObjectMapper().readTree(borrador).get("lineas");
            assertEquals(1, lineas.size());
            assertEquals(0, esperado.compareTo(new java.math.BigDecimal(lineas.get(0).get("cantidad").asText())));
            // un producto de otra empresa no se puede pedir
            mvc.perform(post("/api/reorden/borrador").header(HttpHeaders.AUTHORIZATION, solicitanteA).contentType(json)
                            .content("{\"fechaRequerida\":\"2096-02-02\",\"productoIds\":[" + productoB + "]}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRODUCTO_SIN_SUGERENCIA"));
        } finally {
            jdbc.update("UPDATE producto SET stock_minimo = 0, stock_maximo = NULL WHERE id IN (?, ?)", productoA, productoB);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('BORRADOR', 'PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroUsuarioA, usuarioA);
        }
    }

    @Test
    void elPlanDeReabastecimientoSoloUsaElConsumoYLosProductosDeLaEmpresa() throws Exception {
        try {
            // la empresa B consume mucho de su producto; la A no debe verlo ni recibir sus avisos
            jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                    + "cantidad, stock_resultante, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_CONSUMO', 900, 0, NOW())",
                    empresaB, productoB, bodegaB, usuarioB);
            mvc.perform(get("/api/reabastecimiento").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoB + ")]").isEmpty())
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoA + ")].consumoDiario").value(0.0));
            mvc.perform(get("/api/reabastecimiento").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoA + ")]").isEmpty())
                    // otras pruebas de esta clase también dejan salidas en B: basta con que tenga consumo
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoB + " && @.consumoDiario >= 10)]").isNotEmpty());
            // los avisos: B apaga un correo; A sigue viendo todos sus avisos activos
            String adminB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(put("/api/config-notificaciones").header(HttpHeaders.AUTHORIZATION, adminB)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"evento\":\"REABASTECIMIENTO_DIARIO\",\"canal\":\"EMAIL\",\"activo\":false}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/config-notificaciones").header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(jsonPath("$[?(@.evento=='REABASTECIMIENTO_DIARIO' && @.canal=='EMAIL')].activo").value(false));
            mvc.perform(get("/api/config-notificaciones").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                    .andExpect(jsonPath("$[?(@.evento=='REABASTECIMIENTO_DIARIO' && @.canal=='EMAIL')].activo").value(true));
            // el tablero del dueño tampoco mezcla empresas
            mvc.perform(get("/api/reportes/tablero").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.masMovidos").isEmpty())
                    .andExpect(jsonPath("$.gastoPorMes.length()").value(12));
            mvc.perform(get("/api/reportes/tablero").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.masMovidos[0].productoId").value(productoB));
            mvc.perform(get("/api/reportes/tablero").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(status().isForbidden());

            // el plazo propio del producto de B no se puede cambiar desde A
            String adminComprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
            mvc.perform(patch("/api/productos/" + productoB + "/plazo").header(HttpHeaders.AUTHORIZATION, adminComprasA)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"plazoEntregaDias\":7,\"diasSeguridad\":1}"))
                    .andExpect(status().isNotFound());
            mvc.perform(patch("/api/productos/" + productoA + "/plazo").header(HttpHeaders.AUTHORIZATION, adminComprasA)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"plazoEntregaDias\":7,\"diasSeguridad\":1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.plazoEntregaDias").value(7));
            mvc.perform(get("/api/reabastecimiento").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoA + ")].plazoEntregaDias").value(7))
                    .andExpect(jsonPath("$.items[?(@.productoId==" + productoA + ")].plazoPropio").value(true));
            assertEquals(null, jdbc.queryForObject("SELECT plazo_entrega_dias FROM producto WHERE id = ?", Integer.class,
                    productoB));
        } finally {
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id = ? AND cantidad = 900", empresaB);
            jdbc.update("DELETE FROM config_notificacion WHERE evento = 'REABASTECIMIENTO_DIARIO'");
            jdbc.update("UPDATE producto SET plazo_entrega_dias = NULL, dias_seguridad = NULL WHERE id IN (?, ?)",
                    productoA, productoB);
        }
    }

    @Test
    void losReportesPorSedeSoloUsanLasBodegasDeEsaSedeYNoAceptanSedesAjenas() throws Exception {
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        Long sedeB = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
        jdbc.update("INSERT INTO sede (empresa_id, nombre) VALUES (?, 'Sede norte')", empresaA);
        Long sedeNorte = jdbc.queryForObject("SELECT MAX(id) FROM sede WHERE empresa_id = ?", Long.class, empresaA);
        jdbc.update("INSERT INTO bodega (empresa_id, sede_id, nombre) VALUES (?, ?, 'Bodega norte')", empresaA, sedeNorte);
        Long bodegaNorte = jdbc.queryForObject("SELECT MAX(id) FROM bodega WHERE sede_id = ?", Long.class, sedeNorte);
        String compradorA = token(empresaA, usuarioA, "COMPRADOR");
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        try {
            // en la sede norte hay 20 en stock y salieron 45
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 20)",
                    empresaA, productoA, bodegaNorte);
            jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                    + "cantidad, stock_resultante, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_CONSUMO', 45, 20, NOW())",
                    empresaA, productoA, bodegaNorte, usuarioA);

            mvc.perform(get("/api/reportes/rotacion?sedeId=" + sedeNorte).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].productoId").value(productoA))
                    .andExpect(jsonPath("$.items[0].salidas").value(45.0))
                    .andExpect(jsonPath("$.items[0].stock").value(20.0));
            // la sede principal no ve lo de la norte
            mvc.perform(get("/api/reportes/rotacion?sedeId=" + sedeA).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].salidas").value(0.0));
            mvc.perform(get("/api/reabastecimiento?sedeId=" + sedeNorte).header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].consumoDiario").value(0.5))
                    .andExpect(jsonPath("$.items[0].stockMinimo").value(0.0));
            mvc.perform(get("/api/reportes/gasto?sedeId=" + sedeNorte).header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ordenes").value(0));
            mvc.perform(get("/api/reportes/tablero?sedeId=" + sedeNorte).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sedeId").value(sedeNorte))
                    .andExpect(jsonPath("$.masMovidos[0].salidas").value(45.0));
            mvc.perform(get("/api/reportes/tablero").header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gastoPorSede").isArray());

            // la sede de la otra empresa no existe para A
            mvc.perform(get("/api/reportes/rotacion?sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reabastecimiento?sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/gasto?sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/tablero?sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isNotFound());
        } finally {
            jdbc.update("DELETE FROM movimiento_inventario WHERE bodega_origen_id = ?", bodegaNorte);
            jdbc.update("DELETE FROM stock_producto_bodega WHERE bodega_id = ?", bodegaNorte);
            jdbc.update("DELETE FROM bodega WHERE id = ?", bodegaNorte);
            jdbc.update("DELETE FROM sede WHERE id = ?", sedeNorte);
        }
    }

    @Test
    void cadaSedeTieneSusLimitesYElPlanSugiereTrasladarDesdeLaQueLeSobra() throws Exception {
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        Long sedeB = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
        jdbc.update("INSERT INTO sede (empresa_id, nombre) VALUES (?, 'Sede sur')", empresaA);
        Long sedeSur = jdbc.queryForObject("SELECT MAX(id) FROM sede WHERE empresa_id = ?", Long.class, empresaA);
        jdbc.update("INSERT INTO bodega (empresa_id, sede_id, nombre) VALUES (?, ?, 'Bodega sur')", empresaA, sedeSur);
        Long bodegaSur = jdbc.queryForObject("SELECT MAX(id) FROM bodega WHERE sede_id = ?", Long.class, sedeSur);
        Long stockPrincipal = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", Long.class, productoA, bodegaA);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        try {
            // la sede sur tiene 500 y no vende; la principal vende 90 en el período y tiene poco
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 500)",
                    empresaA, productoA, bodegaSur);
            jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                    + "cantidad, stock_resultante, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_CONSUMO', 90, 0, NOW())",
                    empresaA, productoA, bodegaA, usuarioA);

            // límites propios de la sede principal
            mvc.perform(put("/api/productos/" + productoA + "/sedes/" + sedeA).header(HttpHeaders.AUTHORIZATION, comprasA)
                            .contentType(json).content("{\"stockMinimo\":40,\"stockMaximo\":200}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.configurado").value(true))
                    .andExpect(jsonPath("$.stockMinimo").value(40.0));
            mvc.perform(get("/api/productos/" + productoA + "/sedes").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.sedeId==" + sedeSur + ")].stock").value(500.0))
                    .andExpect(jsonPath("$[?(@.sedeId==" + sedeB + ")]").isEmpty());

            // el plan de la principal usa su mínimo propio y sugiere traer de la sur antes de comprar
            mvc.perform(get("/api/reabastecimiento?sedeId=" + sedeA).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].stockMinimo").value(40.0))
                    .andExpect(jsonPath("$.items[0].trasladoDesdeSedeId").value(sedeSur))
                    .andExpect(jsonPath("$.items[0].cantidadComprar").value(0.0));
            mvc.perform(get("/api/reabastecimiento/sedes").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.sedeId==" + sedeA + ")].traslados").value(1))
                    .andExpect(jsonPath("$[?(@.sedeId==" + sedeB + ")]").isEmpty());

            // nada de la otra empresa: ni su sede ni su producto
            mvc.perform(put("/api/productos/" + productoA + "/sedes/" + sedeB).header(HttpHeaders.AUTHORIZATION, comprasA)
                            .contentType(json).content("{\"stockMinimo\":1}"))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/productos/" + productoB + "/sedes").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/productos/" + productoA + "/sedes/" + sedeA)
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR"))
                            .contentType(json).content("{\"stockMinimo\":1}"))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id = ? AND cantidad = 90 AND bodega_origen_id = ?",
                    empresaA, bodegaA);
            jdbc.update("DELETE FROM producto_sede WHERE empresa_id = ?", empresaA);
            jdbc.update("DELETE FROM stock_producto_bodega WHERE bodega_id = ?", bodegaSur);
            jdbc.update("DELETE FROM bodega WHERE id = ?", bodegaSur);
            jdbc.update("DELETE FROM sede WHERE id = ?", sedeSur);
            org.junit.jupiter.api.Assertions.assertEquals(stockPrincipal, jdbc.queryForObject(
                    "SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?",
                    Long.class, productoA, bodegaA));
        }
    }

    @Test
    void elPedidoInternoSoloLoVeCompraYNuncaCruzaDeEmpresa() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        String compradorA = token(empresaA, usuarioA2, "COMPRADOR");
        try {
            // cualquiera de la empresa pide; compras recibe el aviso
            String creado = mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":12}],\"nota\":\"para la obra\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.consecutivo").value(org.hamcrest.Matchers.startsWith("PED-")))
                    .andReturn().getResponse().getContentAsString();
            long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(creado).get("id").asLong();
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"descripcion\":\"Guantes de carnaza talla L\"}]}"))
                    .andExpect(status().isCreated());
            // no se puede pedir sin decir qué, ni un producto de otra empresa
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"cantidad\":3}]}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoB + "}]}"))
                    .andExpect(status().isNotFound());

            // compras ve todos; la otra empresa no ve ninguno ni puede responderlo
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(2));
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR")))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            // spec 040: el panel "Requiere tu atención" cuenta los pendientes con este mismo listado (una fila basta)
            mvc.perform(get("/api/pedidos-internos?estado=PENDIENTE&size=1").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2));
            mvc.perform(get("/api/pedidos-internos?estado=PENDIENTE&size=1")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR")))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR"))
                            .contentType(json).content("{\"estado\":\"ATENDIDO\"}"))
                    .andExpect(status().isNotFound());
            // quien no es de compras no responde
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"estado\":\"ATENDIDO\"}"))
                    .andExpect(status().isForbidden());
            // el Dueño (V59) sí toma el pedido; el de otra empresa sigue sin poder
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA"))
                            .contentType(json).content("{\"estado\":\"EN_GESTION\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("EN_GESTION"));
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA"))
                            .contentType(json).content("{\"estado\":\"ATENDIDO\"}"))
                    .andExpect(status().isNotFound());

            // descartar exige explicar; atendido queda cerrado y le llega el aviso a quien pidió
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content("{\"estado\":\"DESCARTADO\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("RESPUESTA_REQUERIDA"));
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content("{\"estado\":\"ATENDIDO\",\"respuesta\":\"Se trasladaron 12 desde la sede sur\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("ATENDIDO"));
            mvc.perform(patch("/api/pedidos-internos/" + id).header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content("{\"estado\":\"EN_GESTION\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PEDIDO_CERRADO"));
            org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion "
                    + "WHERE usuario_id = ? AND evento = 'PEDIDO_INTERNO_RESPONDIDO'", Integer.class, usuarioA));
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento IN ('PEDIDO_INTERNO', 'PEDIDO_INTERNO_RESPONDIDO')");
            jdbc.update("DELETE FROM pedido_interno WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }


    /**
     * Crea un producto extra en la empresa de la prueba.
     *
     * @param empresa empresa dueña
     * @param codigo  código
     * @param nombre  nombre
     * @return id del producto
     */
    private Long productoExtra(Long empresa, String codigo, String nombre) {
        return EmpresaContexto.como(empresa, () -> {
            Producto p = new Producto();
            p.setCodigo(codigo);
            p.setNombre(nombre);
            p.setCategoria(categorias.findAll().get(0));
            p.setUnidadMedida(unidades.findAll().get(0));
            return productos.save(p).getId();
        });
    }

    @Test
    void elPedidoConVariasLineasValidaYNoCruzaDeEmpresa() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        String compradorA = token(empresaA, usuarioA2, "COMPRADOR");
        Long productoA2 = productoExtra(empresaA, "P-LIN2", "Breaker de la empresa A");
        try {
            String creado = mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":5},"
                                    + "{\"productoId\":" + productoA2 + ",\"cantidad\":2},"
                                    + "{\"descripcion\":\"Guantes de carnaza\"}]}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.lineas.length()").value(3))
                    .andExpect(jsonPath("$.lineas[0].productoId").value(productoA))
                    .andExpect(jsonPath("$.lineas[1].productoId").value(productoA2))
                    .andExpect(jsonPath("$.lineas[2].descripcion").value("Guantes de carnaza"))
                    .andReturn().getResponse().getContentAsString();
            long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(creado).get("id").asLong();
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM pedido_interno_linea WHERE pedido_interno_id = ?",
                    Integer.class, id));
            // las columnas viejas del pedido quedan sin uso
            assertNull(jdbc.queryForObject("SELECT producto_id FROM pedido_interno WHERE id = ?", Long.class, id));

            // un producto de B en cualquier línea de A es 404; sin líneas, repetido o con más de 20 es 400
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + "},{\"productoId\":"
                                    + productoB + "}]}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[]}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + "},{\"productoId\":"
                                    + productoA + "}]}"))
                    .andExpect(status().isBadRequest());
            StringBuilder veintiuna = new StringBuilder("{\"lineas\":[");
            for (int i = 0; i < 21; i++) {
                veintiuna.append(i == 0 ? "" : ",").append("{\"descripcion\":\"Cosa ").append(i).append("\"}");
            }
            mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content(veintiuna + "]}"))
                    .andExpect(status().isBadRequest());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pedido_interno WHERE empresa_id = ?",
                    Integer.class, empresaA));

            // el listado trae las líneas para compras de A; B no ve el pedido ni sus líneas
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(jsonPath("$.contenido[0].lineas.length()").value(3));
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR")))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            assertTrue(EmpresaContexto.como(empresaB, () -> pedidosInternos.findById(id)).isEmpty());
            assertTrue(EmpresaContexto.como(empresaA, () -> pedidosInternos.findById(id)).isPresent());

            // la tabla de líneas no admite un producto repetido, pero sí varias descripciones
            assertThrows(org.springframework.dao.DuplicateKeyException.class, () -> jdbc.update(
                    "INSERT INTO pedido_interno_linea (pedido_interno_id, producto_id, orden) VALUES (?, ?, 9)", id, productoA));
            jdbc.update("INSERT INTO pedido_interno_linea (pedido_interno_id, descripcion, orden) VALUES (?, 'Otra', 8)", id);
            jdbc.update("INSERT INTO pedido_interno_linea (pedido_interno_id, descripcion, orden) VALUES (?, 'Otra', 9)", id);
            assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update(
                    "INSERT INTO pedido_interno_linea (pedido_interno_id, orden) VALUES (?, 10)", id));
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento IN ('PEDIDO_INTERNO', 'PEDIDO_INTERNO_RESPONDIDO')");
            jdbc.update("DELETE FROM pedido_interno WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM producto WHERE id = ?", productoA2);
        }
    }

    @Test
    void laMigracionV62CopiaCadaPedidoViejoAUnaLinea() throws Exception {
        // se simula el esquema anterior: pedidos con producto o descripción y sin líneas; luego se corre la copia de V62
        String sql = new String(new org.springframework.core.io.ClassPathResource(
                "db/migration/V62__pedido_interno_linea.sql").getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(INSERT INTO pedido_interno_linea.*?;)",
                java.util.regex.Pattern.DOTALL).matcher(sql);
        assertTrue(m.find());
        try {
            jdbc.update("INSERT INTO pedido_interno (empresa_id, consecutivo, usuario_id, producto_id, cantidad, nota) "
                    + "VALUES (?, 'PED-VIEJO1', ?, ?, 7, 'viejo')", empresaA, usuarioA, productoA);
            jdbc.update("INSERT INTO pedido_interno (empresa_id, consecutivo, usuario_id, descripcion) "
                    + "VALUES (?, 'PED-VIEJO2', ?, 'Guantes viejos')", empresaA, usuarioA);
            jdbc.update(m.group(1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pedido_interno_linea l JOIN pedido_interno p "
                    + "ON p.id = l.pedido_interno_id WHERE p.consecutivo = 'PED-VIEJO1' AND l.producto_id = ? "
                    + "AND l.cantidad = 7", Integer.class, productoA));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pedido_interno_linea l JOIN pedido_interno p "
                    + "ON p.id = l.pedido_interno_id WHERE p.consecutivo = 'PED-VIEJO2' "
                    + "AND l.descripcion = 'Guantes viejos'", Integer.class));
        } finally {
            jdbc.update("DELETE FROM pedido_interno WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void laBusquedaDeProductosPoneAntesLosQueEmpiezanPorElTexto() throws Exception {
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        Long contiene = productoExtra(empresaA, "ZZ-9", "Alambre para cable");
        Long empieza = productoExtra(empresaA, "CAB-9", "Zapata");
        try {
            // "cab": CAB-9 (código) y "Cable de la empresa A" (nombre) empiezan por el texto; "Alambre para cable" solo lo contiene
            mvc.perform(get("/api/productos").param("texto", "cab").header(HttpHeaders.AUTHORIZATION, almacenA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido.length()").value(3))
                    .andExpect(jsonPath("$.contenido[2].nombre").value("Alambre para cable"));
        } finally {
            jdbc.update("DELETE FROM producto WHERE id IN (?, ?)", contiene, empieza);
        }
    }
    @Test
    void crearLaSolicitudDesdeUnPedidoNoCruzaDeEmpresaYLaConsultaPorSolicitudFiltra() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        Long centroOriginal2 = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA2);
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        String compradorA = token(empresaA, usuarioA2, "COMPRADOR");
        String cuerpo = "{\"motivo\":\"Pedido interno PED\",\"fechaRequerida\":\"2099-01-15\",\"lineas\":[{\"productoId\":"
                + productoA + ",\"unidadMedidaId\":" + unidad + ",\"cantidad\":5}]}";
        try {
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA2);
            String creado = mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":5}]}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long pedido = new com.fasterxml.jackson.databind.ObjectMapper().readTree(creado).get("id").asLong();

            // la otra empresa no puede crear una solicitud desde un pedido ajeno (404) y quien no gestiona pedidos recibe 403
            mvc.perform(post("/api/pedidos-internos/" + pedido + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "COMPRADOR"))
                            .contentType(json).content(cuerpo.replace("\"productoId\":" + productoA, "\"productoId\":" + productoB)))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/pedidos-internos/" + pedido + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, almacenA).contentType(json).content(cuerpo))
                    .andExpect(status().isForbidden());
            org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM solicitud_compra WHERE motivo = 'Pedido interno PED'", Integer.class));

            // compras (COMPRADOR, V61) la crea: Borrador a su nombre, pedido ligado y en gestión
            String sol = mvc.perform(post("/api/pedidos-internos/" + pedido + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json).content(cuerpo))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("BORRADOR"))
                    .andExpect(jsonPath("$.usuarioSolicitanteId").value(usuarioA2))
                    .andReturn().getResponse().getContentAsString();
            long solicitudId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(sol).get("id").asLong();
            String consecutivo = new com.fasterxml.jackson.databind.ObjectMapper().readTree(sol).get("consecutivo").asText();
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(jsonPath("$.contenido[0].estado").value("EN_GESTION"))
                    .andExpect(jsonPath("$.contenido[0].solicitudId").value(solicitudId))
                    .andExpect(jsonPath("$.contenido[0].solicitudConsecutivo").value(consecutivo));
            mvc.perform(post("/api/pedidos-internos/" + pedido + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json).content(cuerpo))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PEDIDO_CON_SOLICITUD"));

            // la consulta por solicitud solo ve los pedidos de la empresa de la sesión
            org.junit.jupiter.api.Assertions.assertEquals(1, EmpresaContexto.como(empresaA, () -> pedidosInternos
                    .findBySolicitudCompraIdAndEstadoIn(solicitudId,
                            List.of(com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno.EN_GESTION)).size()));
            org.junit.jupiter.api.Assertions.assertEquals(0, EmpresaContexto.como(empresaB, () -> pedidosInternos
                    .findBySolicitudCompraIdAndEstadoIn(solicitudId,
                            List.of(com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno.EN_GESTION)).size()));

            // al cancelar la solicitud el pedido vuelve a pendiente y desligado
            mvc.perform(post("/api/solicitudes/" + solicitudId + "/cancelar").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(jsonPath("$.contenido[0].estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.contenido[0].solicitudId").doesNotExist())
                    .andExpect(jsonPath("$.contenido[0].respuesta").value(
                            org.hamcrest.Matchers.startsWith("La solicitud " + consecutivo + " fue cancelada")));
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento IN ('PEDIDO_INTERNO', 'PEDIDO_INTERNO_RESPONDIDO')");
            jdbc.update("DELETE FROM pedido_interno WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroOriginal2, usuarioA2);
        }
    }

    @Test
    void elDuenoCreaEditaYEnviaDesdeUnPedidoYElCompradorCancela() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        Long centroDueno = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA);
        Long centroComprador = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioA2);
        String almacenA = token(empresaA, usuarioA, "ALMACENISTA");
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String compradorA = token(empresaA, usuarioA2, "COMPRADOR");
        String cuerpo = "{\"motivo\":\"Pedido interno del Dueño\",\"fechaRequerida\":\"2099-01-15\",\"lineas\":[{\"productoId\":"
                + productoA + ",\"unidadMedidaId\":" + unidad + ",\"cantidad\":5}]}";
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        try {
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id IN (?, ?)", centroA, usuarioA, usuarioA2);
            long[] pedidos = new long[2];
            for (int i = 0; i < 2; i++) {
                pedidos[i] = om.readTree(mvc.perform(post("/api/pedidos-internos").header(HttpHeaders.AUTHORIZATION, almacenA)
                                .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":5}]}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            }
            // el Dueño (sin ser SOLICITANTE) crea la solicitud desde el pedido, la edita y la envía
            long solDueno = om.readTree(mvc.perform(post("/api/pedidos-internos/" + pedidos[0] + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json).content(cuerpo))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("BORRADOR"))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/solicitudes/" + solDueno).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(cuerpo.replace("\"cantidad\":5", "\"cantidad\":6")))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/solicitudes/" + solDueno + "/enviar").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk());
            // el comprador crea otra y la cancela: el pedido vuelve a pendiente
            long solComprador = om.readTree(mvc.perform(post("/api/pedidos-internos/" + pedidos[1] + "/solicitud")
                            .header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json).content(cuerpo))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/solicitudes/" + solComprador + "/cancelar").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk());
            org.junit.jupiter.api.Assertions.assertEquals("PENDIENTE", jdbc.queryForObject(
                    "SELECT estado FROM pedido_interno WHERE id = ?", String.class, pedidos[1]));
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento IN ('PEDIDO_INTERNO', 'PEDIDO_INTERNO_RESPONDIDO', "
                    + "'SOLICITUD_PENDIENTE_APROBACION', 'SOLICITUD_APROBADA')");
            jdbc.update("DELETE FROM pedido_interno WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroDueno, usuarioA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroComprador, usuarioA2);
        }
    }

    @Test
    void losPreciosDeVentaSonDeCadaEmpresaYSoloLosFijaElDueno() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        Long costoAntes = null;
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 7000 WHERE id = ?", productoA);
            // cada empresa tiene su lista General (la crea la migración o el primer uso)
            String listas = mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            long generalA = new com.fasterxml.jackson.databind.ObjectMapper().readTree(listas).get(0).get("id").asLong();
            String listasB = mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION,
                    token(empresaB, usuarioB, "ADMIN_SISTEMA"))).andReturn().getResponse().getContentAsString();
            long generalB = new com.fasterxml.jackson.databind.ObjectMapper().readTree(listasB).get(0).get("id").asLong();

            // un producto sin impuesto se marca; al asignarle IVA 19 % el margen se mide sobre la base
            mvc.perform(get("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.filas[?(@.productoId==" + productoA + ")].alertas[*]",
                            org.hamcrest.Matchers.hasItem("SIN_IMPUESTO")));
            String impuestos = mvc.perform(get("/api/ventas/impuestos").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString();
            long iva19 = 0;
            for (var t : new com.fasterxml.jackson.databind.ObjectMapper().readTree(impuestos)) {
                if ("IVA19".equals(t.get("codigo").asText())) {
                    iva19 = t.get("id").asLong();
                }
            }
            mvc.perform(put("/api/ventas/productos/" + productoA).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"tarifaImpuestoId\":" + iva19 + ",\"vendible\":true,\"precioIncluyeImpuesto\":true}"))
                    .andExpect(status().isOk());

            // IVA incluido 19 %: 11.900 => base 10.000, margen 3.000 sobre costo 7.000 = 30 %
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":11900}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.base").value(10000.0))
                    .andExpect(jsonPath("$.margenPct").value(30.0));
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":12500,\"motivo\":\"alza\"}"))
                    .andExpect(status().isOk());
            // el historial conserva los dos: el anterior cerrado y el nuevo vigente
            mvc.perform(get("/api/ventas/precios/historial?listaId=" + generalA + "&productoId=" + productoA)
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].precio").value(12500.0))
                    .andExpect(jsonPath("$[0].vigenteHasta").doesNotExist())
                    .andExpect(jsonPath("$[1].vigenteHasta").exists());
            mvc.perform(get("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.conPrecio").value(1))
                    .andExpect(jsonPath("$.filas[?(@.productoId==" + productoB + ")]").isEmpty());

            // el jefe de compras solo fija precios si el dueño se lo delegó
            String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
            String body = "{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":13000}";
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json).content(body))
                    .andExpect(status().isForbidden());
            jdbc.update("UPDATE empresa SET precios_delegados_compras = 1 WHERE id = ?", empresaA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json).content(body))
                    .andExpect(status().isOk());
            // el comprador no ve costos ni márgenes
            mvc.perform(get("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(status().isForbidden());

            // nada cruza de empresa: ni la lista ni el producto de la otra
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalB + ",\"productoId\":" + productoA + ",\"precio\":1}"))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoB + ",\"precio\":1}"))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/ventas/precios?listaId=" + generalB).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
        } finally {
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE empresa SET precios_delegados_compras = 0 WHERE id = ?", empresaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, tarifa_impuesto_id = NULL WHERE id = ?", productoA);
        }
    }

    @Test
    void elCatalogoDeVentaTienePrecioPorUnidadUnSoloVigenteYUnaBusquedaSinCostos() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA, "CAJERO");
        Long unidadProducto = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        // una unidad que se convierte a la del producto (misma magnitud) y otra que mide otra cosa
        List<Long> convertibles = jdbc.queryForList("SELECT id FROM unidad_medida WHERE activo = 1 AND id <> ? "
                + "AND magnitud = (SELECT magnitud FROM unidad_medida WHERE id = ?) ORDER BY id", Long.class,
                unidadProducto, unidadProducto);
        List<Long> incompatibles = jdbc.queryForList("SELECT id FROM unidad_medida WHERE activo = 1 "
                + "AND magnitud <> (SELECT magnitud FROM unidad_medida WHERE id = ?) ORDER BY id", Long.class, unidadProducto);
        assertFalse(convertibles.isEmpty(), "la prueba necesita una unidad convertible a la del producto");
        Long caja = convertibles.get(0);
        String codigoCaja = jdbc.queryForObject("SELECT codigo FROM unidad_medida WHERE id = ?", String.class, caja);
        String codigoProducto = jdbc.queryForObject("SELECT codigo FROM producto WHERE id = ?", String.class, productoA);
        String listas = mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long generalA = new com.fasterxml.jackson.databind.ObjectMapper().readTree(listas).get(0).get("id").asLong();
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000, codigo_barras = '7701234567890' WHERE id = ?", productoA);

            // V31: módulos nuevos en sus planes y roles de venta en el catálogo
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM plan_modulo pm JOIN plan p ON p.id = pm.plan_id "
                    + "WHERE pm.modulo_codigo = 'CAJA' AND p.codigo IN ('PROFESIONAL', 'EMPRESARIAL')", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM plan_modulo pm JOIN plan p ON p.id = pm.plan_id "
                    + "WHERE pm.modulo_codigo = 'CARTERA'", Integer.class));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM rol WHERE codigo IN ('SUPERVISOR_VENTAS', 'VENDEDOR')",
                    Integer.class));

            // precio en la unidad del producto y otro en la unidad convertible (D9): dos vigentes que no se pisan
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":1500}"))
                    .andExpect(status().isOk());
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":15000,"
                                    + "\"precioMinimo\":14000,\"unidadMedidaId\":" + caja + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.precio").value(1500.0))
                    .andExpect(jsonPath("$.otrasUnidades[0].unidad").value(codigoCaja))
                    .andExpect(jsonPath("$.otrasUnidades[0].precio").value(15000.0));
            mvc.perform(get("/api/ventas/precios/historial?listaId=" + generalA + "&productoId=" + productoA
                            + "&unidadMedidaId=" + caja).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].precio").value(15000.0));
            if (!incompatibles.isEmpty()) {
                mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                                .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":1,"
                                        + "\"unidadMedidaId\":" + incompatibles.get(0) + "}"))
                        .andExpect(status().isConflict())
                        .andExpect(jsonPath("$.codigo").value("UNIDADES_INCOMPATIBLES"));
            }

            // dos personas fijan a la vez el primer precio en otra lista: nunca quedan dos vigentes
            String mayorista = mvc.perform(post("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Mayorista prueba\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long listaMayorista = new com.fasterxml.jackson.databind.ObjectMapper().readTree(mayorista).get("id").asLong();
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> respuestas = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int precio = 1300 + i;
                respuestas.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA)
                                    .contentType(json).content("{\"listaId\":" + listaMayorista + ",\"productoId\":"
                                            + productoA + ",\"precio\":" + precio + "}"))
                            .andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            List<Integer> estados = new java.util.ArrayList<>();
            for (var r : respuestas) {
                estados.add(r.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertTrue(estados.contains(200), "al menos uno fija el precio: " + estados);
            assertTrue(estados.stream().allMatch(s -> s == 200 || s == 409), "solo 200 o 409: " + estados);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM precio_producto WHERE lista_precio_id = ? "
                    + "AND producto_id = ? AND vigente_hasta IS NULL", Integer.class, listaMayorista, productoA));

            // búsqueda para vender: el cajero encuentra por código de barras, sin costos ni precio mínimo
            mvc.perform(get("/api/ventas/productos?q=7701234567890&bodegaId=" + bodegaA)
                            .header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].productoId").value(productoA))
                    .andExpect(jsonPath("$[0].precio").value(1500.0))
                    .andExpect(jsonPath("$[0].otrasUnidades[0].precio").value(15000.0))
                    .andExpect(jsonPath("$[0].costo").doesNotExist())
                    .andExpect(jsonPath("$[0].precioMinimo").doesNotExist())
                    .andExpect(jsonPath("$[0].otrasUnidades[0].precioMinimo").doesNotExist());
            mvc.perform(get("/api/ventas/productos?q=" + codigoProducto).header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA, "VENDEDOR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].productoId").value(productoA));
            // ni la bodega ni el producto de A existen para B
            mvc.perform(get("/api/ventas/productos?q=7701234567890&bodegaId=" + bodegaB)
                            .header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/ventas/productos?q=7701234567890")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            // spec 027: categorías para vender con su conteo y productos por categoría, sin cruzar empresas
            Long categoriaA = jdbc.queryForObject("SELECT categoria_producto_id FROM producto WHERE id = ?", Long.class,
                    productoA);
            mvc.perform(get("/api/ventas/categorias").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + categoriaA + ")].productos").value(org.hamcrest.Matchers.hasItem(
                            org.hamcrest.Matchers.greaterThanOrEqualTo(1))));
            mvc.perform(get("/api/ventas/productos?categoriaId=" + categoriaA).header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.productoId==" + productoA + ")].precio").value(org.hamcrest.Matchers.hasItem(1500.0)));
            mvc.perform(get("/api/ventas/productos?q=" + codigoProducto + "&categoriaId=" + categoriaA)
                            .header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$[0].productoId").value(productoA));
            mvc.perform(get("/api/ventas/productos").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isBadRequest());
            String cajeroB = token(empresaB, usuarioB, "CAJERO");
            mvc.perform(get("/api/ventas/categorias").header(HttpHeaders.AUTHORIZATION, cajeroB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + categoriaA + ")]").isEmpty());
            mvc.perform(get("/api/ventas/productos?categoriaId=" + categoriaA).header(HttpHeaders.AUTHORIZATION, cajeroB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            // spec 026: proveedor al vuelo (solo el nombre) y producto completo; un proveedor de B no sirve en A
            String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
            String comprasB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
            long proveedorA026 = new com.fasterxml.jackson.databind.ObjectMapper().readTree(mvc.perform(post("/api/proveedores")
                            .header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json).content("{\"razonSocial\":\"Fuga 026 A\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("HABILITADO"))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            long proveedorB026 = new com.fasterxml.jackson.databind.ObjectMapper().readTree(mvc.perform(post("/api/proveedores")
                            .header(HttpHeaders.AUTHORIZATION, comprasB).contentType(json).content("{\"razonSocial\":\"Fuga 026 B\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            Long unidadA = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
            String nuevo026 = "{\"codigo\":\"FUGA-026\",\"nombre\":\"Producto 026\",\"categoriaId\":" + categoriaA
                    + ",\"unidadMedidaId\":" + unidadA + ",\"stockMinimo\":1,\"stockMaximo\":5,\"costoReferencia\":1000,"
                    + "\"proveedorReferenciaId\":%d}";
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json)
                            .content(nuevo026.formatted(proveedorB026)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PROVEEDOR_INVALIDO"));
            long producto026 = new com.fasterxml.jackson.databind.ObjectMapper().readTree(mvc.perform(post("/api/productos")
                            .header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json).content(nuevo026.formatted(proveedorA026)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.proveedorReferencia").value("Fuga 026 A"))
                    .andExpect(jsonPath("$.costoReferenciaFecha").exists())
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            // V64: el Dueño crea productos; sin PRODUCTO_GESTIONAR (almacén) recibe 403
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA"))
                            .contentType(json).content(nuevo026.replace("FUGA-026", "FUGA-064").formatted(proveedorA026)))
                    .andExpect(status().isCreated());
            jdbc.update("DELETE FROM producto WHERE codigo = ?", "FUGA-064"); // no contamina otras pruebas
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ALMACENISTA"))
                            .contentType(json).content(nuevo026.replace("FUGA-026", "FUGA-065").formatted(proveedorA026)))
                    .andExpect(status().isForbidden());
            // D17: con más stock que el máximo, el producto sale en "sobre el máximo" de A y nunca en B
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 9)",
                    empresaA, producto026, bodegaA);
            mvc.perform(get("/api/productos/sobre-maximo").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(jsonPath("$[?(@.id==" + producto026 + ")].sobreStockMaximo").value(org.hamcrest.Matchers.hasItem(true)));
            mvc.perform(get("/api/productos/sobre-maximo").header(HttpHeaders.AUTHORIZATION, comprasB))
                    .andExpect(jsonPath("$[?(@.id==" + producto026 + ")]").isEmpty());
            jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id = ?", producto026);
            jdbc.update("DELETE FROM producto WHERE id = ?", producto026);
            jdbc.update("DELETE FROM proveedor WHERE id IN (?, ?)", proveedorA026, proveedorB026);
            // el cajero busca, pero no ve márgenes ni fija precios
            mvc.perform(get("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());

            // carga por Excel: todo o nada
            String[] cabecera = { "codigo", "lista", "unidad", "precio", "precio_minimo", "motivo" };
            var conError = excel(cabecera, new Object[] { codigoProducto, "General", null, 1600, null, "alza" },
                    new Object[] { "NO-EXISTE", "General", null, 10, null, null });
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile(
                            "archivo", "precios.xlsx", conError.getContentType(), conError.getBytes()))
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(false))
                    .andExpect(jsonPath("$.errores[0].fila").value(3));
            assertEquals(0, new java.math.BigDecimal("1500").compareTo(jdbc.queryForObject("SELECT precio FROM precio_producto "
                    + "WHERE lista_precio_id = ? AND producto_id = ? AND unidad_medida_id = ? AND vigente_hasta IS NULL",
                    java.math.BigDecimal.class, generalA, productoA, unidadProducto)));
            var bueno = excel(cabecera, new Object[] { codigoProducto, "General", codigoCaja, 16000, 15500, null });
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile(
                            "archivo", "precios.xlsx", bueno.getContentType(), bueno.getBytes()))
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(true))
                    .andExpect(jsonPath("$.precios").value(1));
            assertEquals(0, new java.math.BigDecimal("16000").compareTo(jdbc.queryForObject("SELECT precio FROM precio_producto "
                    + "WHERE lista_precio_id = ? AND producto_id = ? AND unidad_medida_id = ? AND vigente_hasta IS NULL",
                    java.math.BigDecimal.class, generalA, productoA, caja)));
            // el jefe de compras sin delegación no carga precios
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile(
                            "archivo", "precios.xlsx", bueno.getContentType(), bueno.getBytes()))
                            .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM lista_precio WHERE empresa_id = ? AND nombre = 'Mayorista prueba'", empresaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, codigo_barras = NULL WHERE id = ?", productoA);
        }
    }

    @Test
    void losClientesSonDeCadaEmpresaYElConsumidorFinalNoSeToca() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String cajeroA = token(empresaA, usuarioA, "CAJERO");
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroB = token(empresaB, usuarioB, "CAJERO");
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        try {
            // V32 sembró un consumidor final por empresa; si falta (empresa nueva), la primera consulta lo crea
            jdbc.update("DELETE FROM cliente WHERE empresa_id = ? AND es_consumidor_final = 1", empresaB);
            mvc.perform(get("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[0].esConsumidorFinal").value(true));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM cliente WHERE empresa_id = ? AND es_consumidor_final = 1",
                    Integer.class, empresaB));
            long consumidorA = lector.readTree(mvc.perform(get("/api/clientes/consumidor-final")
                            .header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();

            // el cajero crea un cliente; el contacto exige autorización de datos
            String sinAutorizar = "{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1.020.304.050\",\"nombre\":\"Ana Pérez\","
                    + "\"telefono\":\"3001234567\"}";
            mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(sinAutorizar))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("AUTORIZACION_DATOS_REQUERIDA"));
            String ana = mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(sinAutorizar.replace("}", ",\"aceptaDatos\":true}")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.numeroDocumento").value("1020304050"))
                    .andExpect(jsonPath("$.aceptaDatosEn").exists())
                    .andReturn().getResponse().getContentAsString();
            long anaId = lector.readTree(ana).get("id").asLong();
            // el mismo documento no se repite en A, pero B sí puede tenerlo
            mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1020304050\",\"nombre\":\"Otra\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CLIENTE_DUPLICADO"));
            mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroB).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1020304050\",\"nombre\":\"Ana en B\"}"))
                    .andExpect(status().isCreated());
            // NIT con dígito de verificación equivocado
            mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipoDocumento\":\"NIT\",\"numeroDocumento\":\"800197268-5\",\"nombre\":\"Taller\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("DOCUMENTO_INVALIDO"));

            // el cupo y el plazo solo los fijan el dueño o el supervisor de ventas
            String conCupo = "{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1020304050\",\"nombre\":\"Ana Pérez\","
                    + "\"telefono\":\"3001234567\",\"cupoCredito\":500000,\"plazoDias\":30}";
            mvc.perform(put("/api/clientes/" + anaId).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(conCupo))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/clientes/" + anaId).header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA, "SUPERVISOR_VENTAS")).contentType(json).content(conCupo))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cupoCredito").value(500000.0))
                    .andExpect(jsonPath("$.plazoDias").value(30));
            // el cajero edita el nombre sin tocar el cupo (vacío = se conserva)
            mvc.perform(put("/api/clientes/" + anaId).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1020304050\",\"nombre\":\"Ana María Pérez\","
                                    + "\"telefono\":\"3001234567\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cupoCredito").value(500000.0));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'CLIENTE_CUPO_CAMBIAR' "
                    + "AND entidad_id = ?", Integer.class, empresaA, anaId) >= 1);

            // el consumidor final no se edita
            mvc.perform(put("/api/clientes/" + consumidorA).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"1234\",\"nombre\":\"X\",\"activo\":false}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CONSUMIDOR_FINAL"));

            // búsqueda por documento o nombre, sin cruzar de empresa
            mvc.perform(get("/api/clientes?q=1020").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[0].nombre").value("Ana María Pérez"));
            mvc.perform(get("/api/clientes?q=ana%20mar").header(HttpHeaders.AUTHORIZATION, cajeroB))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/clientes/" + anaId).header(HttpHeaders.AUTHORIZATION, cajeroB))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/clientes/" + anaId).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA"))
                            .contentType(json).content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"999999\",\"nombre\":\"X\"}"))
                    .andExpect(status().isNotFound());

            // el auditor lee pero no crea; la exportación es solo para dueño y auditoría
            mvc.perform(get("/api/clientes").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR")))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "AUDITOR"))
                            .contentType(json).content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"55555\",\"nombre\":\"X\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/exportaciones/clientes?formato=xlsx").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/exportaciones/clientes?formato=xlsx").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk());
            // el supervisor de ventas lee las listas de precios (para elegir la del cliente), pero no los precios
            mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "SUPERVISOR_VENTAS")))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "SUPERVISOR_VENTAS")))
                    .andExpect(status().isForbidden());
            // un comprador (sin rol de venta) no ve clientes
            mvc.perform(get("/api/clientes").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "COMPRADOR")))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM cliente WHERE empresa_id IN (?, ?) AND es_consumidor_final = 0", empresaA, empresaB);
        }
    }

    // ------------------------------------------------------------------ spec 066: prearqueo a ciegas y arqueo final

    /** Borra lo que dejan el prearqueo y los soportes (spec 066): hijos primero, antes de borrar los turnos. */
    private void limpiarArqueos() {
        jdbc.update("DELETE FROM turno_arqueo_medio WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        jdbc.update("DELETE FROM turno_arqueo_intento WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        jdbc.update("DELETE FROM turno_arqueo_soporte WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        jdbc.update("DELETE FROM documento WHERE empresa_id IN (?, ?) AND entidad_tipo = 'TURNO_CAJA'", empresaA, empresaB);
    }

    /**
     * Falla si el árbol JSON lleva un número fuera de los tres permitidos o un texto con dígitos o con "$": el semáforo
     * del prearqueo no puede mostrar dinero (spec 066).
     *
     * @param nodo      parte del árbol que se revisa
     * @param ruta      nombre del campo, para el mensaje
     * @param permitidos campos numéricos permitidos
     */
    private static void sinMontos(com.fasterxml.jackson.databind.JsonNode nodo, String ruta, Set<String> permitidos) {
        if (nodo.isNumber()) {
            assertTrue(permitidos.contains(ruta), "número inesperado en " + ruta + ": " + nodo);
        } else if (nodo.isTextual()) {
            assertFalse(nodo.asText().matches(".*[\\d$].*"), "texto con dinero en " + ruta + ": " + nodo.asText());
        } else if (nodo.isArray()) {
            nodo.forEach(hijo -> sinMontos(hijo, ruta, permitidos));
        } else if (nodo.isObject()) {
            nodo.fieldNames().forEachRemaining(campo -> sinMontos(nodo.get(campo), campo, permitidos));
        }
    }

    /**
     * Spec 066: el prearqueo es a ciegas (el semáforo no lleva montos), con tres intentos contados en la base, el
     * turno en arqueo no mueve dinero, el arqueo final guarda lo de siempre, el supervisor recuenta sin cambiar la
     * diferencia y nada cruza entre empresas, por tabla y por endpoint.
     */
    @Test
    void elPrearqueoEsCiegoLimitadoYNoCruzaEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String otroCajero = token(empresaA, usuarioA, "CAJERO");
        String supervisorA = token(empresaA, usuarioA, "SUPERVISOR_VENTAS");
        Set<String> numeros = Set.of("turnoId", "intento", "recuentosRestantes");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        Long sedeB = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
        String insertarCaja = "INSERT INTO caja (empresa_id, sede_id, bodega_id, nombre, prefijo_consecutivo) VALUES (?, ?, ?, ?, ?)";
        jdbc.update(insertarCaja, empresaA, sedeA, bodegaA, "Caja 066 uno", "Q661");
        jdbc.update(insertarCaja, empresaA, sedeA, bodegaA, "Caja 066 dos", "Q662");
        jdbc.update(insertarCaja, empresaB, sedeB, bodegaB, "Caja 066 B", "Q66B");
        Long caja1 = jdbc.queryForObject("SELECT id FROM caja WHERE empresa_id = ? AND prefijo_consecutivo = 'Q661'", Long.class, empresaA);
        Long caja2 = jdbc.queryForObject("SELECT id FROM caja WHERE empresa_id = ? AND prefijo_consecutivo = 'Q662'", Long.class, empresaA);
        Long cajaB = jdbc.queryForObject("SELECT id FROM caja WHERE empresa_id = ? AND prefijo_consecutivo = 'Q66B'", Long.class, empresaB);
        try {
            // el cajero abre con 50.000 y el libro suma 80.000 en efectivo y 30.000 en débito: esperado 130.000 y 30.000
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja1 + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            jdbc.update("INSERT INTO movimiento_caja (empresa_id, turno_id, tipo, medio_pago, monto, usuario_id) "
                    + "VALUES (?, ?, 'VENTA', 'EFECTIVO', 80000, ?)", empresaA, turno, usuarioA2);
            jdbc.update("INSERT INTO movimiento_caja (empresa_id, turno_id, tipo, medio_pago, monto, usuario_id) "
                    + "VALUES (?, ?, 'VENTA', 'TARJETA_DEBITO', 30000, ?)", empresaA, turno, usuarioA2);
            String prearqueo = "/api/turnos/" + turno + "/prearqueo";
            String arqueo = "/api/turnos/" + turno + "/arqueo";
            String ceros = "\"TARJETA_CREDITO\":0,\"TRANSFERENCIA\":0,\"BILLETERA\":0";

            // 1) semáforo ciego: efectivo cuadra, débito no (faltan 10.000); la respuesta no lleva montos
            String respuesta = mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":130000,\"contadoOtros\":{\"TARJETA_DEBITO\":20000," + ceros + "}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estadoTurno").value("EN_ARQUEO"))
                    .andExpect(jsonPath("$.recuentosRestantes").value(2))
                    .andExpect(jsonPath("$.todoCuadra").value(false))
                    .andExpect(jsonPath("$.medios.length()").value(5))
                    .andExpect(jsonPath("$.medios[?(@.medio=='EFECTIVO')].resultado").value("CUADRA"))
                    .andExpect(jsonPath("$.medios[?(@.medio=='TARJETA_DEBITO')].resultado").value("NO_CUADRA"))
                    .andReturn().getResponse().getContentAsString();
            sinMontos(lector.readTree(respuesta), "raiz", numeros);
            // el dueño (turno ajeno, con TURNO_OPERAR_AJENO) lo retoma con GET y tampoco ve montos; un supervisor sin ese permiso, no
            sinMontos(lector.readTree(mvc.perform(get(prearqueo).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()), "raiz", numeros);
            mvc.perform(get(prearqueo).header(HttpHeaders.AUTHORIZATION, supervisorA)).andExpect(status().isNotFound());
            // los errores del prearqueo tampoco dicen cuánto falta
            String errorFaltan = mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":130000}"))
                    .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString();
            assertFalse(errorFaltan.contains("130000"), "el error no repite montos");

            // 2) en arqueo nada mueve dinero y la caja y el cajero siguen ocupados
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-066-1")
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":1}],"
                                    + "\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":1000}]}"))
                    .andExpect(status().isConflict());
            mvc.perform(post("/api/turnos/" + turno + "/movimientos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipo\":\"RETIRO\",\"monto\":1000,\"motivo\":\"A la bóveda\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_EN_ARQUEO"));
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"correo\":\"sup@x.com\",\"pin\":\"123456\",\"accion\":\"RETIRO\",\"turnoId\":" + turno + "}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_EN_ARQUEO"));
            mvc.perform(post("/api/abonos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"clienteId\":1,\"valor\":1000,\"medioPago\":\"EFECTIVO\"}"))
                    .andExpect(status().isConflict());
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"cajaId\":" + caja2 + ",\"baseApertura\":1000}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_ABIERTO"));
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, otroCajero).contentType(json)
                            .content("{\"cajaId\":" + caja1 + ",\"baseApertura\":1000}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CAJA_OCUPADA"));
            mvc.perform(get("/api/turnos/actual").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("EN_ARQUEO"))
                    .andExpect(jsonPath("$.esperado").doesNotExist())
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='VENTA')]").isEmpty());
            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":1}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_EN_ARQUEO"));

            // 3) visibilidad: el cajero no ve el arqueo en curso; otro cajero de la empresa no ve nada del turno (404)
            mvc.perform(get(arqueo).header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isNotFound());
            mvc.perform(get(prearqueo).header(HttpHeaders.AUTHORIZATION, otroCajero)).andExpect(status().isNotFound());
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, otroCajero).contentType(json)
                    .content("{\"contadoEfectivo\":1}")).andExpect(status().isForbidden());
            mvc.perform(post(arqueo).header(HttpHeaders.AUTHORIZATION, otroCajero).contentType(json).content("{\"aceptoDiferencia\":false}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get(arqueo).header(HttpHeaders.AUTHORIZATION, otroCajero)).andExpect(status().isNotFound());
            mvc.perform(get("/api/turnos/" + turno).header(HttpHeaders.AUTHORIZATION, otroCajero)).andExpect(status().isNotFound());

            // 4) soportes: un PNG real sube; un XLSX real no; por /api/documentos nunca
            byte[] png = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 };
            byte[] xlsx = { 0x50, 0x4B, 0x03, 0x04, 0, 0, 0, 0, 0, 0, 0, 0 };
            long documento = lector.readTree(mvc.perform(multipart("/api/turnos/" + turno + "/soportes")
                            .file(new org.springframework.mock.web.MockMultipartFile("archivo", "datafono.png", "image/png", png))
                            .param("medio", "TARJETA_DEBITO").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("documentoId").asLong();
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM turno_arqueo_soporte WHERE empresa_id = ? AND turno_id = ? "
                    + "AND documento_id = ?", Integer.class, empresaA, turno, documento));
            assertEquals("TURNO_CAJA", jdbc.queryForObject("SELECT entidad_tipo FROM documento WHERE id = ?", String.class, documento));
            mvc.perform(multipart("/api/turnos/" + turno + "/soportes")
                            .file(new org.springframework.mock.web.MockMultipartFile("archivo", "reporte.xlsx",
                                    "application/octet-stream", xlsx))
                            .param("medio", "TRANSFERENCIA").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isBadRequest());
            mvc.perform(multipart("/api/turnos/" + turno + "/soportes")
                            .file(new org.springframework.mock.web.MockMultipartFile("archivo", "datafono.png", "image/png", png))
                            .param("medio", "TRANSFERENCIA").header(HttpHeaders.AUTHORIZATION, otroCajero))
                    .andExpect(status().isForbidden());
            mvc.perform(multipart("/api/documentos")
                            .file(new org.springframework.mock.web.MockMultipartFile("archivo", "datafono.png", "image/png", png))
                            .param("entidad", "TURNO_CAJA").param("entidadId", String.valueOf(turno))
                            .header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/documentos/" + documento + "/contenido").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk());

            // 5) fuga entre empresas: B no ve ni toca el turno de A en ninguna de las seis rutas, ni el soporte
            String conteo = "{\"contadoEfectivo\":1,\"contadoOtros\":{\"TARJETA_DEBITO\":0," + ceros + "}}";
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json).content(conteo))
                    .andExpect(status().isNotFound());
            mvc.perform(get(prearqueo).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(post(arqueo).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json).content("{\"aceptoDiferencia\":false}"))
                    .andExpect(status().isNotFound());
            mvc.perform(multipart("/api/turnos/" + turno + "/soportes")
                            .file(new org.springframework.mock.web.MockMultipartFile("archivo", "datafono.png", "image/png", png))
                            .param("medio", "TARJETA_DEBITO").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(get(arqueo).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(post("/api/turnos/" + turno + "/recuento").header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                    .content(conteo)).andExpect(status().isNotFound());
            mvc.perform(get("/api/documentos/" + documento + "/contenido").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            // un turno de B con su propio intento: el arqueo de B solo muestra lo de B
            jdbc.update("INSERT INTO turno_caja (empresa_id, caja_id, cajero_usuario_id, estado, base_apertura, cerrado_en, "
                    + "contado_efectivo, contado_otros, esperado_efectivo, esperado_otros, diferencia, diferencias, requiere_aprobacion) "
                    + "VALUES (?, ?, ?, 'CERRADO', 0, NOW(), 0, '{}', 0, '{}', 0, '{}', 0)", empresaB, cajaB, usuarioB);
            long turnoB = jdbc.queryForObject("SELECT MAX(id) FROM turno_caja WHERE empresa_id = ?", Long.class, empresaB);
            jdbc.update("INSERT INTO turno_arqueo_intento (empresa_id, turno_id, origen, numero, contado_por_usuario_id, todo_cuadra) "
                    + "VALUES (?, ?, 'CAJERO', 1, ?, 1)", empresaB, turnoB, usuarioB);
            long intentoB = jdbc.queryForObject("SELECT id FROM turno_arqueo_intento WHERE empresa_id = ? AND turno_id = ?",
                    Long.class, empresaB, turnoB);
            mvc.perform(get("/api/turnos/" + turnoB + "/arqueo").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.intentos.length()").value(1))
                    .andExpect(jsonPath("$.intentos[0].id").value(intentoB))
                    .andExpect(jsonPath("$.soportes.length()").value(0));
            mvc.perform(get("/api/turnos/" + turnoB + "/arqueo").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());

            // 6) límite en la base: dos recuentos de lo que no cuadra; el tercero se rechaza, también con un token nuevo y el dueño
            String recuento1 = "{\"contadoOtros\":{\"TARJETA_DEBITO\":21000}}";
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":130000}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("MEDIO_YA_CUADRA"));
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(recuento1))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.intento").value(2))
                    .andExpect(jsonPath("$.recuentosRestantes").value(1));
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "CAJERO")).contentType(json)
                            .content("{\"contadoOtros\":{\"TARJETA_DEBITO\":22000}}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.intento").value(3))
                    .andExpect(jsonPath("$.recuentosRestantes").value(0));
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "CAJERO")).contentType(json)
                            .content("{\"contadoOtros\":{\"TARJETA_DEBITO\":30000}}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("INTENTOS_AGOTADOS"));
            mvc.perform(post(prearqueo).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"contadoOtros\":{\"TARJETA_DEBITO\":30000}}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("INTENTOS_AGOTADOS"));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM turno_arqueo_intento WHERE empresa_id = ? AND turno_id = ? "
                    + "AND origen = 'CAJERO'", Integer.class, empresaA, turno));
            assertEquals(15, jdbc.queryForObject("SELECT COUNT(*) FROM turno_arqueo_medio WHERE empresa_id = ?", Integer.class, empresaA));
            assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update(
                    "INSERT INTO turno_arqueo_intento (empresa_id, turno_id, origen, numero, contado_por_usuario_id, todo_cuadra) "
                            + "VALUES (?, ?, 'CAJERO', 4, ?, 0)", empresaA, turno, usuarioA2));

            // 7) arqueo final: pide aceptar la diferencia y guarda lo de siempre; el esperado es el del intento 1
            mvc.perform(post(arqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content("{\"aceptoDiferencia\":false}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONFIRMAR_DIFERENCIA"));
            mvc.perform(post(arqueo).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"observacion\":\"Faltó un voucher\",\"aceptoDiferencia\":true}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CERRADO"))
                    .andExpect(jsonPath("$.requiereAprobacion").value(true))
                    .andExpect(jsonPath("$.esperado.EFECTIVO").value(130000.0))
                    .andExpect(jsonPath("$.esperado.TARJETA_DEBITO").value(30000.0))
                    .andExpect(jsonPath("$.contado.TARJETA_DEBITO").value(22000.0))
                    .andExpect(jsonPath("$.diferencia").value(-8000.0));
            assertEquals(0, new java.math.BigDecimal("130000").compareTo(jdbc.queryForObject(
                    "SELECT m.esperado FROM turno_arqueo_medio m JOIN turno_arqueo_intento i ON i.id = m.intento_id "
                            + "WHERE i.empresa_id = ? AND i.turno_id = ? AND i.numero = 1 AND m.medio = 'EFECTIVO'",
                    java.math.BigDecimal.class, empresaA, turno)));
            assertEquals(0, new java.math.BigDecimal("130000").compareTo(jdbc.queryForObject(
                    "SELECT esperado_efectivo FROM turno_caja WHERE id = ?", java.math.BigDecimal.class, turno)));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE accion = 'TURNO_PREARQUEO' AND entidad_id = ?",
                    Integer.class, turno));

            // 8) recuento del supervisor: se guarda al lado y no cambia la diferencia; en su propio turno, no
            java.math.BigDecimal diferenciaAntes = jdbc.queryForObject("SELECT diferencia FROM turno_caja WHERE id = ?",
                    java.math.BigDecimal.class, turno);
            mvc.perform(post("/api/turnos/" + turno + "/recuento").header(HttpHeaders.AUTHORIZATION, supervisorA).contentType(json)
                            .content("{\"contadoEfectivo\":130000,\"contadoOtros\":{\"TARJETA_DEBITO\":30000," + ceros + "}}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.intentos.length()").value(4))
                    .andExpect(jsonPath("$.intentos[?(@.origen=='SUPERVISOR')].todoCuadra").value(true));
            assertEquals(0, diferenciaAntes.compareTo(jdbc.queryForObject("SELECT diferencia FROM turno_caja WHERE id = ?",
                    java.math.BigDecimal.class, turno)));
            assertEquals("CERRADO", jdbc.queryForObject("SELECT estado FROM turno_caja WHERE id = ?", String.class, turno));
            jdbc.update("INSERT INTO turno_caja (empresa_id, caja_id, cajero_usuario_id, estado, base_apertura, cerrado_en, "
                    + "contado_efectivo, contado_otros, esperado_efectivo, esperado_otros, diferencia, diferencias, requiere_aprobacion) "
                    + "VALUES (?, ?, ?, 'CERRADO', 0, NOW(), 0, '{}', 5000, '{}', -5000, '{\"EFECTIVO\":-5000}', 1)",
                    empresaA, caja2, usuarioA);
            long turnoDelSupervisor = jdbc.queryForObject("SELECT MAX(id) FROM turno_caja WHERE empresa_id = ?", Long.class, empresaA);
            mvc.perform(post("/api/turnos/" + turnoDelSupervisor + "/recuento").header(HttpHeaders.AUTHORIZATION, supervisorA)
                            .contentType(json).content(conteo))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("RECUENTA_LO_SUYO"));
            // el cajero lo ve cerrado y sin el recuento del supervisor; el dueño aprueba con explicación (sin cambio)
            mvc.perform(get(arqueo).header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.intentos.length()").value(3))
                    .andExpect(jsonPath("$.intentos[?(@.origen=='SUPERVISOR')]").isEmpty())
                    .andExpect(jsonPath("$.soportes.length()").value(1));
            mvc.perform(post("/api/turnos/" + turno + "/aprobar").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"explicacion\":\"Se comprobó el voucher del datáfono\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("APROBADO"));

            // 9) D83: /cerrar sobre un turno abierto cierra en una petición y deja el intento 1
            long turnoDirecto = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja1 + ",\"baseApertura\":1000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/turnos/" + turnoDirecto + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":1000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CERRADO"))
                    .andExpect(jsonPath("$.requiereAprobacion").value(false));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM turno_arqueo_intento WHERE empresa_id = ? AND turno_id = ?",
                    Integer.class, empresaA, turnoDirecto));

            // 10) cuadre diario: un turno en arqueo de hace 30 horas es un turno olvidado de A y no de B
            long turnoViejo = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, otroCajero)
                            .contentType(json).content("{\"cajaId\":" + caja2 + ",\"baseApertura\":1000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/turnos/" + turnoViejo + "/prearqueo").header(HttpHeaders.AUTHORIZATION, otroCajero)
                            .contentType(json).content("{\"contadoEfectivo\":1000,\"contadoOtros\":{\"TARJETA_DEBITO\":0," + ceros + "}}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.todoCuadra").value(true));
            jdbc.update("UPDATE turno_caja SET abierto_en = ? WHERE id = ?",
                    java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusHours(30)), turnoViejo);
            String cuadre = "/api/reportes/cuadre/" + java.time.LocalDate.now();
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.turnos[?(@.turnoId==" + turnoViejo + ")]").isNotEmpty());
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.turnosAbiertos24h").value(0));

            // 11) P3 ciego en las listas: quien supervisa no ve el esperado de su propio turno vigente, sí el de uno ajeno
            // (usuarioA tiene el turno viejo en arqueo; usuarioA2 abre uno ajeno en la caja uno, libre desde el caso 9)
            long turnoAjeno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja1 + ",\"baseApertura\":7000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String desde = "?desde=" + java.time.LocalDate.now().minusDays(3);
            mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.turnoId==" + turnoViejo + ")].esperadoEfectivo").value(org.hamcrest.Matchers.contains((Object) null)))
                    .andExpect(jsonPath("$[?(@.turnoId==" + turnoViejo + ")].estado").value("EN_ARQUEO"))
                    .andExpect(jsonPath("$[?(@.turnoId==" + turnoAjeno + ")].esperadoEfectivo").value(7000.0));
            mvc.perform(get("/api/reportes/caja/turnos" + desde).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.turnos[?(@.id==" + turnoViejo + ")]").isEmpty())
                    .andExpect(jsonPath("$.turnos[?(@.id==" + turnoAjeno + ")]").isNotEmpty());
            // el dueño vinculado (D72) sí los ve en su propio turno
            Long[] vinculo = vincularComoDueno("p066", empresaA, usuarioA);
            try {
                mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, duenoA))
                        .andExpect(jsonPath("$[?(@.turnoId==" + turnoViejo + ")].esperadoEfectivo").value(1000.0));
                mvc.perform(get("/api/reportes/caja/turnos" + desde).header(HttpHeaders.AUTHORIZATION, duenoA))
                        .andExpect(jsonPath("$.turnos[?(@.id==" + turnoViejo + ")]").isNotEmpty());
            } finally {
                desvincularDueno(vinculo);
            }
        } finally {
            jdbc.update("DELETE FROM cuadre_diario WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void elTurnoDeCajaSeCierraACiegasConAutorizacionesDeUnSoloUsoYSinCruzarEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        try {
            // el dueño crea la caja; una bodega de otra empresa no existe para A
            mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja 1\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaB
                                    + ",\"prefijoConsecutivo\":\"c1\",\"topeEfectivo\":100000}"))
                    .andExpect(status().isNotFound());
            long cajaId = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Caja 1\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"c1\",\"topeEfectivo\":100000}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.prefijoConsecutivo").value("C1"))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"nombre\":\"Caja 2\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"C2\",\"topeEfectivo\":0}"))
                    .andExpect(status().isForbidden());

            // el cajero abre su turno; ni él abre otro ni otra persona usa la misma caja
            String abrir = "{\"cajaId\":" + cajaId + ",\"baseApertura\":50000}";
            long turnoId = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(abrir))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("ABIERTO"))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(abrir))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_ABIERTO"));
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO"))
                            .contentType(json).content(abrir))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CAJA_OCUPADA"));

            // spec 025: cajas por persona. Una segunda caja; el cajero queda asignado solo a la primera
            long caja2 = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Caja 2\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"C2\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(get("/api/cajas/mias").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2)); // sin asignar: todas
            mvc.perform(put("/api/cajas/" + cajaId + "/usuarios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"usuarioIds\":[" + usuarioB + "]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_INVALIDO"));
            mvc.perform(put("/api/cajas/" + cajaId + "/usuarios").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"usuarioIds\":[" + usuarioA2 + "]}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/cajas/" + cajaId + "/usuarios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"usuarioIds\":[" + usuarioA2 + "]}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].usuarioId").value(usuarioA2));
            mvc.perform(get("/api/cajas/mias").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(cajaId));
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA2, "CAJERO"))
                            .contentType(json).content("{\"cajaId\":" + caja2 + ",\"baseApertura\":0}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("CAJA_NO_ASIGNADA"));
            // el dueño (sin cajas asignadas) también abre turno y vende: ve todas sus cajas
            mvc.perform(get("/api/cajas/mias").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            // nada cruza: B no ve la asignación de A ni la puede cambiar
            String duenoB2 = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/cajas/" + cajaId + "/usuarios").header(HttpHeaders.AUTHORIZATION, duenoB2))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/cajas/" + cajaId + "/usuarios").header(HttpHeaders.AUTHORIZATION, duenoB2).contentType(json)
                            .content("{\"usuarioIds\":[" + usuarioB + "]}"))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/cajas/mias").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO")))
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")]").isEmpty());
            // la ficha del trabajador muestra sus cajas; la persona de A no existe para B
            mvc.perform(get("/api/cajas/de-usuario/" + usuarioA2).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].nombre").value("Caja 1"));
            mvc.perform(get("/api/cajas/de-usuario/" + usuarioA2).header(HttpHeaders.AUTHORIZATION, duenoB2))
                    .andExpect(status().isNotFound());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM caja_usuario WHERE empresa_id = ?", Integer.class, empresaA));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM caja_usuario WHERE empresa_id = ?", Integer.class, empresaB));
            jdbc.update("UPDATE caja SET activa = FALSE WHERE id = ?", caja2);

            // spec 015: el listado dice quién tiene la caja ocupada y desde cuándo, sin montos del turno
            mvc.perform(get("/api/cajas?activa=true").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")].turnoAbierto").value(true))
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")].turnoAbiertoPor").isNotEmpty())
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")].turnoAbiertoDesde").isNotEmpty())
                    .andExpect(jsonPath("$[0].baseApertura").doesNotExist())
                    .andExpect(jsonPath("$[0].esperado").doesNotExist());
            // la otra empresa no ve esa ocupación: ninguna de sus cajas sale ocupada por el turno de A
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.turnoAbiertoPor)]").isEmpty());

            // el dueño fija su PIN confirmando la contraseña
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"passwordActual\":\"otra-clave\",\"pin\":\"123456\"}"))
                    .andExpect(status().isConflict());
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}"))
                    .andExpect(status().isNoContent());

            // autorización: PIN equivocado no sirve; el correcto da un permiso de un solo uso
            String pedir = "{\"correo\":\"admin@mismo.com\",\"pin\":\"%s\",\"accion\":\"RETIRO\",\"turnoId\":" + turnoId + "}";
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(pedir.formatted("000000")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));
            String permiso = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(pedir.formatted("123456")))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString()).get("token").asText();
            // no hay efectivo para retirar 60.000 (la base es 50.000): el permiso no se gasta
            String retiro = "{\"tipo\":\"RETIRO\",\"monto\":%s,\"motivo\":\"A la bóveda\",\"autorizacion\":\"" + permiso + "\"}";
            mvc.perform(post("/api/turnos/" + turnoId + "/movimientos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(retiro.formatted("60000")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("EFECTIVO_INSUFICIENTE"));
            mvc.perform(post("/api/turnos/" + turnoId + "/movimientos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(retiro.formatted("20000")))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/turnos/" + turnoId + "/movimientos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(retiro.formatted("1000")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));

            // spec 021: categorías de ingreso y egreso. A ya existía al migrar y V42 le sembró las de defecto; B se creó
            // después por SQL y no trae ninguna
            String duenoB0 = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            String categorias = "/api/cajas/categorias-movimiento";
            mvc.perform(get(categorias).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$[?(@.nombre=='Papelería' && @.tipo=='EGRESO')]").isNotEmpty());
            mvc.perform(get(categorias).header(HttpHeaders.AUTHORIZATION, duenoB0)).andExpect(jsonPath("$").isEmpty());
            long papeleria = lector.readTree(mvc.perform(post(categorias).header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"tipo\":\"EGRESO\",\"nombre\":\"Pago a domiciliario\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.activa").value(true))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post(categorias).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"tipo\":\"EGRESO\",\"nombre\":\"  pago a   domiciliario \"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"));
            mvc.perform(post(categorias).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipo\":\"EGRESO\",\"nombre\":\"Aseo\"}"))
                    .andExpect(status().isForbidden());
            long otroIngreso = lector.readTree(mvc.perform(post(categorias).header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"tipo\":\"INGRESO\",\"nombre\":\"Sencillo de otra caja\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            // la otra empresa puede usar el mismo nombre; nadie ve ni toca las categorías de la otra
            long papeleriaB = lector.readTree(mvc.perform(post(categorias).header(HttpHeaders.AUTHORIZATION, duenoB0)
                            .contentType(json).content("{\"tipo\":\"EGRESO\",\"nombre\":\"Papelería\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(get(categorias + "?tipo=EGRESO&activa=true").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + papeleria + ")]").isNotEmpty())
                    .andExpect(jsonPath("$[?(@.id==" + papeleriaB + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.id==" + otroIngreso + ")]").isEmpty());
            mvc.perform(put(categorias + "/" + papeleria).header(HttpHeaders.AUTHORIZATION, duenoB0).contentType(json)
                            .content("{\"nombre\":\"Robada\",\"activa\":false}"))
                    .andExpect(status().isNotFound());

            // gasto: sin categoría, con una de ingreso o con una de otra empresa no pasa (y no gasta el permiso)
            String permisoGasto = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(pedir.replace("RETIRO", "GASTO").formatted("123456")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
            String gasto = "{\"tipo\":\"GASTO\",\"monto\":5000,\"motivo\":\"Resma\",\"autorizacion\":\"" + permisoGasto + "\"%s}";
            String movimientos = "/api/turnos/" + turnoId + "/movimientos";
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(gasto.formatted("")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_OBLIGATORIA"));
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(gasto.formatted(",\"categoriaId\":" + otroIngreso)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_INVALIDA"));
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(gasto.formatted(",\"categoriaId\":" + papeleriaB)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_INVALIDA"));
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(gasto.formatted(",\"categoriaId\":" + papeleria)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='GASTO')].categoria").value("Pago a domiciliario"))
                    .andExpect(jsonPath("$.esperado").doesNotExist());
            // lo esperado (D20, opción A): lo ve quien supervisa, no el cajero ni otra empresa. 50.000 − 20.000 − 5.000
            String esperado = "/api/turnos/" + turnoId + "/esperado";
            mvc.perform(get(esperado).header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            mvc.perform(get(esperado).header(HttpHeaders.AUTHORIZATION, duenoB0)).andExpect(status().isNotFound());
            mvc.perform(get(esperado).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esperado.EFECTIVO").value(25000.0))
                    .andExpect(jsonPath("$.total").value(25000.0));
            // el ingreso con su categoría suma al esperado
            String permisoIngreso = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(pedir.replace("RETIRO", "INGRESO").formatted("123456")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipo\":\"INGRESO\",\"monto\":5000,\"motivo\":\"Sencillo\",\"autorizacion\":\""
                                    + permisoIngreso + "\",\"categoriaId\":" + otroIngreso + "}"))
                    .andExpect(status().isOk());
            mvc.perform(get(esperado).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "SUPERVISOR_VENTAS")))
                    .andExpect(jsonPath("$.esperado.EFECTIVO").value(30000.0));
            // desactivar una categoría usada la oculta, pero el libro de caja la sigue nombrando; ya no se puede elegir
            mvc.perform(put(categorias + "/" + papeleria).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Pago a domiciliario\",\"activa\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activa").value(false));
            mvc.perform(get(categorias + "?activa=true").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$[?(@.id==" + papeleria + ")]").isEmpty());
            mvc.perform(get(categorias).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$[?(@.id==" + papeleria + ")].activa").value(false));
            mvc.perform(get("/api/turnos/actual").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='GASTO')].categoria").value("Pago a domiciliario"));
            mvc.perform(post(movimientos).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(gasto.formatted(",\"categoriaId\":" + papeleria)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CATEGORIA_INVALIDA"));

            // una venta en efectivo (la registra la spec 004): el cajero no la ve ni ve el esperado, solo el aviso de tope
            jdbc.update("INSERT INTO movimiento_caja (empresa_id, turno_id, tipo, medio_pago, monto, usuario_id) "
                    + "VALUES (?, ?, 'VENTA', 'EFECTIVO', 80000, ?)", empresaA, turnoId, usuarioA2);
            mvc.perform(get("/api/turnos/actual").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esperado").doesNotExist())
                    .andExpect(jsonPath("$.debeRetirar").value(true))                    // 50.000 − 20.000 + 80.000 > 100.000
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='VENTA')]").isEmpty())
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='RETIRO')].autorizadoPor").isNotEmpty());
            // el supervisor sí ve la venta
            mvc.perform(get("/api/turnos/" + turnoId).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.movimientos[?(@.tipo=='VENTA')]").isNotEmpty());

            // cierre ciego: cuenta 105.000 y el esperado era 110.000; 5.000 pasan la tolerancia de 2.000
            mvc.perform(post("/api/turnos/" + turnoId + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"contadoEfectivo\":105000,\"contadoOtros\":{\"TARJETA_DEBITO\":0}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CERRADO"))
                    .andExpect(jsonPath("$.esperado.EFECTIVO").value(110000.0))
                    .andExpect(jsonPath("$.diferencias.EFECTIVO").value(-5000.0))
                    .andExpect(jsonPath("$.requiereAprobacion").value(true));
            mvc.perform(get("/api/turnos?pendientes=true").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.contenido[0].id").value(turnoId));
            // nadie aprueba lo suyo; el dueño, sí
            String aprobar = "{\"explicacion\":\"Se pagó un domicilio sin registrarlo\"}";
            mvc.perform(post("/api/turnos/" + turnoId + "/aprobar").header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA2, "SUPERVISOR_VENTAS")).contentType(json).content(aprobar))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("APRUEBA_LO_SUYO"));
            mvc.perform(post("/api/turnos/" + turnoId + "/aprobar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(aprobar))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("APROBADO"))
                    .andExpect(jsonPath("$.aprobadoPor").exists());

            // D23: el Dueño aprueba su propio turno, con observación, y queda como autoaprobación en auditoría
            String insertarCerrado = "INSERT INTO turno_caja (empresa_id, caja_id, cajero_usuario_id, estado, base_apertura, cerrado_en, "
                    + "contado_efectivo, contado_otros, esperado_efectivo, esperado_otros, diferencia, diferencias, requiere_aprobacion) "
                    + "VALUES (?, ?, ?, 'CERRADO', 0, NOW(), 0, '{}', 5000, '{}', -5000, '{\"EFECTIVO\":-5000}', 1)";
            jdbc.update(insertarCerrado, empresaA, cajaId, usuarioA);
            long turnoDueno = jdbc.queryForObject("SELECT MAX(id) FROM turno_caja WHERE empresa_id = ? AND cajero_usuario_id = ?",
                    Long.class, empresaA, usuarioA);
            Long[] vinculoDueno = vincularComoDueno("turno", empresaA, usuarioA);
            mvc.perform(post("/api/turnos/" + turnoDueno + "/aprobar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"explicacion\":\"\"}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/turnos/" + turnoDueno + "/aprobar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"explicacion\":\"Faltó registrar un gasto de caja menor\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("APROBADO"));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'TURNO_APROBAR' "
                    + "AND detalle LIKE '%autoaprobación del dueño%'", Integer.class, empresaA) == 1);
            desvincularDueno(vinculoDueno);
            // quien no es Dueño sigue sin aprobar lo suyo
            jdbc.update(insertarCerrado, empresaA, cajaId, usuarioA2);
            long turnoSup = jdbc.queryForObject("SELECT MAX(id) FROM turno_caja WHERE empresa_id = ? AND cajero_usuario_id = ?",
                    Long.class, empresaA, usuarioA2);
            mvc.perform(post("/api/turnos/" + turnoSup + "/aprobar").header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA2, "SUPERVISOR_VENTAS")).contentType(json).content(aprobar))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("APRUEBA_LO_SUYO"));
            // el Dueño aprobando el turno de otro: como siempre, sin marca de autoaprobación
            mvc.perform(post("/api/turnos/" + turnoSup + "/aprobar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(aprobar))
                    .andExpect(status().isOk());
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'TURNO_APROBAR' "
                    + "AND detalle LIKE '%autoaprobación del dueño%'", Integer.class, empresaA) == 1);

            // nada cruza de empresa: ni la caja, ni el turno, ni autorizar sobre un turno ajeno
            String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")]").isEmpty());
            mvc.perform(get("/api/turnos/" + turnoId).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO"))
                            .contentType(json).content(pedir.formatted("123456")))
                    .andExpect(status().isNotFound());

            // un nuevo turno: tras 5 PIN equivocados el PIN se bloquea aunque luego sea el correcto
            long turno2 = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + cajaId + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String pedir2 = "{\"correo\":\"admin@mismo.com\",\"pin\":\"%s\",\"accion\":\"GASTO\",\"turnoId\":" + turno2 + "}";
            for (int i = 0; i < 5; i++) {
                mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                        .content(pedir2.formatted("999999"))).andExpect(status().isConflict());
            }
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(pedir2.formatted("123456")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PIN_BLOQUEADO"));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'AUTORIZACION_FALLO'",
                    Integer.class, empresaA) >= 6);

            // dos personas abren a la vez la misma caja: una abre y la otra recibe 409; nunca hay dos turnos abiertos
            // spec 023: se cierra contando billetes y monedas; una moneda inventada no cierra el turno
            mvc.perform(post("/api/turnos/" + turno2 + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"conteo\":[{\"tipo\":\"MONEDA\",\"valor\":300,\"cantidad\":1}]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("DENOMINACION_INVALIDA"));
            mvc.perform(post("/api/turnos/" + turno2 + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"conteo\":[{\"tipo\":\"MONEDA\",\"valor\":500,\"cantidad\":2},"
                                    + "{\"tipo\":\"BILLETE\",\"valor\":50000,\"cantidad\":0}]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contado.EFECTIVO").value(1000.0))
                    .andExpect(jsonPath("$.conteo.length()").value(1))
                    .andExpect(jsonPath("$.conteo[0].valor").value(500));
            mvc.perform(get("/api/turnos/" + turno2).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.conteo[0].cantidad").value(2));
            // el conteo de A no se ve desde B, ni su turno en las ventas por turno
            mvc.perform(get("/api/turnos/" + turno2).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/caja/turnos").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.turnos[?(@.id==" + turno2 + ")]").isNotEmpty());
            mvc.perform(get("/api/reportes/caja/turnos").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.turnos.length()").value(0));
            mvc.perform(get("/api/reportes/caja/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> estados = new java.util.ArrayList<>();
            for (Long cajero : List.of(usuarioA, usuarioA2)) {
                estados.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, token(empresaA, cajero, "CAJERO"))
                            .contentType(json).content("{\"cajaId\":" + cajaId + ",\"baseApertura\":1000}"))
                            .andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            List<Integer> resultado = new java.util.ArrayList<>();
            for (var f : estados) {
                resultado.add(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertEquals(List.of(201, 409), resultado.stream().sorted().toList());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM turno_caja WHERE caja_id = ? AND estado = 'ABIERTO'",
                    Integer.class, cajaId));
        } finally {
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM categoria_movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja_usuario WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    /** Spec 048 (D29): operar y cerrar turnos de otros solo con el permiso, con "cerrado por", auditoría y sin cruzar empresas. */
    @Test
    void cerrarYOperarTurnosAjenosExigeElPermisoQuedaCerradoPorYNoCruzaEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String administradorA = token(empresaA, usuarioA, "ADMINISTRADOR");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        Long permiso = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'TURNO_OPERAR_AJENO'", Long.class);
        try {
            long cajaId = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Caja ajena\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"CJ\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String abrir = "{\"cajaId\":" + cajaId + ",\"baseApertura\":50000}";
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(abrir))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String retiro = "{\"tipo\":\"RETIRO\",\"monto\":10000,\"motivo\":\"A la bóveda\"}";
            String cierre = "{\"conteo\":[{\"tipo\":\"BILLETE\",\"valor\":20000,\"cantidad\":2}]}";

            // sin el permiso (el Administrador no lo trae): ni ve las cajas abiertas ni opera el turno de otro
            mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, administradorA))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
            mvc.perform(post("/api/turnos/" + turno + "/movimientos").header(HttpHeaders.AUTHORIZATION, administradorA)
                    .contentType(json).content(retiro)).andExpect(status().isForbidden());
            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, administradorA)
                    .contentType(json).content(cierre)).andExpect(status().isForbidden());

            // el Dueño sí: ve la caja con su esperado, registra el retiro a su nombre y cierra contando
            mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.turnoId==" + turno + ")].esperadoEfectivo").value(50000.0))
                    .andExpect(jsonPath("$[?(@.turnoId==" + turno + ")].cajeroId").value(usuarioA2.intValue()));
            mvc.perform(post("/api/turnos/" + turno + "/movimientos").header(HttpHeaders.AUTHORIZATION, duenoA)
                    .contentType(json).content(retiro)).andExpect(status().isOk());
            assertEquals(usuarioA, jdbc.queryForObject("SELECT usuario_id FROM movimiento_caja WHERE turno_id = ? AND tipo = 'RETIRO'",
                    Long.class, turno));

            // fuga entre empresas: B no ve el turno de A ni lo mueve ni lo cierra (404)
            mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.turnoId==" + turno + ")]").isEmpty());
            mvc.perform(post("/api/turnos/" + turno + "/movimientos").header(HttpHeaders.AUTHORIZATION, duenoB)
                    .contentType(json).content(retiro)).andExpect(status().isNotFound());
            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, duenoB)
                    .contentType(json).content(cierre)).andExpect(status().isNotFound());

            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(cierre))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CERRADO"))
                    .andExpect(jsonPath("$.cerradoPorId").value(usuarioA.intValue())).andExpect(jsonPath("$.cerradoPor").exists());
            assertEquals(usuarioA, jdbc.queryForObject("SELECT cerrado_por_usuario_id FROM turno_caja WHERE id = ?", Long.class, turno));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND entidad_id = ? "
                    + "AND accion IN ('TURNO_MOVIMIENTO', 'TURNO_CERRAR') AND detalle LIKE '%turnoAjeno=true%'", Integer.class,
                    empresaA, turno));

            // cierre propio: queda cerrado por el mismo cajero
            long propio = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(abrir))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/turnos/" + propio + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"contadoEfectivo\":50000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cerradoPorId").value(usuarioA2.intValue()));

            // spec 022: dado como permiso suelto, el Administrador ya cierra el turno de otro
            long suelto = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(abrir))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, TRUE)",
                    usuarioA, permiso, empresaA);
            permisosService.limpiar();
            mvc.perform(get("/api/turnos/abiertos").header(HttpHeaders.AUTHORIZATION, administradorA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.turnoId==" + suelto + ")]").isNotEmpty());
            mvc.perform(post("/api/turnos/" + suelto + "/cerrar").header(HttpHeaders.AUTHORIZATION, administradorA)
                            .contentType(json).content("{\"contadoEfectivo\":50000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cerradoPorId").value(usuarioA.intValue()));

            // solo con TURNO_OPERAR_AJENO (suelto, sin rol de caja) alcanza para mover y cerrar el turno de otro,
            // pero no para abrir uno propio ni para ver el propio
            long soloAjeno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(abrir))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String compradorA = token(empresaA, usuarioA, "COMPRADOR");
            Long sinPinRetiro = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'CAJA_RETIRO_SIN_PIN'", Long.class);
            jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, TRUE)",
                    usuarioA, sinPinRetiro, empresaA);
            permisosService.limpiar();
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, compradorA).contentType(json)
                    .content("{\"cajaId\":" + cajaId + ",\"baseApertura\":0}")).andExpect(status().isForbidden());
            mvc.perform(get("/api/turnos/actual").header(HttpHeaders.AUTHORIZATION, compradorA)).andExpect(status().isForbidden());
            mvc.perform(post("/api/turnos/" + soloAjeno + "/movimientos").header(HttpHeaders.AUTHORIZATION, compradorA)
                    .contentType(json).content(retiro)).andExpect(status().isOk());
            mvc.perform(post("/api/turnos/" + soloAjeno + "/cerrar").header(HttpHeaders.AUTHORIZATION, compradorA)
                            .contentType(json).content("{\"contadoEfectivo\":40000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cerradoPorId").value(usuarioA.intValue()));

            // el último turno cerrado del cajero dice quién lo cerró; sin turnos cerrados responde 204
            mvc.perform(get("/api/turnos/ultimo-cerrado").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(soloAjeno))
                    .andExpect(jsonPath("$.cerradoPorId").value(usuarioA.intValue()));
            mvc.perform(get("/api/turnos/ultimo-cerrado").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO")))
                    .andExpect(status().isNoContent());
        } finally {
            jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ? AND permiso_id IN (SELECT id FROM permiso WHERE codigo IN (?, ?))", usuarioA, "TURNO_OPERAR_AJENO", "CAJA_RETIRO_SIN_PIN");
            permisosService.limpiar();
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja_usuario WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void laVentaCobraEnUnaTransaccionSinDuplicarNiVenderSinStockYNoCruzaEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        Long tarifaAntes = jdbc.queryForObject("SELECT tarifa_impuesto_id FROM producto WHERE id = ?", Long.class, productoA);
        try {
            // precio de mostrador con IVA incluido y mínimo; 10 unidades en la bodega de la caja
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            List<Long> iva = jdbc.queryForList("SELECT id FROM tarifa_impuesto WHERE empresa_id = ? AND porcentaje = 19",
                    Long.class, empresaA);
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1, precio_incluye_impuesto = 1, "
                    + "tarifa_impuesto_id = ? WHERE id = ?", iva.isEmpty() ? null : iva.get(0), productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA
                                    + ",\"precio\":11930,\"precioMinimo\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 10) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 10", empresaA, productoA, bodegaA);

            // dos cajas en la misma bodega; el cajero abre turno en la primera
            long caja1 = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Caja venta 1\",\"sedeId\":" + sedeA + ",\"bodegaId\":"
                                    + bodegaA + ",\"prefijoConsecutivo\":\"V1\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long caja2 = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Caja venta 2\",\"sedeId\":" + sedeA + ",\"bodegaId\":"
                                    + bodegaA + ",\"prefijoConsecutivo\":\"V2\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String linea = "{\"productoId\":" + productoA + ",\"cantidad\":%s,\"descuentoPct\":%s}";
            String venta = "{\"lineas\":[" + linea + "],\"pagos\":[%s]%s}";
            // sin turno no se vende
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-0")
                            .contentType(json).content(venta.formatted(1, 0, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_NO_ABIERTO"));
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja1 + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            // sin clave de idempotencia, 400
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(venta.formatted(1, 0, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                    .andExpect(status().isBadRequest());

            // venta en efectivo: el sistema pone el precio, redondea a $50 (D3) y calcula el cambio
            String primera = venta.formatted(1, 0, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", ",\"total\":1");
            String respuesta = mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .header("Idempotency-Key", "k-1").contentType(json).content(primera))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.consecutivo").value("V1-000001"))
                    .andExpect(jsonPath("$.total").value(11930.0))
                    .andExpect(jsonPath("$.redondeo").value(20.0))
                    .andExpect(jsonPath("$.totalAPagar").value(11950.0))
                    .andExpect(jsonPath("$.cambio").value(8050.0))
                    .andExpect(jsonPath("$.pagos[0].recibido").value(20000.0))
                    .andExpect(jsonPath("$.pagos[0].monto").value(11950.0))
                    .andExpect(jsonPath("$.lineas[0].precioLista").value(11930.0))
                    .andReturn().getResponse().getContentAsString();
            long venta1 = lector.readTree(respuesta).get("id").asLong();
            assertFalse(respuesta.contains("costo"), "el cajero no ve el costo");
            assertEquals(0, new java.math.BigDecimal("9").compareTo(jdbc.queryForObject("SELECT cantidad FROM "
                    + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA)));
            assertEquals(0, new java.math.BigDecimal("11950").compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja "
                    + "WHERE turno_id = ? AND tipo = 'VENTA' AND referencia_id = ?", java.math.BigDecimal.class, turno, venta1)));
            assertEquals(0, new java.math.BigDecimal("6000").compareTo(jdbc.queryForObject("SELECT costo_unitario FROM venta_linea "
                    + "WHERE venta_id = ?", java.math.BigDecimal.class, venta1)), "la línea guarda el costo del día");

            // la misma venta reenviada con la misma clave: 200 con la misma venta y no se cobra dos veces
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-1")
                            .contentType(json).content(primera))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(venta1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM venta WHERE empresa_id = ?", Integer.class, empresaA));
            assertEquals(0, new java.math.BigDecimal("9").compareTo(jdbc.queryForObject("SELECT cantidad FROM "
                    + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA)));

            // cotizar (spec 005): mismo cálculo que la venta, sin guardar nada ni gastar permisos
            String carrito = "{\"lineas\":[" + linea.formatted(1, 0) + "],\"pagos\":[%s]}";
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(carrito.formatted("{\"medio\":\"EFECTIVO\",\"monto\":20000}")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(11930.0))
                    .andExpect(jsonPath("$.totalAPagar").value(11950.0))
                    .andExpect(jsonPath("$.cambio").value(8050.0))
                    .andExpect(jsonPath("$.lineas[0].nombre").exists());
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(carrito.formatted("{\"medio\":\"TRANSFERENCIA\",\"monto\":20000}")))
                    .andExpect(jsonPath("$.cambio").doesNotExist())
                    .andExpect(jsonPath("$.mensajePago").exists());
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"lineas\":[" + linea.formatted(1, 10) + "]}"))
                    .andExpect(jsonPath("$.requiereAutorizacionDescuento").value(true))
                    .andExpect(jsonPath("$.limiteDescuentoPct").value(5.0));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM venta WHERE empresa_id = ?", Integer.class, empresaA));

            // spec 045: presentación "Caja de 12" sin precio propio: se cobra la unidad x 12 y descuenta 12 del stock
            jdbc.update("INSERT INTO producto_presentacion (empresa_id, producto_id, nombre, cantidad, codigo_barras) "
                    + "VALUES (?, ?, 'Caja de 12', 12, 'CAJA-045')", empresaA, productoA);
            Long caja = jdbc.queryForObject("SELECT id FROM producto_presentacion WHERE empresa_id = ? AND codigo_barras = 'CAJA-045'",
                    Long.class, empresaA);
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"lineas\":[{\"productoId\":" + productoA + ",\"presentacionId\":" + caja
                                    + ",\"cantidad\":1,\"descuentoPct\":0}]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lineas[0].unidad").value("Caja de 12"))
                    .andExpect(jsonPath("$.total").value(143160.0)); // 12 x 11.930
            // leer el código de barras de la caja trae el producto con la caja elegida
            mvc.perform(get("/api/ventas/productos?q=CAJA-045").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].productoId").value(productoA))
                    .andExpect(jsonPath("$[0].presentacionLeida").value(caja))
                    .andExpect(jsonPath("$[0].presentaciones[0].precio").value(143160.0));
            // otra empresa no puede usar la presentación de A
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO"))
                            .contentType(json).content("{\"lineas\":[{\"productoId\":" + productoB + ",\"presentacionId\":" + caja
                                    + ",\"cantidad\":1,\"descuentoPct\":0}]}"))
                    .andExpect(status().isNotFound());

            // tiquete: el original y luego COPIA, cada impresión auditada; otra empresa no lo ve
            mvc.perform(get("/api/ventas/" + venta1 + "/tiquete").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.copia").value(false))
                    .andExpect(jsonPath("$.nit").exists())
                    .andExpect(jsonPath("$.venta.consecutivo").value("V1-000001"))
                    .andExpect(jsonPath("$.impuestos.length()").value(1));
            mvc.perform(get("/api/ventas/" + venta1 + "/tiquete").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.copia").value(true))
                    .andExpect(jsonPath("$.impresion").value(2));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'VENTA_REIMPRIMIR' "
                    + "AND entidad_id = ?", Integer.class, empresaA, venta1));
            // spec 062: el tiquete trae el perfil comercial y el logo de su empresa como data URL
            String adminVentaA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
            jdbc.update("UPDATE empresa SET telefono_principal = ?, telefono_secundario = ?, horario_atencion = ?, "
                    + "pie_factura = ? WHERE id = ?", "601 555 0101", "300 555 0102", "Lun a Sáb 8 a 6",
                    "Gracias por su compra\nSin factura no hay garantía", empresaA);
            try {
                mvc.perform(multipart("/api/empresa/logo").file(new org.springframework.mock.web.MockMultipartFile("archivo", "logo.png", "image/png",
                                PNG_PEQUENO)).header(HttpHeaders.AUTHORIZATION, adminVentaA))
                        .andExpect(status().isNoContent());
                mvc.perform(get("/api/ventas/" + venta1 + "/tiquete").header(HttpHeaders.AUTHORIZATION, cajeroA))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.logo").value("data:image/png;base64,"
                                + java.util.Base64.getEncoder().encodeToString(PNG_PEQUENO)))
                        .andExpect(jsonPath("$.telefonos").value("601 555 0101 · 300 555 0102"))
                        .andExpect(jsonPath("$.horario").value("Lun a Sáb 8 a 6"))
                        .andExpect(jsonPath("$.pieFactura").value("Gracias por su compra\nSin factura no hay garantía"))
                        .andExpect(jsonPath("$.nombreComercial").exists());
                mvc.perform(delete("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminVentaA))
                        .andExpect(status().isNoContent());
                mvc.perform(get("/api/ventas/" + venta1 + "/tiquete").header(HttpHeaders.AUTHORIZATION, cajeroA))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.logo").doesNotExist());
            } finally {
                jdbc.update("UPDATE empresa SET logo_clave = NULL, logo_mime = NULL, telefono_principal = NULL, "
                        + "telefono_secundario = NULL, horario_atencion = NULL, pie_factura = NULL WHERE id = ?", empresaA);
            }
            mvc.perform(get("/api/ventas/" + venta1 + "/tiquete").header(HttpHeaders.AUTHORIZATION,
                            token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isNotFound());

            // no alcanza el stock (D1): se rechaza toda la venta, nada queda a medias y el consecutivo no deja hueco
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-2")
                            .contentType(json).content(venta.formatted(50, 0, "{\"medio\":\"EFECTIVO\",\"monto\":1000000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"));
            // spec 016: sin método de pago no hay venta, ni sin pagos ni con un pago sin medio (lo rechaza la API)
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-3")
                            .contentType(json).content(venta.formatted(1, 0, "", "")))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-3")
                            .contentType(json).content(venta.formatted(1, 0, "{\"monto\":11930}", "")))
                    .andExpect(status().isBadRequest());
            // la tarjeta no puede pasarse del total
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-3")
                            .contentType(json).content(venta.formatted(1, 0,
                                    "{\"medio\":\"TARJETA_DEBITO\",\"monto\":11931,\"ultimos4\":\"4242\",\"referencia\":\"A1\"}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PAGO_EXCEDE"));
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-3")
                            .contentType(json).content(venta.formatted(1, 0,
                                    "{\"medio\":\"TARJETA_DEBITO\",\"monto\":11930,\"ultimos4\":\"424242\",\"referencia\":\"A1\"}", "")))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-3")
                            .contentType(json).content(venta.formatted(1, 0,
                                    "{\"medio\":\"TARJETA_DEBITO\",\"monto\":11930}", "")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.consecutivo").value("V1-000002"))
                    .andExpect(jsonPath("$.redondeo").value(0.0))
                    // spec 016: la tarjeta se cobra sin últimos 4 dígitos ni código del voucher
                    .andExpect(jsonPath("$.pagos[0].ultimos4").doesNotExist())
                    .andExpect(jsonPath("$.pagos[0].referencia").doesNotExist());

            // descuento sobre el límite del cajero (5 %): pide el PIN del supervisor, que se gasta en la venta
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-4")
                            .contentType(json).content(venta.formatted(1, 10, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_REQUERIDA"));
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}"))
                    .andExpect(status().isNoContent());
            String pedirPermiso = "{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\"%s\",\"turnoId\":" + turno + "}";
            String permiso = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(pedirPermiso.formatted("DESCUENTO")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
            String conPermiso = venta.formatted(1, 10, "{\"medio\":\"EFECTIVO\",\"monto\":20000}",
                    ",\"autorizacionDescuento\":\"" + permiso + "\"");
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-4")
                            .contentType(json).content(conPermiso))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.lineas[0].precioUnitario").value(10737.0))
                    .andExpect(jsonPath("$.lineas[0].autorizadoPor").exists())
                    .andExpect(jsonPath("$.autorizadaPor").exists());
            // el permiso ya se usó
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-5")
                            .contentType(json).content(conPermiso))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));

            // el dueño sube el límite del cajero a 25 %: un 20 % ya no pide descuento, pero el precio queda bajo el mínimo
            mvc.perform(put("/api/ventas/limites-descuento").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("[{\"rol\":\"CAJERO\",\"descuentoMaximoPct\":25}]"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/ventas/limites-descuento").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("[{\"rol\":\"CAJERO\",\"descuentoMaximoPct\":25}]"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.rol=='CAJERO')].descuentoMaximoPct").value(25.0))
                    .andExpect(jsonPath("$[?(@.rol=='SUPERVISOR_VENTAS')].descuentoMaximoPct").value(15.0));
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-5")
                            .contentType(json).content(venta.formatted(1, 20, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_REQUERIDA"));

            // pedido de venta: el vendedor lo arma sin tocar stock; el cajero lo cobra una sola vez
            String vendedorA = token(empresaA, usuarioA, "VENDEDOR");
            long pedido = lector.readTree(mvc.perform(post("/api/pedidos-venta").header(HttpHeaders.AUTHORIZATION, vendedorA)
                            .contentType(json).content("{\"lineas\":[" + linea.formatted(2, 0) + "],\"nota\":\"Mostrador\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.consecutivo").value(org.hamcrest.Matchers.startsWith("PV-")))
                    .andExpect(jsonPath("$.estado").value("PENDIENTE_COBRO"))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            java.math.BigDecimal stockConPedido = jdbc.queryForObject("SELECT cantidad FROM stock_producto_bodega "
                    + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
            assertEquals(0, new java.math.BigDecimal("7").compareTo(stockConPedido), "el pedido no descuenta stock");
            // solo quien lo armó (o un supervisor) lo edita; otro vendedor ni lo ve en su lista
            String otroVendedor = token(empresaA, usuarioA2, "VENDEDOR");
            String editado = "{\"lineas\":[" + linea.formatted(2, 0) + "],\"nota\":\"Editado\"}";
            mvc.perform(put("/api/pedidos-venta/" + pedido).header(HttpHeaders.AUTHORIZATION, otroVendedor)
                            .contentType(json).content(editado))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/pedidos-venta").header(HttpHeaders.AUTHORIZATION, otroVendedor))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/pedidos-venta/" + pedido).header(HttpHeaders.AUTHORIZATION, otroVendedor))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/pedidos-venta/" + pedido).header(HttpHeaders.AUTHORIZATION, vendedorA)
                            .contentType(json).content(editado))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.nota").value("Editado"))
                    .andExpect(jsonPath("$.lineas.length()").value(1));
            // un pedido descartado no se vuelve a descartar ni se cobra
            long descartado = lector.readTree(mvc.perform(post("/api/pedidos-venta").header(HttpHeaders.AUTHORIZATION, vendedorA)
                            .contentType(json).content("{\"lineas\":[" + linea.formatted(1, 0) + "]}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            // spec 016: descartar exige motivo y guarda quién, cuándo y por qué
            mvc.perform(post("/api/pedidos-venta/" + descartado + "/descartar").header(HttpHeaders.AUTHORIZATION, vendedorA)
                            .contentType(json).content("{\"motivo\":\"\"}"))
                    .andExpect(status().isBadRequest());
            // la otra empresa no lo ve ni lo puede descartar
            String duenoBPedidos = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(post("/api/pedidos-venta/" + descartado + "/descartar").header(HttpHeaders.AUTHORIZATION, duenoBPedidos)
                            .contentType(json).content("{\"motivo\":\"Intento ajeno\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/pedidos-venta/" + descartado + "/descartar").header(HttpHeaders.AUTHORIZATION, vendedorA)
                            .contentType(json).content("{\"motivo\":\"El cliente desistió\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("DESCARTADO"))
                    .andExpect(jsonPath("$.descartadoPor").isNotEmpty())
                    .andExpect(jsonPath("$.descartadoEn").isNotEmpty())
                    .andExpect(jsonPath("$.motivoDescarte").value("El cliente desistió"));
            mvc.perform(post("/api/pedidos-venta/" + descartado + "/descartar").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"motivo\":\"Otra vez\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PEDIDO_NO_PENDIENTE"));
            mvc.perform(get("/api/pedidos-venta?estado=DESCARTADO").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + descartado + ")].motivoDescarte").value("El cliente desistió"));
            mvc.perform(get("/api/pedidos-venta?estado=DESCARTADO").header(HttpHeaders.AUTHORIZATION, duenoBPedidos))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + descartado + ")]").isEmpty());
            mvc.perform(get("/api/pedidos-venta/" + descartado).header(HttpHeaders.AUTHORIZATION, duenoBPedidos))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/pedidos-venta?estado=PENDIENTE_COBRO").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.totalElementos").value(1));
            String cobrarPedido = "{\"pedidoVentaId\":" + pedido + ",\"lineas\":[" + linea.formatted(2, 0)
                    + "],\"pagos\":[{\"medio\":\"TRANSFERENCIA\",\"monto\":23860,\"referencia\":\"T-9\"}]}";
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-6")
                            .contentType(json).content(cobrarPedido))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.vendedor").exists())
                    .andExpect(jsonPath("$.pedidoVentaId").value(pedido));
            mvc.perform(get("/api/pedidos-venta/" + pedido).header(HttpHeaders.AUTHORIZATION, vendedorA))
                    .andExpect(jsonPath("$.estado").value("COBRADO"));
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", "k-7")
                            .contentType(json).content(cobrarPedido))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PEDIDO_NO_PENDIENTE"));
            mvc.perform(get("/api/ventas?estado=CONFIRMADA").header(HttpHeaders.AUTHORIZATION, vendedorA))
                    .andExpect(jsonPath("$.totalElementos").value(1));

            // el cajero ve las ventas que él cobró (de cualquier día, con filtros); las de otro cajero solo por consecutivo
            mvc.perform(get("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(4));
            mvc.perform(get("/api/ventas?estado=ANULADA&desde=2020-01-01&hasta=2099-12-31")
                            .header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/ventas?consecutivo=v1-000001").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.contenido[0].id").value(venta1));
            // otro cajero de la misma empresa: no ve las ventas ajenas sin consecutivo, pero sí encuentra una con él
            String otroCajero = token(empresaA, usuarioA, "CAJERO");
            // (este usuario fue el vendedor del pedido cobrado: ve esa venta como vendida por él, ninguna más)
            mvc.perform(get("/api/ventas").header(HttpHeaders.AUTHORIZATION, otroCajero))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + venta1 + ")]").isEmpty());
            mvc.perform(get("/api/ventas?consecutivo=v1-000001").header(HttpHeaders.AUTHORIZATION, otroCajero))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(venta1));
            // el consecutivo "empieza por": el prefijo solo trae las propias; el supervisor ve todas
            mvc.perform(get("/api/ventas?consecutivo=v1-").header(HttpHeaders.AUTHORIZATION, otroCajero))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + venta1 + ")]").isEmpty());
            mvc.perform(get("/api/ventas?consecutivo=v1-&size=10").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(4))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + venta1 + ")]").isNotEmpty());
            mvc.perform(get("/api/ventas?consecutivo=v1-").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(4));
            mvc.perform(get("/api/ventas?consecutivo=zz-").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            // CAJERO y VENDEDOR a la vez, sin ser vendedor de nada: ve lo que cobró (antes no veía ninguna)
            String cajeroVendedor = token(empresaA, usuarioA2, "CAJERO", "VENDEDOR");
            mvc.perform(get("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroVendedor))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(4));
            mvc.perform(get("/api/ventas?consecutivo=v1-").header(HttpHeaders.AUTHORIZATION, cajeroVendedor))
                    .andExpect(jsonPath("$.totalElementos").value(4));
            // el prefijo nunca cruza de empresa
            String duenoBPrefijo = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/ventas?consecutivo=v1-").header(HttpHeaders.AUTHORIZATION, duenoBPrefijo))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/ventas?consecutivo=v1-").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO", "VENDEDOR")))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            // spec 021: sí lista las facturas de su turno abierto, con sus medios de pago; ningún otro turno
            mvc.perform(get("/api/ventas?turnoId=" + turno + "&size=20").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(4))
                    .andExpect(jsonPath("$.contenido[?(@.id==" + venta1 + ")].medios[0]").value("EFECTIVO"));
            mvc.perform(get("/api/ventas?turnoId=" + (turno + 1000)).header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/ventas?turnoId=" + turno).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/ventas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.totalElementos").value(4));

            // nada cruza de empresa: B no ve las ventas ni los pedidos de A, ni vende ni pide productos de A
            String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/ventas/" + venta1).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(get("/api/ventas").header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/pedidos-venta/" + pedido).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(post("/api/pedidos-venta").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "VENDEDOR"))
                            .contentType(json).content("{\"lineas\":[" + linea.formatted(1, 0) + "]}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO"))
                            .header("Idempotency-Key", "k-1").contentType(json).content(primera))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_NO_ABIERTO"));

            // dos cajas venden a la vez la última unidad: una pasa, la otra no; el stock nunca queda negativo
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = 1 WHERE producto_id = ? AND bodega_id = ?", productoA, bodegaA);
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO"))
                            .contentType(json).content("{\"cajaId\":" + caja2 + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated());
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> estados = new java.util.ArrayList<>();
            for (Long cajero : List.of(usuarioA, usuarioA2)) {
                estados.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, token(empresaA, cajero, "CAJERO"))
                            .header("Idempotency-Key", "ultima-" + cajero).contentType(json)
                            .content(venta.formatted(1, 0, "{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                            .andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            List<Integer> resultado = new java.util.ArrayList<>();
            for (var f : estados) {
                resultado.add(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertEquals(List.of(201, 409), resultado.stream().sorted().toList());
            assertEquals(0, java.math.BigDecimal.ZERO.compareTo(jdbc.queryForObject("SELECT cantidad FROM stock_producto_bodega "
                    + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA)));
            // los consecutivos de cada caja no tienen huecos
            assertEquals(List.of("V1-000001", "V1-000002", "V1-000003", "V1-000004"), jdbc.queryForList("SELECT consecutivo "
                    + "FROM venta WHERE caja_id = ? ORDER BY id", String.class, caja1).subList(0, 4));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'VENTA_CONFIRMAR'",
                    Integer.class, empresaA) >= 5);
        } finally {
            jdbc.update("UPDATE pedido_venta SET venta_id = NULL WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM pedido_venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM limite_descuento_rol WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo = 'VENTA'", empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE venta_linea SET presentacion_id = NULL WHERE presentacion_id IS NOT NULL");
            jdbc.update("UPDATE solicitud_compra_linea SET presentacion_id = NULL WHERE presentacion_id IS NOT NULL");
            jdbc.update("UPDATE rfq_linea SET presentacion_id = NULL WHERE presentacion_id IS NOT NULL");
            jdbc.update("UPDATE orden_compra_linea SET presentacion_id = NULL WHERE presentacion_id IS NOT NULL");
            jdbc.update("DELETE FROM producto_presentacion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL, tarifa_impuesto_id = ? WHERE id = ?", tarifaAntes, productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void anularYDevolverDejanStockYCajaExactosSinPasarLoVendidoNiCruzarEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Supplier<java.math.BigDecimal> stock = () -> jdbc.queryForObject("SELECT cantidad FROM "
                + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 10) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 10", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja dev\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"D1\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());
            // permiso de un solo uso del dueño para una acción sobre una venta
            java.util.function.BiFunction<String, Long, String> permiso = (accion, ventaId) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\""
                                            + accion + "\",\"turnoId\":" + turno + ",\"referenciaId\":" + ventaId + "}"))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            // vende y devuelve la respuesta de la venta
            java.util.function.BiFunction<String, String, com.fasterxml.jackson.databind.JsonNode> vender = (clave, cuerpo) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .header("Idempotency-Key", clave).contentType(json).content(cuerpo))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            String linea = "{\"productoId\":" + productoA + ",\"cantidad\":%s}";

            // 1) anular en el turno: exige permiso de otra persona; devuelve stock y efectivo; no se anula dos veces
            // vender por debajo del costo promedio no se impide: avisa al dueño (spec 008)
            jdbc.update("UPDATE producto SET costo_promedio = 12000 WHERE id = ?", productoA);
            int avisosAntes = jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'PRECIO_BAJO_COSTO' "
                    + "AND usuario_id = ?", Integer.class, usuarioA);
            com.fasterxml.jackson.databind.JsonNode v1 = vender.apply("dv-1", "{\"lineas\":[" + linea.formatted(2)
                    + "],\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":20000}]}");
            assertEquals(avisosAntes + 1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'PRECIO_BAJO_COSTO' "
                    + "AND usuario_id = ?", Integer.class, usuarioA));
            assertEquals(0, new java.math.BigDecimal("12000").compareTo(jdbc.queryForObject("SELECT costo_unitario FROM venta_linea "
                    + "WHERE venta_id = ?", java.math.BigDecimal.class, v1.get("id").asLong())), "la línea guarda el costo promedio del momento");
            jdbc.update("UPDATE producto SET costo_promedio = 6000 WHERE id = ?", productoA);
            long venta1 = v1.get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()));
            String anular = "{\"motivo\":\"El cliente desistió\",\"autorizacion\":\"%s\"}";
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted("no-sirve")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO"))
                            .contentType(json).content(anular.formatted("x")))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "CAJERO"))
                            .contentType(json).content(anular.formatted("x")))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted(permiso.apply("ANULAR_VENTA", venta1))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("ANULADA"))
                    .andExpect(jsonPath("$.motivoAnulacion").value("El cliente desistió"));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(stock.get()), "la anulación devuelve el stock");
            assertEquals(0, new java.math.BigDecimal("50000").compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja "
                    + "WHERE turno_id = ? AND medio_pago = 'EFECTIVO'", java.math.BigDecimal.class, turno)), "la caja vuelve a la base");
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted("x")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VENTA_ANULADA"));

            // 2) devolución parcial por el mismo medio (tarjeta); nunca más de lo vendido menos lo devuelto
            com.fasterxml.jackson.databind.JsonNode v2 = vender.apply("dv-2", "{\"lineas\":[" + linea.formatted(3)
                    + "],\"pagos\":[{\"medio\":\"TARJETA_CREDITO\",\"monto\":30000,\"ultimos4\":\"1111\",\"referencia\":\"Z9\"}]}");
            assertEquals("D1-000002", v2.get("consecutivo").asText(), "el consecutivo de la anulada no se reutiliza");
            long venta2 = v2.get("id").asLong();
            long linea2 = v2.get("lineas").get(0).get("id").asLong();
            String devolver = "{\"ventaId\":" + venta2 + ",\"motivo\":\"No le sirvió\",\"formaReembolso\":\"%s\",\"lineas\":[{"
                    + "\"ventaLineaId\":" + linea2 + ",\"cantidad\":%s,\"estadoProducto\":\"%s\"}],\"autorizacion\":\"%s\"}";
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(devolver.formatted("MISMO_MEDIO", 1, "BUENO", permiso.apply("DEVOLUCION", venta2))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.consecutivo").value(org.hamcrest.Matchers.startsWith("DV-")))
                    .andExpect(jsonPath("$.medioReembolso").value("TARJETA_CREDITO"))
                    .andExpect(jsonPath("$.totalReembolso").value(10000.0));
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()), "lo bueno vuelve a la bodega");
            assertEquals(0, new java.math.BigDecimal("-10000").compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja "
                    + "WHERE turno_id = ? AND tipo = 'DEVOLUCION' AND medio_pago = 'TARJETA_CREDITO'", java.math.BigDecimal.class, turno)));
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(devolver.formatted("EFECTIVO", 3, "BUENO", permiso.apply("DEVOLUCION", venta2))))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CANTIDAD_DEVOLUCION"));
            // el consumidor final no puede quedar con saldo a favor
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(devolver.formatted("SALDO_A_FAVOR", 1, "BUENO", permiso.apply("DEVOLUCION", venta2))))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SALDO_CONSUMIDOR_FINAL"));
            // lo dañado sin bodega de averías no reingresa; la última devolución toma exactamente lo que faltaba
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(devolver.formatted("EFECTIVO", 2, "DANADO", permiso.apply("DEVOLUCION", venta2))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.lineas[0].bodega").doesNotExist())
                    .andExpect(jsonPath("$.totalReembolso").value(20000.0));
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()), "lo dañado no vuelve al stock de venta");
            assertEquals(0, new java.math.BigDecimal("30000").compareTo(jdbc.queryForObject("SELECT SUM(l.valor) FROM "
                    + "devolucion_venta_linea l JOIN devolucion_venta d ON d.id = l.devolucion_id WHERE d.venta_id = ?",
                    java.math.BigDecimal.class, venta2)), "lo devuelto suma exactamente lo vendido");
            mvc.perform(get("/api/ventas/" + venta2).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.lineas[0].cantidadDevuelta").value(3.0))
                    .andExpect(jsonPath("$.totalDevuelto").value(30000.0));
            mvc.perform(post("/api/ventas/" + venta2 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted("x")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TIENE_DEVOLUCIONES"));

            // 3) saldo a favor para un cliente registrado
            long cliente = lector.readTree(mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"10203040\",\"nombre\":\"Cliente devolución\","
                                    + "\"aceptaDatos\":true}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            com.fasterxml.jackson.databind.JsonNode v3 = vender.apply("dv-3", "{\"clienteId\":" + cliente + ",\"lineas\":["
                    + linea.formatted(1) + "],\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":10000}]}");
            long venta3 = v3.get("id").asLong();
            String devolver3 = "{\"ventaId\":" + venta3 + ",\"motivo\":\"Cambio de opinión\",\"formaReembolso\":\"SALDO_A_FAVOR\","
                    + "\"lineas\":[{\"ventaLineaId\":" + v3.get("lineas").get(0).get("id").asLong()
                    + ",\"cantidad\":1,\"estadoProducto\":\"BUENO\"}],\"autorizacion\":\"%s\"}";
            long devolucion3 = lector.readTree(mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(devolver3.formatted(permiso.apply("DEVOLUCION", venta3))))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.medioReembolso").doesNotExist())
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("10000").compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM saldo_favor_cliente "
                    + "WHERE cliente_id = ?", java.math.BigDecimal.class, cliente)));

            // 4) dos devoluciones a la vez de la última unidad: solo una pasa
            com.fasterxml.jackson.databind.JsonNode v4 = vender.apply("dv-4", "{\"lineas\":[" + linea.formatted(1)
                    + "],\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":10000}]}");
            long venta4 = v4.get("id").asLong();
            String devolver4 = "{\"ventaId\":" + venta4 + ",\"motivo\":\"Duplicado\",\"formaReembolso\":\"EFECTIVO\",\"lineas\":[{"
                    + "\"ventaLineaId\":" + v4.get("lineas").get(0).get("id").asLong()
                    + ",\"cantidad\":1,\"estadoProducto\":\"BUENO\"}],\"autorizacion\":\"%s\"}";
            List<String> permisos = List.of(permiso.apply("DEVOLUCION", venta4), permiso.apply("DEVOLUCION", venta4));
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> estados = new java.util.ArrayList<>();
            for (String t : permisos) {
                estados.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(devolver4.formatted(t))).andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            List<Integer> resultado = new java.util.ArrayList<>();
            for (var f : estados) {
                resultado.add(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertEquals(List.of(201, 409), resultado.stream().sorted().toList());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM devolucion_venta WHERE venta_id = ?", Integer.class, venta4));

            // 5) la bodega de averías es de la empresa; nada de esto cruza a B
            mvc.perform(put("/api/cajas/configuracion").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"toleranciaDiferencia\":2000,\"bodegaAveriasId\":" + bodegaB + "}"))
                    .andExpect(status().isNotFound());
            String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/devoluciones/" + devolucion3).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(get("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get("/api/devoluciones?ventaId=" + venta2).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.totalElementos").value(2));

            // 6) la caja cuadra: base + ventas en efectivo − anulación − devoluciones en efectivo
            java.math.BigDecimal efectivo = jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja WHERE turno_id = ? "
                    + "AND medio_pago = 'EFECTIVO'", java.math.BigDecimal.class, turno);
            assertEquals(0, new java.math.BigDecimal("50000").subtract(new java.math.BigDecimal("20000"))
                    .add(new java.math.BigDecimal("10000")).add(new java.math.BigDecimal("10000"))
                    .subtract(new java.math.BigDecimal("10000")).compareTo(efectivo));

            // 7) en un turno cerrado no se anula: se devuelve
            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content("{\"contadoEfectivo\":" + efectivo + "}")).andExpect(status().isOk());
            mvc.perform(post("/api/ventas/" + venta4 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted("x")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_CERRADO"));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion IN ('VENTA_ANULAR', "
                    + "'VENTA_DEVOLVER')", Integer.class, empresaA) >= 5);
        } finally {
            jdbc.update("DELETE FROM saldo_favor_cliente WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM devolucion_venta_linea l JOIN devolucion_venta d ON d.id = l.devolucion_id "
                    + "WHERE d.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM devolucion_venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM cliente WHERE empresa_id IN (?, ?) AND numero_documento = '10203040'", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo IN ('VENTA', 'DEVOLUCION_VENTA')",
                    empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE empresa SET bodega_averias_id = NULL WHERE id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void elPagoSeCorrigeYLaFacturaDeOtroTurnoSeAnulaConPermisoSinDescuadrarNiCruzarEmpresas() throws Exception {
        // Spec 029 (D16): cambiar el método de pago y anular una factura de un turno cerrado
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Supplier<java.math.BigDecimal> stock = () -> jdbc.queryForObject("SELECT cantidad FROM "
                + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.BiFunction<Long, String, java.math.BigDecimal> saldo = (turnoId, medio) -> jdbc.queryForObject(
                "SELECT COALESCE(SUM(monto), 0) FROM movimiento_caja WHERE turno_id = ? AND medio_pago = ?",
                java.math.BigDecimal.class, turnoId, medio);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 10) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 10", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja pagos\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"P9\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno1 = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());
            java.util.function.Function<String, Long> vender = cuerpo -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .header("Idempotency-Key", "cp-" + cuerpo.hashCode()).contentType(json).content(cuerpo))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            String linea = "{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":%d}],\"pagos\":[%s]}";
            long venta1 = vender.apply(linea.formatted(2, "{\"medio\":\"EFECTIVO\",\"monto\":20000}"));
            long venta2 = vender.apply(linea.formatted(1, "{\"medio\":\"TARJETA_CREDITO\",\"monto\":10000}"));
            assertEquals(0, new java.math.BigDecimal("7").compareTo(stock.get()));
            String cambio = "{\"pagos\":[%s],\"motivo\":\"Marcó efectivo y era tarjeta\"%s}";
            String debito = "{\"medio\":\"TARJETA_DEBITO\",\"monto\":20000,\"referencia\":\"V77\"}";

            // 1) el cajero cambia el pago de su turno solo con el PIN del supervisor
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted(debito, "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_REQUERIDA"));
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted("{\"medio\":\"TARJETA_DEBITO\",\"monto\":19000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PAGOS_NO_CUADRAN"));
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted("{\"medio\":\"EFECTIVO\",\"monto\":20000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_CAMBIOS"));
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted("{\"medio\":\"CREDITO\",\"monto\":20000}", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PAGO_DE_CARTERA"));
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, duenoB)
                            .contentType(json).content(cambio.formatted(debito, "")))
                    .andExpect(status().isNotFound());
            String pin = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":"
                                    + "\"CAMBIAR_PAGO\",\"turnoId\":" + turno1 + ",\"referenciaId\":" + venta1 + "}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
            mvc.perform(post("/api/ventas/" + venta1 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted(debito, ",\"autorizacion\":\"" + pin + "\"")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(20000.0))
                    .andExpect(jsonPath("$.pagos.length()").value(1))
                    .andExpect(jsonPath("$.pagos[0].medio").value("TARJETA_DEBITO"))
                    .andExpect(jsonPath("$.cambiosPago.length()").value(1))
                    .andExpect(jsonPath("$.cambiosPago[0].antes.EFECTIVO").value(20000.0))
                    .andExpect(jsonPath("$.cambiosPago[0].despues.TARJETA_DEBITO").value(20000.0));
            assertEquals(0, new java.math.BigDecimal("50000").compareTo(saldo.apply(turno1, "EFECTIVO")), "el efectivo sale");
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(saldo.apply(turno1, "TARJETA_DEBITO")));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_caja WHERE turno_id = ? AND tipo = 'AJUSTE_PAGO'",
                    Integer.class, turno1));
            assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM venta_pago_cambio WHERE venta_id = ?", Long.class, venta1));

            // 2) se cierra el turno: el cajero ya no toca sus facturas
            mvc.perform(post("/api/turnos/" + turno1 + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content("{\"contadoEfectivo\":50000}")).andExpect(status().isOk());
            java.math.BigDecimal libroTurno1 = jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja WHERE turno_id = ?",
                    java.math.BigDecimal.class, turno1);
            mvc.perform(post("/api/ventas/" + venta2 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(cambio.formatted("{\"medio\":\"EFECTIVO\",\"monto\":10000}", "")))
                    .andExpect(status().isForbidden());
            String anular = "{\"motivo\":\"Factura duplicada de ayer\"}";
            mvc.perform(post("/api/ventas/" + venta1 + "/anular-otro-turno").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content(anular))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));

            // 3) el dueño (con permiso) necesita su propio turno abierto para anular o corregir
            mvc.perform(post("/api/ventas/" + venta1 + "/anular-otro-turno").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(anular))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_TURNO_ABIERTO"));
            long turno2 = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/ventas/" + venta1 + "/anular-otro-turno").header(HttpHeaders.AUTHORIZATION, duenoB)
                            .contentType(json).content(anular))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/ventas/" + venta1 + "/anular-otro-turno").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(anular))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("ANULADA"))
                    .andExpect(jsonPath("$.motivoAnulacion").value("Factura duplicada de ayer"));
            assertEquals(0, new java.math.BigDecimal("9").compareTo(stock.get()), "la anulación devuelve el stock");
            assertEquals(0, new java.math.BigDecimal("-20000").compareTo(saldo.apply(turno2, "TARJETA_DEBITO")),
                    "se revierte el pago vigente (tarjeta débito), no el original en efectivo");
            assertEquals(0, new java.math.BigDecimal("50000").compareTo(saldo.apply(turno2, "EFECTIVO")));
            assertEquals(0, libroTurno1.compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja WHERE turno_id = ?",
                    java.math.BigDecimal.class, turno1)), "el turno cerrado no cambia");

            // 4) el dueño corrige sin PIN el pago de una factura de un turno cerrado: el ajuste queda en su turno
            mvc.perform(post("/api/ventas/" + venta2 + "/cambiar-pago").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(cambio.formatted("{\"medio\":\"EFECTIVO\",\"monto\":10000}", "")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pagos[0].medio").value("EFECTIVO"))
                    .andExpect(jsonPath("$.cambiosPago[0].autorizadoPor").doesNotExist());
            assertEquals(0, new java.math.BigDecimal("60000").compareTo(saldo.apply(turno2, "EFECTIVO")));
            assertEquals(0, new java.math.BigDecimal("-10000").compareTo(saldo.apply(turno2, "TARJETA_CREDITO")));
            assertEquals(0, libroTurno1.compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja WHERE turno_id = ?",
                    java.math.BigDecimal.class, turno1)));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = "
                    + "'VENTA_CAMBIAR_PAGO'", Integer.class, empresaA));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM venta_pago_cambio WHERE empresa_id = ?", Integer.class,
                    empresaB));
        } finally {
            jdbc.update("DELETE FROM venta_pago_cambio WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo IN ('VENTA', 'DEVOLUCION_VENTA')",
                    empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void laVentaSinExistenciaDejaUnFaltanteQueSeRegularizaSoloSinStockNegativoNiCruzarEmpresas() throws Exception {
        // Spec 030 (D13): vender sin existencia con permiso y motivo; el stock nunca baja de cero
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String conPermiso = token(empresaA, usuarioA2, "CAJERO", "SUPERVISOR_VENTAS");
        String bodegueroA = token(empresaA, usuarioA, "ALMACENISTA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Supplier<java.math.BigDecimal> stock = () -> jdbc.queryForObject("SELECT cantidad FROM "
                + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Function<Long, java.math.BigDecimal> pendiente = venta -> jdbc.queryForObject(
                "SELECT COALESCE(SUM(pendiente), 0) FROM venta_sin_existencia WHERE venta_id = ?", java.math.BigDecimal.class, venta);
        java.util.function.Function<Long, String> estado = venta -> jdbc.queryForObject(
                "SELECT estado FROM venta_sin_existencia WHERE venta_id = ?", String.class, venta);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 2) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 2", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja faltantes\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"F3\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());
            java.util.function.BiFunction<String, Long, String> pin = (accion, ventaId) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\""
                                            + accion + "\",\"turnoId\":" + turno + ",\"referenciaId\":" + ventaId + "}"))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            String venta = "{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":%d%s}],"
                    + "\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":%d}]}";
            String marcada = ",\"sinExistencia\":true,\"motivoSinExistencia\":\"No registrado\"";
            java.util.function.BiFunction<String, String, org.springframework.test.web.servlet.ResultActions> vender = (quien, cuerpo) -> {
                try {
                    return mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, quien)
                            .header("Idempotency-Key", "se-" + java.util.UUID.randomUUID()).contentType(json).content(cuerpo));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            int avisosAntes = jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'VENTA_SIN_EXISTENCIA' "
                    + "AND empresa_id = ?", Integer.class, empresaA);

            // 1) sin marcar sigue el 409; marcada sin permiso 403; marcada sin motivo 400
            vender.apply(cajeroA, venta.formatted(5, "", 50000)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"));
            vender.apply(cajeroA, venta.formatted(5, marcada, 50000)).andExpect(status().isForbidden());
            vender.apply(conPermiso, venta.formatted(5, ",\"sinExistencia\":true", 50000)).andExpect(status().isBadRequest());

            // 2) con permiso: salen las 2 que hay y quedan 3 pendientes; se avisa a compras y bodega
            long venta1 = lector.readTree(vender.apply(conPermiso, venta.formatted(5, marcada, 50000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, java.math.BigDecimal.ZERO.compareTo(stock.get()), "el stock no baja de cero");
            assertEquals(0, new java.math.BigDecimal("3").compareTo(pendiente.apply(venta1)));
            assertEquals("PENDIENTE", estado.apply(venta1));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'VENTA_SIN_EXISTENCIA' "
                    + "AND empresa_id = ?", Integer.class, empresaA) > avisosAntes);

            // 3) entra mercancía: primero se descuenta el faltante (parcial y luego total)
            String ajuste = "{\"productoId\":" + productoA + ",\"tipo\":\"AJUSTE_POSITIVO\",\"bodegaDestinoId\":" + bodegaA
                    + ",\"cantidad\":%d,\"motivo\":\"Llegó la mercancía\"}";
            mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, bodegueroA).contentType(json)
                    .content(ajuste.formatted(2))).andExpect(status().isCreated());
            assertEquals(0, java.math.BigDecimal.ZERO.compareTo(stock.get()));
            assertEquals(0, java.math.BigDecimal.ONE.compareTo(pendiente.apply(venta1)));
            mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, bodegueroA).contentType(json)
                    .content(ajuste.formatted(4))).andExpect(status().isCreated());
            assertEquals(0, new java.math.BigDecimal("3").compareTo(stock.get()));
            assertEquals("REGULARIZADA", estado.apply(venta1));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE tipo = 'SALIDA_VENTA' "
                    + "AND referencia_tipo = 'VENTA' AND referencia_id = ?", Integer.class, venta1), "la venta y sus dos descuentos");

            // 4) anular una venta con faltante: el faltante se anula y solo vuelve lo que salió
            long venta2 = lector.readTree(vender.apply(conPermiso, venta.formatted(4, marcada, 40000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, java.math.BigDecimal.ONE.compareTo(pendiente.apply(venta2)));
            mvc.perform(post("/api/ventas/" + venta2 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"motivo\":\"El cliente desistió\",\"autorizacion\":\"" + pin.apply("ANULAR_VENTA", venta2) + "\"}"))
                    .andExpect(status().isOk());
            assertEquals("ANULADA", estado.apply(venta2));
            assertEquals(0, new java.math.BigDecimal("3").compareTo(stock.get()), "vuelven las 3 que salieron, no la que faltaba");

            // 5) devolución: lo devuelto descuenta primero el faltante y solo el resto entra
            long venta3 = lector.readTree(vender.apply(conPermiso, venta.formatted(4, marcada, 40000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long linea3 = jdbc.queryForObject("SELECT id FROM venta_linea WHERE venta_id = ?", Long.class, venta3);
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"ventaId\":" + venta3 + ",\"motivo\":\"No le sirvió\",\"formaReembolso\":\"EFECTIVO\","
                                    + "\"lineas\":[{\"ventaLineaId\":" + linea3 + ",\"cantidad\":2,\"estadoProducto\":\"BUENO\"}],"
                                    + "\"autorizacion\":\"" + pin.apply("DEVOLUCION", venta3) + "\"}"))
                    .andExpect(status().isCreated());
            assertEquals("ANULADA", estado.apply(venta3));
            assertEquals(0, java.math.BigDecimal.ONE.compareTo(stock.get()), "de 2 devueltas, 1 cubre el faltante y 1 entra");

            // 6) reporte: cada faltante con su estado; B no ve nada de A
            mvc.perform(get("/api/reportes/ventas-sin-existencia").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].estado").value("ANULADA"))
                    .andExpect(jsonPath("$[2].estado").value("REGULARIZADA"))
                    .andExpect(jsonPath("$[2].cantidad").value(3.0))
                    .andExpect(jsonPath("$[2].motivo").value("No registrado"));
            mvc.perform(get("/api/reportes/ventas-sin-existencia").param("estado", "PENDIENTE").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get("/api/reportes/ventas-sin-existencia").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM venta_sin_existencia WHERE empresa_id = ?", Integer.class,
                    empresaB));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM venta_sin_existencia WHERE empresa_id = ?", Integer.class,
                    empresaA));
        } finally {
            jdbc.update("DELETE FROM venta_sin_existencia WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM notificacion WHERE evento = 'VENTA_SIN_EXISTENCIA' AND empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM devolucion_venta_linea l JOIN devolucion_venta d ON d.id = l.devolucion_id "
                    + "WHERE d.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM devolucion_venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND (referencia_tipo IN ('VENTA', "
                    + "'DEVOLUCION_VENTA') OR motivo = 'Llegó la mercancía')", empresaA, empresaB);
            jdbc.update("DELETE FROM auditoria WHERE empresa_id IN (?, ?) AND accion = 'INVENTARIO_AJUSTE'", empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void elDomicilioContraentregaSaleVendidoSeCobraEnElTurnoDeQuienLoRecibeYNoCruzaEmpresas() throws Exception {
        // Spec 032 (D19): venta a domicilio, envío como servicio, estados, cobro contraentrega y devolución
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String repartidorA = token(empresaA, usuarioA2, "ALMACENISTA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        Long repartir = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'DOMICILIO_REPARTIR'", Long.class);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Supplier<java.math.BigDecimal> stock = () -> jdbc.queryForObject("SELECT cantidad FROM "
                + "stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 10) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 10", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja domicilios\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"D7\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            java.util.function.Supplier<java.math.BigDecimal> efectivo = () -> jdbc.queryForObject("SELECT SUM(monto) FROM "
                    + "movimiento_caja WHERE turno_id = ? AND medio_pago = 'EFECTIVO'", java.math.BigDecimal.class, turno);

            // 1) el envío es un producto servicio con su precio en la General
            long envio = lector.readTree(mvc.perform(put("/api/domicilios/envio").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"precio\":5000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.precio").value(5000.0))
                    .andReturn().getResponse().getContentAsString()).get("productoId").asLong();
            assertTrue(jdbc.queryForObject("SELECT es_servicio FROM producto WHERE id = ?", Boolean.class, envio));

            // 2) venta a domicilio contraentrega: sale vendida, el stock baja (el envío no) y la caja no recibe nada aún
            String venta = "{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":%d},{\"productoId\":" + envio
                    + ",\"cantidad\":1}],\"pagos\":[{\"medio\":\"%s\",\"monto\":%d}]%s}";
            String domicilio = ",\"domicilio\":{\"direccion\":\"Calle 10 # 4-21\",\"telefono\":\"3001234567\",\"referencia\":\"Portería\"}";
            java.util.function.Function<String, org.springframework.test.web.servlet.ResultActions> vender = cuerpo -> {
                try {
                    return mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .header("Idempotency-Key", "dm-" + java.util.UUID.randomUUID()).contentType(json).content(cuerpo));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            vender.apply(venta.formatted(2, "CONTRAENTREGA", 25000, "")).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CONTRAENTREGA_INVALIDA"));
            long venta1 = lector.readTree(vender.apply(venta.formatted(2, "CONTRAENTREGA", 25000, domicilio))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()), "el envío no mueve stock");
            assertEquals("DOMICILIO", jdbc.queryForObject("SELECT tipo_servicio FROM venta WHERE id = ?", String.class, venta1));
            assertEquals(0, new java.math.BigDecimal("50000").compareTo(efectivo.get()), "la contraentrega no entra aún");
            long dom1 = jdbc.queryForObject("SELECT id FROM domicilio WHERE venta_id = ?", Long.class, venta1);

            // 3) domiciliario interno: con el permiso suelto de repartir; solo ve lo suyo
            jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, TRUE)",
                    usuarioA2, repartir, empresaA);
            permisosService.limpiar();
            mvc.perform(get("/api/domicilios/domiciliarios").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$[?(@.id == " + usuarioA2 + ")]").isNotEmpty());
            mvc.perform(get("/api/domicilios").header(HttpHeaders.AUTHORIZATION, repartidorA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(post("/api/domicilios/" + dom1 + "/asignar").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"domiciliarioUsuarioId\":" + usuarioA2 + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ASIGNADO"));
            String estado = "{\"estado\":\"%s\",\"nota\":\"%s\"}";
            mvc.perform(get("/api/domicilios").header(HttpHeaders.AUTHORIZATION, repartidorA)).andExpect(jsonPath("$.length()").value(1));
            mvc.perform(post("/api/domicilios/" + dom1 + "/estado").header(HttpHeaders.AUTHORIZATION, repartidorA).contentType(json)
                    .content(estado.formatted("EN_CAMINO", ""))).andExpect(status().isOk());
            mvc.perform(post("/api/domicilios/" + dom1 + "/estado").header(HttpHeaders.AUTHORIZATION, repartidorA).contentType(json)
                    .content(estado.formatted("DEVUELTO", "No estaba el cliente"))).andExpect(status().isForbidden());
            mvc.perform(post("/api/domicilios/" + dom1 + "/estado").header(HttpHeaders.AUTHORIZATION, repartidorA).contentType(json)
                    .content(estado.formatted("ENTREGADO", "Recibió el portero"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.porCobrar").value(true));
            mvc.perform(post("/api/domicilios/" + dom1 + "/estado").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content(estado.formatted("EN_CAMINO", ""))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));

            // 4) el cajero cobra la contraentrega en su turno: la caja cuadra y la venta queda con el pago real
            String cobro = "{\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":%d}]}";
            mvc.perform(post("/api/domicilios/" + dom1 + "/cobrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content(cobro.formatted(20000))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PAGOS_NO_CUADRAN"));
            mvc.perform(post("/api/domicilios/" + dom1 + "/cobrar").header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                    .content(cobro.formatted(25000))).andExpect(status().isNotFound());
            mvc.perform(post("/api/domicilios/" + dom1 + "/cobrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content(cobro.formatted(25000))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.porCobrar").value(false))
                    .andExpect(jsonPath("$.eventos.length()").value(5));
            assertEquals(0, new java.math.BigDecimal("75000").compareTo(efectivo.get()));
            assertEquals("EFECTIVO", jdbc.queryForObject("SELECT medio FROM venta_pago WHERE venta_id = ?", String.class, venta1));
            mvc.perform(post("/api/domicilios/" + dom1 + "/cobrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content(cobro.formatted(25000))).andExpect(status().isConflict());

            // 5) un domicilio devuelto anula la venta y el stock vuelve; uno cancelado antes de salir, también
            long venta2 = lector.readTree(vender.apply(venta.formatted(1, "CONTRAENTREGA", 15000, domicilio))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long dom2 = jdbc.queryForObject("SELECT id FROM domicilio WHERE venta_id = ?", Long.class, venta2);
            assertEquals(0, new java.math.BigDecimal("7").compareTo(stock.get()));
            mvc.perform(post("/api/domicilios/" + dom2 + "/asignar").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"nombre\":\"Mensajería Rápida\",\"telefono\":\"3100000000\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.domiciliario").value("Mensajería Rápida"));
            mvc.perform(post("/api/domicilios/" + dom2 + "/estado").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content(estado.formatted("EN_CAMINO", ""))).andExpect(status().isOk());
            mvc.perform(post("/api/domicilios/" + dom2 + "/estado").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content(estado.formatted("DEVUELTO", "No estaba el cliente"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("DEVUELTO"));
            assertEquals("ANULADA", jdbc.queryForObject("SELECT estado FROM venta WHERE id = ?", String.class, venta2));
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()), "el devuelto regresa al stock");
            long venta3 = lector.readTree(vender.apply(venta.formatted(1, "CONTRAENTREGA", 15000, domicilio))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long dom3 = jdbc.queryForObject("SELECT id FROM domicilio WHERE venta_id = ?", Long.class, venta3);
            mvc.perform(post("/api/domicilios/" + dom3 + "/estado").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content(estado.formatted("CANCELADO", ""))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MOTIVO_OBLIGATORIO"));
            mvc.perform(post("/api/domicilios/" + dom3 + "/estado").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content(estado.formatted("CANCELADO", "El cliente ya no lo quiere"))).andExpect(status().isOk());
            assertEquals(0, new java.math.BigDecimal("8").compareTo(stock.get()));

            // 6) nada cruza a B
            mvc.perform(get("/api/domicilios/" + dom1).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(get("/api/domicilios").header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get("/api/domicilios/envio").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.productoId").doesNotExist());
            mvc.perform(get("/api/domicilios").header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(jsonPath("$.length()").value(3));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM domicilio_evento WHERE empresa_id = ?", Integer.class, empresaB));
        } finally {
            jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ? AND permiso_id = ?", usuarioA2, repartir);
            permisosService.limpiar();
            jdbc.update("DELETE FROM domicilio_evento WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM domicilio WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo = 'VENTA'", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM producto WHERE empresa_id IN (?, ?) AND codigo = 'ENVIO'", empresaA, empresaB);
            jdbc.update("DELETE FROM categoria_producto WHERE empresa_id IN (?, ?) AND nombre = 'Servicios'", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
        }
    }

    @Test
    void laRecepcionActualizaElCostoPromedioAunqueLleguenDosALaVez() throws Exception {
        String almacen = token(empresaA, usuarioA, "ALMACENISTA");
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ?", java.math.BigDecimal.class, productoA);
        List<Long> ordenes = new java.util.ArrayList<>();
        try {
            // existencia de 10 a $80; se deja solo esa bodega con stock para que la cuenta sea clara
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = 0 WHERE producto_id = ?", productoA);
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 10) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 10", empresaA, productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_promedio = 80 WHERE id = ?", productoA);
            Long[] o1 = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-COSTO-1");
            Long[] o2 = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-COSTO-2");
            Long[] o3 = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-COSTO-3");
            ordenes.addAll(List.of(o1[0], o2[0], o3[0]));
            jdbc.update("UPDATE orden_compra_linea SET precio_unitario = 120 WHERE id IN (?, ?)", o2[1], o3[1]);

            // 10 a $100: (10 × 80 + 10 × 100) ÷ 20 = 90
            recibir(o1[0], almacen, "{\"ordenLineaId\":" + o1[1] + ",\"cantidadRecibida\":10}");
            assertEquals(0, new java.math.BigDecimal("90").compareTo(jdbc.queryForObject("SELECT costo_promedio FROM producto "
                    + "WHERE id = ?", java.math.BigDecimal.class, productoA)));
            assertEquals(0, new java.math.BigDecimal("100").compareTo(jdbc.queryForObject("SELECT costo_unitario FROM "
                    + "movimiento_inventario WHERE tipo = 'ENTRADA_COMPRA' AND producto_id = ? ORDER BY id DESC LIMIT 1",
                    java.math.BigDecimal.class, productoA)), "la entrada guarda el costo de la compra");

            // dos recepciones a la vez de 10 a $120: en fila dan 100 y luego 105, nunca un costo que pierda una de las dos
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> estados = new java.util.ArrayList<>();
            for (Long[] o : List.of(o2, o3)) {
                estados.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(post("/api/ordenes/" + o[0] + "/recepciones").header(HttpHeaders.AUTHORIZATION, almacen)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"lineas\":[{\"ordenLineaId\":" + o[1] + ",\"cantidadRecibida\":10}]}"))
                            .andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            for (var f : estados) {
                assertEquals(201, f.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertEquals(0, new java.math.BigDecimal("105").compareTo(jdbc.queryForObject("SELECT costo_promedio FROM producto "
                    + "WHERE id = ?", java.math.BigDecimal.class, productoA)));
            assertEquals(0, new java.math.BigDecimal("40").compareTo(jdbc.queryForObject("SELECT cantidad FROM stock_producto_bodega "
                    + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA)));
            // el producto muestra su costo promedio; la empresa B no ve el de A (su producto conserva el suyo)
            mvc.perform(get("/api/productos/" + productoA).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(jsonPath("$.costoPromedio").value(105.0));
            mvc.perform(get("/api/productos/" + productoA).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isNotFound());
            assertNull(jdbc.queryForObject("SELECT costo_promedio FROM producto WHERE id = ?", java.math.BigDecimal.class, productoB));
        } finally {
            for (Long o : ordenes) {
                jdbc.update("DELETE FROM movimiento_inventario WHERE referencia_tipo = 'RECEPCION' AND referencia_id IN "
                        + "(SELECT id FROM recepcion WHERE orden_compra_id = ?)", o);
                jdbc.update("DELETE l FROM recepcion_linea l JOIN recepcion r ON r.id = l.recepcion_id WHERE r.orden_compra_id = ?", o);
                jdbc.update("DELETE FROM recepcion WHERE orden_compra_id = ?", o);
                jdbc.update("DELETE FROM evaluacion_proveedor WHERE orden_compra_id = ?", o);
                jdbc.update("DELETE FROM orden_compra_estado_historial WHERE orden_compra_id = ?", o);
                jdbc.update("DELETE FROM orden_compra_linea WHERE orden_compra_id = ?", o);
                jdbc.update("DELETE FROM orden_compra WHERE id = ?", o);
            }
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = 0 WHERE producto_id = ?", productoA);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_promedio = NULL, costo_referencia = NULL WHERE id = ?", productoA);
        }
    }

    /** Presentación "Caja de 100" de un producto, insertada por SQL; devuelve su id. */
    private Long sembrarCaja(Long empresa, Long producto, String codigoBarras) {
        jdbc.update("INSERT INTO producto_presentacion (empresa_id, producto_id, nombre, cantidad, codigo_barras) "
                + "VALUES (?, ?, 'Caja de 100', 100, ?)", empresa, producto, codigoBarras);
        return jdbc.queryForObject("SELECT id FROM producto_presentacion WHERE empresa_id = ? AND producto_id = ?",
                Long.class, empresa, producto);
    }

    /** Spec 045 (segunda parte): comprar por presentación guarda unidades con foto y no cruza empresas. */
    @Test
    void laSolicitudPorPresentacionGuardaUnidadesConFotoYNoUsaLaPresentacionDeOtraEmpresa() throws Exception {
        Long centroA = centroDe(empresaA);
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoA);
        Long centroOriginal = jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class,
                usuarioA);
        String solicitanteA = token(empresaA, usuarioA, "SOLICITANTE");
        String json = MediaType.APPLICATION_JSON_VALUE;
        try {
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroA, usuarioA);
            Long cajaA = sembrarCaja(empresaA, productoA, "CAJA-045C");
            Long cajaB = sembrarCaja(empresaB, productoB, "CAJA-045D");
            String cuerpo = "{\"motivo\":\"Prueba presentaciones\",\"fechaRequerida\":\"2099-01-15\",\"lineas\":[{"
                    + "\"productoId\":" + productoA + ",\"unidadMedidaId\":" + unidad + ",\"cantidad\":2,"
                    + "\"presentacionId\":%d}]}";

            // con la presentación de otra empresa: 404 (no se sabe si existe)
            mvc.perform(post("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, solicitanteA).contentType(json)
                            .content(cuerpo.formatted(cajaB)))
                    .andExpect(status().isNotFound());
            // con la propia: 2 cajas de 100 quedan como 200 unidades con la foto
            String respuesta = mvc.perform(post("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, solicitanteA)
                            .contentType(json).content(cuerpo.formatted(cajaA)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.lineas[0].cantidad").value(200.0))
                    .andExpect(jsonPath("$.lineas[0].presentacionNombre").value("Caja de 100"))
                    .andExpect(jsonPath("$.lineas[0].cantidadPresentaciones").value(2.0))
                    .andReturn().getResponse().getContentAsString();
            Long solicitud = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("200").compareTo(jdbc.queryForObject("SELECT cantidad FROM "
                    + "solicitud_compra_linea WHERE solicitud_compra_id = ?", java.math.BigDecimal.class, solicitud)));
            assertEquals("Caja de 100", jdbc.queryForObject("SELECT presentacion_nombre FROM solicitud_compra_linea "
                    + "WHERE solicitud_compra_id = ? AND presentacion_id = ?", String.class, solicitud, cajaA));
            // la empresa B no ve la solicitud de A
            mvc.perform(get("/api/solicitudes/" + solicitud).header(HttpHeaders.AUTHORIZATION,
                            token(empresaB, usuarioB, "SOLICITANTE")))
                    .andExpect(status().isNotFound());
        } finally {
            jdbc.update("UPDATE solicitud_compra_linea SET presentacion_id = NULL WHERE presentacion_id IS NOT NULL");
            jdbc.update("DELETE FROM producto_presentacion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE solicitud_compra SET estado = 'CANCELADA' WHERE centro_costo_id = ? "
                    + "AND estado IN ('PENDIENTE_APROBACION', 'APROBADA', 'ADJUDICADA')", centroA);
            jdbc.update("UPDATE usuario SET centro_costo_id = ? WHERE id = ?", centroOriginal, usuarioA);
        }
    }

    /** Spec 045 (segunda parte): recibir 2 cajas de 100 sube 200 unidades solo en la empresa dueña de la orden. */
    @Test
    void laRecepcionEnCajasSubeUnidadesEnLaEmpresaDeLaOrdenYOtraEmpresaNoPuedeRecibirla() throws Exception {
        String almacen = token(empresaA, usuarioA, "ALMACENISTA");
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        Long orden = null;
        try {
            Long[] o = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-CAJAS-1");
            orden = o[0];
            jdbc.update("UPDATE orden_compra_linea SET cantidad = 200, subtotal = 20000, presentacion_nombre = 'Caja de 100', "
                    + "presentacion_unidades = 100 WHERE id = ?", o[1]);

            // la empresa B no puede recibir la orden de A, ni contando en cajas
            mvc.perform(post("/api/ordenes/" + orden + "/recepciones")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ALMACENISTA"))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"lineas\":[{\"ordenLineaId\":" + o[1]
                                    + ",\"cantidadRecibida\":2,\"enPresentaciones\":true}]}"))
                    .andExpect(status().isNotFound());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM recepcion WHERE orden_compra_id = ?", Integer.class,
                    orden));

            // A cuenta 2 cajas: entran 200 unidades en movimiento_inventario de A
            mvc.perform(post("/api/ordenes/" + orden + "/recepciones").header(HttpHeaders.AUTHORIZATION, almacen)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"lineas\":[{\"ordenLineaId\":" + o[1]
                                    + ",\"cantidadRecibida\":2,\"enPresentaciones\":true}]}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.lineas[0].cantidadAceptada").value(200.0))
                    .andExpect(jsonPath("$.lineas[0].aceptadaPresentaciones").value(2.0));
            assertEquals(0, new java.math.BigDecimal("200").compareTo(jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) "
                    + "FROM movimiento_inventario WHERE empresa_id = ? AND producto_id = ? AND tipo = 'ENTRADA_COMPRA' "
                    + "AND referencia_tipo = 'RECEPCION' AND referencia_id IN (SELECT id FROM recepcion WHERE "
                    + "orden_compra_id = ?)", java.math.BigDecimal.class, empresaA, productoA, orden)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE empresa_id = ? AND "
                    + "referencia_tipo = 'RECEPCION' AND referencia_id IN (SELECT id FROM recepcion WHERE orden_compra_id = ?)",
                    Integer.class, empresaB, orden));
            assertEquals(0, stockAntes.add(new java.math.BigDecimal("200")).compareTo(jdbc.queryForObject(
                    "SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?",
                    java.math.BigDecimal.class, productoA, bodegaA)));
        } finally {
            if (orden != null) {
                jdbc.update("DELETE FROM movimiento_inventario WHERE referencia_tipo = 'RECEPCION' AND referencia_id IN "
                        + "(SELECT id FROM recepcion WHERE orden_compra_id = ?)", orden);
                jdbc.update("DELETE l FROM recepcion_linea l JOIN recepcion r ON r.id = l.recepcion_id WHERE r.orden_compra_id = ?", orden);
                jdbc.update("DELETE FROM recepcion WHERE orden_compra_id = ?", orden);
                jdbc.update("DELETE FROM evaluacion_proveedor WHERE orden_compra_id = ?", orden);
                jdbc.update("DELETE FROM orden_compra_estado_historial WHERE orden_compra_id = ?", orden);
                jdbc.update("DELETE FROM orden_compra_linea WHERE orden_compra_id = ?", orden);
                jdbc.update("DELETE FROM orden_compra WHERE id = ?", orden);
            }
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_promedio = NULL, costo_referencia = NULL WHERE id = ?", productoA);
        }
    }

    /** Spec 045 (T7-bis): el código de barras de una presentación solo bloquea dentro de su empresa. */
    @Test
    void elCodigoDeBarrasDeUnaPresentacionNoBloqueaAOtraEmpresaPeroSiALaPropia() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        Long tarifaA = jdbc.queryForObject("SELECT tarifa_impuesto_id FROM producto WHERE id = ?", Long.class, productoA);
        Long tarifaB = jdbc.queryForObject("SELECT tarifa_impuesto_id FROM producto WHERE id = ?", Long.class, productoB);
        boolean listaSembrada = jdbc.update("INSERT INTO lista_precio (empresa_id, nombre, es_general) SELECT ?, 'General', 1 "
                + "FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM lista_precio WHERE empresa_id = ? AND es_general = 1)",
                empresaB, empresaB) > 0;
        try {
            sembrarCaja(empresaA, productoA, "CAJA-045E");
            // A: ya lo usa su propia presentación
            mvc.perform(put("/api/ventas/productos/" + productoA).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"vendible\":true,\"precioIncluyeImpuesto\":false,\"codigoBarras\":\"CAJA-045E\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CODIGO_BARRAS_DUPLICADO"));
            // B: otra empresa, el mismo código es libre
            mvc.perform(put("/api/ventas/productos/" + productoB).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                            .content("{\"vendible\":true,\"precioIncluyeImpuesto\":false,\"codigoBarras\":\"CAJA-045E\"}"))
                    .andExpect(status().isOk());
            assertEquals("CAJA-045E", jdbc.queryForObject("SELECT codigo_barras FROM producto WHERE id = ?", String.class,
                    productoB));
        } finally {
            jdbc.update("DELETE FROM producto_presentacion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            if (listaSembrada) {
                jdbc.update("DELETE FROM lista_precio WHERE empresa_id = ? AND es_general = 1", empresaB);
            }
            jdbc.update("UPDATE producto SET codigo_barras = NULL, vendible = FALSE, tarifa_impuesto_id = ? WHERE id = ?",
                    tarifaA, productoA);
            jdbc.update("UPDATE producto SET codigo_barras = NULL, vendible = FALSE, tarifa_impuesto_id = ? WHERE id = ?",
                    tarifaB, productoB);
        }
    }

    @Test
    void laVentaACreditoRespetaCupoYMoraYLosAbonosEntranALaCajaSinCruzarEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String cajero2 = token(empresaA, usuarioA, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 20) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 20", empresaA, productoA, bodegaA);
            List<Long> cajas = new java.util.ArrayList<>();
            for (String prefijo : List.of("K1", "K2")) {
                cajas.add(lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                                .content("{\"nombre\":\"Caja " + prefijo + "\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                        + ",\"prefijoConsecutivo\":\"" + prefijo + "\",\"topeEfectivo\":0}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong());
            }
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"cajaId\":" + cajas.get(0) + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajero2).contentType(json)
                    .content("{\"cajaId\":" + cajas.get(1) + ",\"baseApertura\":0}")).andExpect(status().isCreated());
            // cliente con cupo de 30.000 a 30 días (el cupo lo fija el dueño)
            long cliente = lector.readTree(mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"tipoDocumento\":\"CC\",\"numeroDocumento\":\"55667788\",\"nombre\":\"Ferretería cliente\","
                                    + "\"aceptaDatos\":true,\"cupoCredito\":30000,\"plazoDias\":30}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String credito = "{\"clienteId\":%s,\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":%s}],"
                    + "\"pagos\":[{\"medio\":\"CREDITO\",\"monto\":%s}]}";
            java.util.function.BiFunction<String, String, org.springframework.test.web.servlet.ResultActions> vender = (clave, cuerpo) -> {
                try {
                    return mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA).header("Idempotency-Key", clave)
                            .contentType(json).content(cuerpo));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };

            // 1) nunca al consumidor final; con cliente crea su cuenta y no entra a la caja
            vender.apply("cr-0", "{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":1}],\"pagos\":[{\"medio\":\"CREDITO\","
                    + "\"monto\":10000}]}").andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CREDITO_SIN_CLIENTE"));
            long venta1 = lector.readTree(vender.apply("cr-1", credito.formatted(cliente, 2, 20000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(jdbc.queryForObject("SELECT saldo FROM cuenta_por_cobrar "
                    + "WHERE venta_id = ?", java.math.BigDecimal.class, venta1)));
            assertEquals(java.time.LocalDate.now().plusDays(30), jdbc.queryForObject("SELECT vence_en FROM cuenta_por_cobrar "
                    + "WHERE venta_id = ?", java.time.LocalDate.class, venta1));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_caja WHERE turno_id = ? AND tipo = 'VENTA'",
                    Integer.class, turno));
            // 2) el cupo no se pasa: quedan 10.000
            vender.apply("cr-2", credito.formatted(cliente, 2, 20000))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUPO_INSUFICIENTE"));
            mvc.perform(post("/api/ventas/cotizar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"clienteId\":" + cliente + ",\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":1}]}"))
                    .andExpect(jsonPath("$.creditoDisponible").value(10000.0))
                    .andExpect(jsonPath("$.creditoBloqueado").value(false));

            // 3) dos cajas venden a crédito a la vez y juntas pasarían el cupo: una se rechaza
            java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            List<java.util.concurrent.Future<Integer>> estados = new java.util.ArrayList<>();
            for (String t : List.of(cajeroA, cajero2)) {
                estados.add(hilos.submit(() -> {
                    salida.await();
                    return mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, t).header("Idempotency-Key", "cr-par-" + t.hashCode())
                            .contentType(json).content(credito.formatted(cliente, 1, 10000))).andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();
            List<Integer> resultado = new java.util.ArrayList<>();
            for (var f : estados) {
                resultado.add(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            hilos.shutdown();
            assertEquals(List.of(201, 409), resultado.stream().sorted().toList());
            assertEquals(0, new java.math.BigDecimal("30000").compareTo(jdbc.queryForObject("SELECT SUM(saldo) FROM cuenta_por_cobrar "
                    + "WHERE cliente_id = ? AND estado = 'ABIERTA'", java.math.BigDecimal.class, cliente)));

            // 4) abono: entra a la caja, se aplica a la cuenta más antigua y no puede pasar lo que debe
            mvc.perform(post("/api/abonos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"clienteId\":" + cliente + ",\"valor\":30001,\"medioPago\":\"EFECTIVO\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ABONO_EXCEDE"));
            long abono = lector.readTree(mvc.perform(post("/api/abonos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"clienteId\":" + cliente + ",\"valor\":5000,\"medioPago\":\"EFECTIVO\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.consecutivo").value(org.hamcrest.Matchers.startsWith("AB-")))
                    .andExpect(jsonPath("$.aplicaciones[0].cuentaId").value(jdbc.queryForObject("SELECT id FROM cuenta_por_cobrar "
                            + "WHERE venta_id = ?", Long.class, venta1)))
                    .andExpect(jsonPath("$.saldoPendiente").value(25000.0))
                    .andReturn().getResponse().getContentAsString()).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("5000").compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM movimiento_caja "
                    + "WHERE turno_id = ? AND tipo = 'ABONO_CARTERA'", java.math.BigDecimal.class, turno)));
            mvc.perform(get("/api/abonos/" + abono + "/recibo").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.valor").value(5000.0));

            // 5) mora: una cuenta vencida bloquea el crédito y avisa; el dueño lo habilita hasta una fecha
            jdbc.update("UPDATE cuenta_por_cobrar SET vence_en = ? WHERE venta_id = ?", java.time.LocalDate.now().minusDays(3), venta1);
            int avisos = jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'CREDITO_BLOQUEADO' AND usuario_id = ?",
                    Integer.class, usuarioA);
            vender.apply("cr-3", credito.formatted(cliente, "0.5", 5000))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CLIENTE_EN_MORA"));
            assertEquals(avisos + 1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'CREDITO_BLOQUEADO' "
                    + "AND usuario_id = ?", Integer.class, usuarioA), "el aviso queda aunque la venta se rechace");
            String excepcion = "{\"hasta\":\"" + java.time.LocalDate.now() + "\",\"motivo\":\"Paga el viernes, cliente de años\"}";
            mvc.perform(put("/api/cartera/clientes/" + cliente + "/excepcion").header(HttpHeaders.AUTHORIZATION, cajeroA)
                    .contentType(json).content(excepcion)).andExpect(status().isForbidden());
            mvc.perform(put("/api/cartera/clientes/" + cliente + "/excepcion").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content(excepcion))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.enMora").value(true)).andExpect(jsonPath("$.bloqueado").value(false));
            long venta3 = lector.readTree(vender.apply("cr-3", credito.formatted(cliente, "0.5", 5000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

            // 6) edades: la cartera suma lo mismo por tramos que el saldo total
            mvc.perform(get("/api/cartera").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.saldo").value(30000.0))
                    .andExpect(jsonPath("$.d1a30").value(15000.0))
                    .andExpect(jsonPath("$.alDia").value(15000.0))
                    .andExpect(jsonPath("$.enMora").value(1))
                    .andExpect(jsonPath("$.clientes[?(@.clienteId==" + cliente + ")].excepcionPor").isNotEmpty());
            mvc.perform(get("/api/cartera/clientes/" + cliente).header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$.cuentas.length()").value(3))
                    .andExpect(jsonPath("$.abonos.length()").value(1));

            // 7) anular: la venta sin abonos anula su cuenta; la que ya recibió abonos no se anula
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());
            java.util.function.Function<Long, String> permiso = ventaId -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":"
                                            + "\"ANULAR_VENTA\",\"turnoId\":" + turno + ",\"referenciaId\":" + ventaId + "}"))
                            .andReturn().getResponse().getContentAsString()).get("token").asText();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            String anular = "{\"motivo\":\"Se cobró a quien no era\",\"autorizacion\":\"%s\"}";
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted(permiso.apply(venta1))))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUENTA_CON_ABONOS"));
            mvc.perform(post("/api/ventas/" + venta3 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(anular.formatted(permiso.apply(venta3))))
                    .andExpect(status().isOk());
            assertEquals("ANULADA", jdbc.queryForObject("SELECT estado FROM cuenta_por_cobrar WHERE venta_id = ?", String.class, venta3));

            // 7b) la misma clave con otro carrito no devuelve la venta vieja como si fuera la nueva
            vender.apply("cr-1", credito.formatted(cliente, 1, 10000))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CLAVE_REPETIDA"));

            // 7c) devolver una venta a crédito, aunque se pida en efectivo, rebaja su deuda y no saca plata de la caja
            com.fasterxml.jackson.databind.JsonNode v4 = lector.readTree(vender.apply("cr-4", credito.formatted(cliente, "0.5", 5000))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
            long venta4 = v4.get("id").asLong();
            String permisoDevolucion = lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\"DEVOLUCION\","
                                    + "\"turnoId\":" + turno + ",\"referenciaId\":" + venta4 + "}"))
                    .andReturn().getResponse().getContentAsString()).get("token").asText();
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"ventaId\":" + venta4 + ",\"motivo\":\"No era la medida\",\"formaReembolso\":\"EFECTIVO\","
                                    + "\"lineas\":[{\"ventaLineaId\":" + v4.get("lineas").get(0).get("id").asLong()
                                    + ",\"cantidad\":0.5,\"estadoProducto\":\"BUENO\"}],\"autorizacion\":\"" + permisoDevolucion + "\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.totalReembolso").value(5000.0))
                    .andExpect(jsonPath("$.medioReembolso").doesNotExist());
            assertEquals("PAGADA", jdbc.queryForObject("SELECT estado FROM cuenta_por_cobrar WHERE venta_id = ?", String.class, venta4));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_caja WHERE turno_id = ? AND tipo = 'DEVOLUCION'",
                    Integer.class, turno), "nada sale de la caja por una venta que no se pagó");

            // 7d) un abono con tarjeta exige la referencia del pago
            mvc.perform(post("/api/abonos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"clienteId\":" + cliente + ",\"valor\":1000,\"medioPago\":\"TARJETA_DEBITO\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("REFERENCIA_REQUERIDA"));

            // 8) el saldo a favor se usa como medio de pago y no se gasta dos veces
            jdbc.update("INSERT INTO saldo_favor_cliente (empresa_id, cliente_id, monto, motivo) VALUES (?, ?, 3000, 'Prueba')",
                    empresaA, cliente);
            String conSaldo = "{\"clienteId\":" + cliente + ",\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":1}],"
                    + "\"pagos\":[{\"medio\":\"SALDO_FAVOR\",\"monto\":3000},{\"medio\":\"EFECTIVO\",\"monto\":7000}]}";
            vender.apply("sf-1", conSaldo).andExpect(status().isCreated());
            assertEquals(0, java.math.BigDecimal.ZERO.compareTo(jdbc.queryForObject("SELECT SUM(monto) FROM saldo_favor_cliente "
                    + "WHERE cliente_id = ?", java.math.BigDecimal.class, cliente)));
            vender.apply("sf-2", conSaldo).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SALDO_FAVOR_INSUFICIENTE"));

            // 9) nada de la cartera cruza a B
            String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
            mvc.perform(get("/api/cartera/clientes/" + cliente).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(get("/api/abonos/" + abono + "/recibo").header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isNotFound());
            mvc.perform(get("/api/cartera").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.clientes[?(@.clienteId==" + cliente + ")]").isEmpty());
            mvc.perform(put("/api/cartera/clientes/" + cliente + "/excepcion").header(HttpHeaders.AUTHORIZATION, duenoB)
                    .contentType(json).content(excepcion)).andExpect(status().isNotFound());
        } finally {
            jdbc.update("DELETE a FROM abono_aplicacion a JOIN abono_cliente b ON b.id = a.abono_id WHERE b.empresa_id IN (?, ?)",
                    empresaA, empresaB);
            jdbc.update("DELETE FROM abono_cliente WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM cuenta_por_cobrar WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM saldo_favor_cliente WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM devolucion_venta_linea l JOIN devolucion_venta d ON d.id = l.devolucion_id "
                    + "WHERE d.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM devolucion_venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM cliente WHERE empresa_id IN (?, ?) AND numero_documento = '55667788'", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo IN ('VENTA', 'DEVOLUCION_VENTA')",
                    empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void losReportesDeVentasYCajaCuadranYElCuadreDiarioDetectaLoQueNoCuadraSinCruzarEmpresas() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String hoy = java.time.LocalDate.now().toString();
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.Function<String, com.fasterxml.jackson.databind.JsonNode> leer = url -> {
            try {
                return lector.readTree(mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };
        java.util.function.Function<com.fasterxml.jackson.databind.JsonNode, java.math.BigDecimal> dinero =
                n -> new java.math.BigDecimal(n.asText());
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 20) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 20", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja reportes\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"R1\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA)
                            .contentType(json).content("{\"cajaId\":" + caja + ",\"baseApertura\":50000}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());
            java.util.function.BiFunction<String, Long, String> permiso = (accion, ventaId) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\""
                                            + accion + "\",\"turnoId\":" + turno + ",\"referenciaId\":" + ventaId + "}"))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("token").asText();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            java.util.function.BiFunction<String, String, com.fasterxml.jackson.databind.JsonNode> vender = (clave, cuerpo) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .header("Idempotency-Key", clave).contentType(json).content(cuerpo))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            String linea = "{\"productoId\":" + productoA + ",\"cantidad\":%s}";

            // Ventas del día: 2 en efectivo, 3 con tarjeta (luego se devuelve 1) y 1 anulada que no cuenta
            long venta1 = vender.apply("rp-1", "{\"lineas\":[" + linea.formatted(2)
                    + "],\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":20000}]}").get("id").asLong();
            com.fasterxml.jackson.databind.JsonNode v2 = vender.apply("rp-2", "{\"lineas\":[" + linea.formatted(3)
                    + "],\"pagos\":[{\"medio\":\"TARJETA_CREDITO\",\"monto\":30000,\"ultimos4\":\"4242\",\"referencia\":\"A1\"}]}");
            long venta2 = v2.get("id").asLong();
            mvc.perform(post("/api/devoluciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"ventaId\":" + venta2 + ",\"motivo\":\"No era el calibre\",\"formaReembolso\":\"MISMO_MEDIO\","
                                    + "\"lineas\":[{\"ventaLineaId\":" + v2.get("lineas").get(0).get("id").asLong()
                                    + ",\"cantidad\":1,\"estadoProducto\":\"BUENO\"}],\"autorizacion\":\""
                                    + permiso.apply("DEVOLUCION", venta2) + "\"}"))
                    .andExpect(status().isCreated());
            long venta3 = vender.apply("rp-3", "{\"lineas\":[" + linea.formatted(1)
                    + "],\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":10000}]}").get("id").asLong();
            mvc.perform(post("/api/ventas/" + venta3 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"motivo\":\"Se registró dos veces\",\"autorizacion\":\"" + permiso.apply("ANULAR_VENTA", venta3)
                                    + "\"}"))
                    .andExpect(status().isOk());

            // 1) ventas netas por producto: bruto 50.000, devuelto 10.000, 2 ventas, 4 unidades, costo 4 x 6.000
            com.fasterxml.jackson.databind.JsonNode porProducto = leer.apply("/api/reportes/ventas?agrupar=PRODUCTO");
            com.fasterxml.jackson.databind.JsonNode tot = porProducto.get("totales");
            assertEquals(2, tot.get("ventas").asLong(), "la venta anulada no cuenta");
            assertEquals(0, new java.math.BigDecimal("50000").compareTo(dinero.apply(tot.get("bruto"))));
            assertEquals(0, new java.math.BigDecimal("10000").compareTo(dinero.apply(tot.get("devoluciones"))));
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(tot.get("neto"))));
            assertEquals(0, new java.math.BigDecimal("24000").compareTo(dinero.apply(tot.get("costo"))), "costo guardado en la línea");
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(dinero.apply(tot.get("ticketPromedio"))));
            assertEquals(0, new java.math.BigDecimal("4").compareTo(dinero.apply(porProducto.get("filas").get(0).get("unidades"))));
            assertEquals(0, dinero.apply(tot.get("baseNeta")).subtract(dinero.apply(tot.get("costo")))
                    .compareTo(dinero.apply(tot.get("margen"))), "margen = base neta - costo");
            // 2) cualquier agrupación suma lo mismo, y por medio de pago también
            for (String a : List.of("DIA", "SEMANA", "MES", "CATEGORIA", "CLIENTE", "VENDEDOR", "CAJERO", "CAJA", "TIPO_SERVICIO",
                    "MEDIO_PAGO")) {
                com.fasterxml.jackson.databind.JsonNode r = leer.apply("/api/reportes/ventas?agrupar=" + a);
                java.math.BigDecimal suma = java.math.BigDecimal.ZERO;
                for (com.fasterxml.jackson.databind.JsonNode f : r.get("filas")) {
                    suma = suma.add(dinero.apply(f.get("neto")));
                }
                java.math.BigDecimal esperado = "MEDIO_PAGO".equals(a) ? dinero.apply(r.get("totales").get("neto"))
                        : dinero.apply(r.get("totales").get("neto")).subtract(dinero.apply(r.get("totales").get("redondeo")));
                assertEquals(0, esperado.compareTo(suma), "la suma por " + a + " cuadra con el total");
            }
            com.fasterxml.jackson.databind.JsonNode medios = leer.apply("/api/reportes/ventas?agrupar=MEDIO_PAGO");
            assertEquals("Efectivo", medios.get("filas").get(0).get("nombre").asText());
            // 2-bis) spec 034: por tipo de servicio todo es mostrador; el filtro por sede deja las ventas de la sede de A
            com.fasterxml.jackson.databind.JsonNode porServicio = leer.apply("/api/reportes/ventas?agrupar=TIPO_SERVICIO");
            assertEquals(1, porServicio.get("filas").size());
            assertEquals("Mostrador", porServicio.get("filas").get(0).get("nombre").asText());
            assertEquals(0, dinero.apply(porServicio.get("totales").get("neto")).compareTo(
                    dinero.apply(porServicio.get("filas").get(0).get("neto")).add(dinero.apply(porServicio.get("totales").get("redondeo")))));
            assertEquals(2, leer.apply("/api/reportes/ventas?agrupar=DIA&sedeId=" + sedeA).get("totales").get("ventas").asLong());
            // fuga por sede: A pide la sede de B (404), B pide la sede de A (404) y B con su sede no ve las ventas de A
            Long sedeB = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
            mvc.perform(get("/api/reportes/ventas?sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/ventas?sedeId=" + sedeA).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/exportaciones/reportes/ventas?formato=xlsx&sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/ventas?agrupar=PRODUCTO&sedeId=" + sedeB).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totales.ventas").value(0))
                    .andExpect(jsonPath("$.filas.length()").value(0));
            // costo y margen solo con REPORTE_MARGEN: el dueño los ve, el cajero no (ni en filas ni en totales)
            mvc.perform(get("/api/reportes/ventas?agrupar=PRODUCTO").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.totales.costo").isNotEmpty()).andExpect(jsonPath("$.filas[0].margen").isNotEmpty());
            mvc.perform(get("/api/reportes/ventas?agrupar=PRODUCTO").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totales.ventas").value(2))
                    .andExpect(jsonPath("$.totales.costo").doesNotExist()).andExpect(jsonPath("$.totales.margen").doesNotExist())
                    .andExpect(jsonPath("$.totales.baseSinCosto").doesNotExist())
                    .andExpect(jsonPath("$.filas[0].costo").doesNotExist()).andExpect(jsonPath("$.filas[0].margenPct").doesNotExist());
            // 3) el cajero ve lo suyo; un vendedor sin pedidos no ve nada
            mvc.perform(get("/api/reportes/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.soloPropio").value(true))
                    .andExpect(jsonPath("$.totales.ventas").value(2));
            mvc.perform(get("/api/reportes/ventas").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "VENDEDOR")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totales.ventas").value(0));
            mvc.perform(get("/api/reportes/caja").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            mvc.perform(get("/api/reportes/tablero/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/reportes/ventas?desde=" + hoy + "&hasta=2020-01-01").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isBadRequest());

            // 4) caja: el turno, la anulación y sus totales
            com.fasterxml.jackson.databind.JsonNode cajaR = leer.apply("/api/reportes/caja");
            assertEquals(1, cajaR.get("totales").get("turnos").asLong());
            assertEquals(1, cajaR.get("anulaciones").size());
            assertEquals(0, new java.math.BigDecimal("10000").compareTo(dinero.apply(cajaR.get("totales").get("anulaciones"))));
            assertEquals("Se registró dos veces", cajaR.get("anulaciones").get(0).get("motivo").asText());
            // ventas por turno (spec 023): el mismo turno, con la anulación descontada de sus ventas
            com.fasterxml.jackson.databind.JsonNode porTurno = leer.apply("/api/reportes/caja/turnos");
            assertEquals(1, porTurno.get("turnos").size());
            assertEquals(turno, porTurno.get("turnos").get(0).get("id").asLong());
            assertEquals(0, new java.math.BigDecimal("10000").compareTo(dinero.apply(porTurno.get("turnos").get(0).get("anulaciones"))));

            // 4-bis) spec 049: reporte de anuladas, por fecha de anulación, con totales, personas y permisos
            com.fasterxml.jackson.databind.JsonNode anu = leer.apply("/api/reportes/ventas/anuladas");
            assertEquals(1, anu.get("totales").get("anulaciones").asLong());
            assertEquals(0, new java.math.BigDecimal("10000").compareTo(dinero.apply(anu.get("totales").get("total"))));
            assertEquals(0, anu.get("totales").get("deTurnoCerrado").asLong());
            com.fasterxml.jackson.databind.JsonNode filaAnu = anu.get("pagina").get("contenido").get(0);
            assertEquals("Se registró dos veces", filaAnu.get("motivo").asText());
            assertEquals("MISMO_TURNO", filaAnu.get("origen").asText());
            assertEquals(venta3, filaAnu.get("ventaId").asLong());
            assertEquals(caja, filaAnu.get("cajaId").asLong());
            assertEquals(usuarioA2.longValue(), filaAnu.get("anuladaPorId").asLong());
            assertFalse(filaAnu.get("autorizadaPor").isNull(), "dice quién autorizó con su PIN");
            assertEquals(1, anu.get("porPersona").size());
            assertEquals(1, anu.get("porPersona").get(0).get("anulaciones").asLong());
            // una venta del mes pasado anulada hoy sale hoy; el filtro va por la fecha de anulación
            java.sql.Timestamp confirmadaVenta3 = jdbc.queryForObject("SELECT confirmada_en FROM venta WHERE id = ?",
                    java.sql.Timestamp.class, venta3);
            try {
                jdbc.update("UPDATE venta SET confirmada_en = ? WHERE id = ?",
                        java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusDays(40)), venta3);
                assertEquals(1, leer.apply("/api/reportes/ventas/anuladas?desde=" + hoy + "&hasta=" + hoy)
                        .get("totales").get("anulaciones").asLong());
                // hoy fue anulada: ayer no cuenta aunque la venta sea de hace 40 días
                String ayer = java.time.LocalDate.now().minusDays(1).toString();
                assertEquals(0, leer.apply("/api/reportes/ventas/anuladas?desde=" + ayer + "&hasta=" + ayer)
                        .get("totales").get("anulaciones").asLong());
            } finally {
                jdbc.update("UPDATE venta SET confirmada_en = ? WHERE id = ?", confirmadaVenta3, venta3);
            }
            // filtros de caja, cajero y quien anuló; los selectores no dependen de ellos
            assertEquals(1, leer.apply("/api/reportes/ventas/anuladas?cajaId=" + caja + "&cajeroId=" + usuarioA2
                    + "&anuladaPorId=" + usuarioA2 + "&sedeId=" + sedeA).get("totales").get("anulaciones").asLong());
            com.fasterxml.jackson.databind.JsonNode otroCajero = leer.apply("/api/reportes/ventas/anuladas?cajeroId=" + usuarioA);
            assertEquals(0, otroCajero.get("totales").get("anulaciones").asLong());
            assertEquals(1, otroCajero.get("cajeros").size());
            assertEquals(0, leer.apply("/api/reportes/ventas/anuladas?anuladaPorId=" + usuarioA).get("pagina").get("contenido").size());
            assertEquals(1, leer.apply("/api/reportes/ventas/anuladas?size=1").get("pagina").get("tamano").asInt());
            mvc.perform(get("/api/reportes/ventas/anuladas").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/reportes/ventas/anuladas?desde=" + hoy + "&hasta=2020-01-01")
                    .header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(status().isBadRequest());
            // fuga: la sede de B es 404 para A; B no ve nada de A ni exportando
            Long sedeBAnulaciones = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
            mvc.perform(get("/api/reportes/ventas/anuladas?sedeId=" + sedeBAnulaciones).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/reportes/ventas/anuladas").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totales.anulaciones").value(0))
                    .andExpect(jsonPath("$.pagina.contenido.length()").value(0))
                    .andExpect(jsonPath("$.porPersona.length()").value(0)).andExpect(jsonPath("$.cajas.length()").value(0));
            mvc.perform(get("/api/reportes/ventas/anuladas?cajaId=" + caja).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.totales.anulaciones").value(0));
            // exportación con el mismo filtro (Excel y PDF); formato inválido, sin permiso y de otra empresa
            mvc.perform(get("/api/exportaciones/reportes/ventas/anuladas?formato=xlsx").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("spreadsheetml")));
            mvc.perform(get("/api/exportaciones/reportes/ventas/anuladas?formato=pdf").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("pdf")));
            mvc.perform(get("/api/exportaciones/reportes/ventas/anuladas?formato=csv").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().is4xxClientError());
            mvc.perform(get("/api/exportaciones/reportes/ventas/anuladas?formato=xlsx").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/exportaciones/reportes/ventas/anuladas?formato=xlsx&sedeId=" + sedeBAnulaciones)
                    .header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(status().isNotFound());

            // 5) tablero del dueño: lo de hoy
            com.fasterxml.jackson.databind.JsonNode tablero = leer.apply("/api/reportes/tablero/ventas");
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(tablero.get("ventasHoy"))));
            assertEquals(2, tablero.get("numeroVentasHoy").asLong());
            assertEquals(productoA.longValue(), tablero.get("masVendidos").get(0).get("clave").asLong());

            // 5-bis) spec 040: resumen del tablero por periodo; sin meta ni historial no hay referencia
            String rt = "/api/reportes/tablero/ventas/resumen";
            com.fasterxml.jackson.databind.JsonNode hoyR = leer.apply(rt + "?periodo=HOY");
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(hoyR.get("neto"))));
            assertEquals(2, hoyR.get("ventas").asLong());
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(dinero.apply(hoyR.get("ticketPromedio"))));
            assertEquals(1, hoyR.get("anuladas").asLong(), "la venta anulada hoy cuenta como anulada");
            assertTrue(hoyR.path("referencia").isMissingNode() || hoyR.path("referencia").isNull());
            assertTrue(hoyR.path("avancePct").isMissingNode() || hoyR.path("avancePct").isNull());
            assertTrue(hoyR.get("serie").size() >= 15, "hoy va por hora, de 7 a. m. a 9 p. m. como mínimo");
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(hoyR.get("totalSerie"))));
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(hoyR.get("pico").get("neto"))));
            assertEquals(2, hoyR.get("porMedio").size());
            // el filtro por medio cambia la serie, no el medidor
            com.fasterxml.jackson.databind.JsonNode soloEfectivo = leer.apply(rt + "?periodo=HOY&medio=EFECTIVO");
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(dinero.apply(soloEfectivo.get("totalSerie"))));
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(soloEfectivo.get("neto"))));
            com.fasterxml.jackson.databind.JsonNode soloTarjeta = leer.apply(rt + "?periodo=HOY&medio=TARJETA_CREDITO");
            assertEquals(0, new java.math.BigDecimal("20000").compareTo(dinero.apply(soloTarjeta.get("totalSerie"))),
                    "30.000 cobrados menos 10.000 devueltos por la tarjeta");
            mvc.perform(get(rt + "?medio=PALOMITAS").header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(status().isBadRequest());
            // semana y mes van por día y cuentan los días del periodo para la meta
            com.fasterxml.jackson.databind.JsonNode mesR = leer.apply(rt + "?periodo=MES");
            assertEquals(java.time.LocalDate.now().getDayOfMonth(), mesR.get("serie").size());
            assertEquals(java.time.LocalDate.now().getDayOfMonth(), mesR.get("dias").asInt());
            assertEquals(0, new java.math.BigDecimal("40000").compareTo(dinero.apply(mesR.get("totalSerie"))));
            assertTrue(leer.apply(rt + "?periodo=SEMANA").get("dias").asInt() <= 7);
            // con meta: avance = neto / (meta x días)
            try {
                jdbc.update("UPDATE empresa SET meta_ventas_dia = 80000 WHERE id = ?", empresaA);
                com.fasterxml.jackson.databind.JsonNode conMeta = leer.apply(rt + "?periodo=HOY");
                assertEquals("META", conMeta.get("referencia").asText());
                assertEquals(0, new java.math.BigDecimal("80000").compareTo(dinero.apply(conMeta.get("objetivo"))));
                assertEquals(0, new java.math.BigDecimal("50").compareTo(dinero.apply(conMeta.get("avancePct"))));
                com.fasterxml.jackson.databind.JsonNode mesMeta = leer.apply(rt + "?periodo=MES");
                assertEquals(0, new java.math.BigDecimal("80000").multiply(java.math.BigDecimal.valueOf(
                        java.time.LocalDate.now().getDayOfMonth())).compareTo(dinero.apply(mesMeta.get("objetivo"))));
                // la meta es de A: B no la ve ni la usa
                mvc.perform(get(rt).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.meta").doesNotExist()).andExpect(jsonPath("$.referencia").doesNotExist());
            } finally {
                jdbc.update("UPDATE empresa SET meta_ventas_dia = NULL WHERE id = ?", empresaA);
            }
            // sin meta, con una venta de ayer: se compara con el promedio de 30 días (20.000 / 30)
            java.sql.Timestamp confirmadaVenta1 = jdbc.queryForObject("SELECT confirmada_en FROM venta WHERE id = ?",
                    java.sql.Timestamp.class, venta1);
            try {
                jdbc.update("UPDATE venta SET confirmada_en = ? WHERE id = ?",
                        java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusDays(1)), venta1);
                com.fasterxml.jackson.databind.JsonNode prom = leer.apply(rt + "?periodo=HOY");
                assertEquals("PROMEDIO", prom.get("referencia").asText());
                assertEquals(0, new java.math.BigDecimal("666.67").compareTo(dinero.apply(prom.get("promedio30"))));
            } finally {
                jdbc.update("UPDATE venta SET confirmada_en = ? WHERE id = ?", confirmadaVenta1, venta1);
            }
            // permisos, módulo y sede ajena
            mvc.perform(get(rt).header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            mvc.perform(get(rt + "?sedeId=" + sedeA).header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.ventas").value(2));
            Long sedeBResumen = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaB);
            mvc.perform(get(rt + "?sedeId=" + sedeBResumen).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isNotFound());
            mvc.perform(get(rt).header(HttpHeaders.AUTHORIZATION, duenoB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.ventas").value(0)).andExpect(jsonPath("$.anuladas").value(0))
                    .andExpect(jsonPath("$.neto").value(0.0)).andExpect(jsonPath("$.pico").doesNotExist())
                    .andExpect(jsonPath("$.porMedio.length()").value(0));

            // 6) exportación en Excel y PDF con los mismos datos
            mvc.perform(get("/api/exportaciones/reportes/ventas?formato=xlsx&agrupar=PRODUCTO").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string(HttpHeaders.CONTENT_TYPE,
                            org.hamcrest.Matchers.containsString("spreadsheetml")));
            mvc.perform(get("/api/exportaciones/reportes/caja?formato=pdf").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string(HttpHeaders.CONTENT_TYPE,
                            org.hamcrest.Matchers.containsString("pdf")));
            mvc.perform(get("/api/exportaciones/reportes/ventas?formato=csv").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().is4xxClientError());

            // 7) cuadre diario: hoy cuadra
            String cuadre = "/api/reportes/cuadre/" + hoy;
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cuadra").value(true))
                    .andExpect(jsonPath("$.ventasConfirmadas").value(60000.0))
                    .andExpect(jsonPath("$.ventasEnCaja").value(60000.0));
            // 8) se provocan tres descuadres: caja de menos, una salida de inventario de más y un turno de 25 horas
            int avisos = jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'CUADRE_DESCUADRE' AND usuario_id = ?",
                    Integer.class, usuarioA);
            jdbc.update("UPDATE movimiento_caja SET monto = monto - 1000 WHERE tipo = 'VENTA' AND referencia_id = ?", venta1);
            jdbc.update("UPDATE movimiento_inventario SET cantidad = cantidad + 1 WHERE tipo = 'SALIDA_VENTA' "
                    + "AND referencia_tipo = 'VENTA' AND referencia_id = ?", venta2);
            jdbc.update("UPDATE turno_caja SET abierto_en = ? WHERE id = ?",
                    java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusHours(25)), turno);
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cuadra").value(false))
                    .andExpect(jsonPath("$.ventas.length()").value(2))
                    .andExpect(jsonPath("$.turnosAbiertos24h").value(1))
                    .andExpect(jsonPath("$.turnos[0].turnoId").value(turno));
            assertEquals(avisos + 1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE evento = 'CUADRE_DESCUADRE' "
                    + "AND usuario_id = ?", Integer.class, usuarioA), "el dueño recibe el aviso");
            mvc.perform(get("/api/reportes/cuadre?soloDescuadres=true").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.contenido[0].fecha").value(hoy))
                    .andExpect(jsonPath("$.contenido[0].ventas[0].ventaId").value(venta1));
            // 9) corregido y revisado de nuevo, el día queda cuadrado (una sola fila por día)
            jdbc.update("UPDATE movimiento_caja SET monto = monto + 1000 WHERE tipo = 'VENTA' AND referencia_id = ?", venta1);
            jdbc.update("UPDATE movimiento_inventario SET cantidad = cantidad - 1 WHERE tipo = 'SALIDA_VENTA' "
                    + "AND referencia_tipo = 'VENTA' AND referencia_id = ?", venta2);
            jdbc.update("UPDATE turno_caja SET abierto_en = ? WHERE id = ?", java.sql.Timestamp.valueOf(java.time.LocalDateTime.now()), turno);
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoA)).andExpect(jsonPath("$.cuadra").value(true));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM cuadre_diario WHERE empresa_id = ? AND fecha = ?",
                    Integer.class, empresaA, java.sql.Date.valueOf(hoy)));
            mvc.perform(get("/api/reportes/cuadre?soloDescuadres=true").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.totalElementos").value(0));

            // 10) nada de A llega a B
            mvc.perform(get("/api/reportes/ventas?agrupar=PRODUCTO").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totales.ventas").value(0))
                    .andExpect(jsonPath("$.filas.length()").value(0));
            mvc.perform(get("/api/reportes/caja").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.turnos.length()").value(0)).andExpect(jsonPath("$.anulaciones.length()").value(0));
            mvc.perform(get("/api/reportes/caja/turnos").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.turnos.length()").value(0)).andExpect(jsonPath("$.totales.totalVentas").value(0.0));
            mvc.perform(get("/api/reportes/tablero/ventas").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.numeroVentasHoy").value(0));
            mvc.perform(get("/api/reportes/cuadre").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(post(cuadre).header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(jsonPath("$.cuadra").value(true)).andExpect(jsonPath("$.ventasConfirmadas").value(0.0));
        } finally {
            jdbc.update("DELETE FROM cuadre_diario WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM saldo_favor_cliente WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM devolucion_venta_linea l JOIN devolucion_venta d ON d.id = l.devolucion_id "
                    + "WHERE d.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM devolucion_venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo IN ('VENTA', 'DEVOLUCION_VENTA')",
                    empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void elCajeroQueLlegaAlUmbralDeAnulacionesODescuentosAvisaUnaSolaVezAlDia() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        java.math.BigDecimal stockAntes = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega "
                + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, productoA, bodegaA);
        java.util.function.IntSupplier avisos = () -> jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE "
                + "evento = 'ALERTA_CAJERO' AND usuario_id = ?", Integer.class, usuarioA);
        try {
            long generalA = lector.readTree(mvc.perform(get("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
            jdbc.update("UPDATE producto SET costo_referencia = 6000, costo_promedio = 6000, vendible = 1 WHERE id = ?", productoA);
            mvc.perform(put("/api/ventas/precios").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"listaId\":" + generalA + ",\"productoId\":" + productoA + ",\"precio\":10000}"))
                    .andExpect(status().isOk());
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 20) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 20", empresaA, productoA, bodegaA);
            long caja = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Caja alertas\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                                    + ",\"prefijoConsecutivo\":\"AL\",\"topeEfectivo\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"cajaId\":" + caja + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"123456\"}")).andExpect(status().isNoContent());

            // los umbrales los fija el dueño; el cajero no; B no cambia los de A
            mvc.perform(get("/api/cajas/configuracion").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.umbralAnulacionesDia").value(3)).andExpect(jsonPath("$.umbralDescuentosDia").value(5));
            String umbrales = "{\"toleranciaDiferencia\":2000,\"umbralAnulacionesDia\":1,\"umbralDescuentosDia\":2}";
            mvc.perform(put("/api/cajas/configuracion").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json).content(umbrales))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/cajas/configuracion").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json).content(umbrales))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.umbralDescuentosDia").value(2));
            mvc.perform(put("/api/cajas/configuracion").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA"))
                    .contentType(json).content("{\"toleranciaDiferencia\":2000,\"umbralAnulacionesDia\":50}"))
                    .andExpect(status().isOk());
            assertEquals(1, jdbc.queryForObject("SELECT umbral_anulaciones_dia FROM empresa WHERE id = ?", Integer.class, empresaA));

            java.util.function.BiFunction<String, Long, String> permiso = (accion, referencia) -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"123456\",\"accion\":\"" + accion
                                            + "\",\"turnoId\":" + turno + (referencia == null ? "" : ",\"referenciaId\":" + referencia) + "}"))
                            .andReturn().getResponse().getContentAsString()).get("token").asText();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            java.util.function.Function<Integer, Long> venderConDescuento = n -> {
                try {
                    return lector.readTree(mvc.perform(post("/api/ventas").header(HttpHeaders.AUTHORIZATION, cajeroA)
                                    .header("Idempotency-Key", "al-" + n).contentType(json)
                                    .content("{\"lineas\":[{\"productoId\":" + productoA + ",\"cantidad\":1,\"descuentoPct\":10}],"
                                            + "\"pagos\":[{\"medio\":\"EFECTIVO\",\"monto\":9000}],\"autorizacionDescuento\":\""
                                            + permiso.apply("DESCUENTO", null) + "\"}"))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };

            // descuentos: la primera venta no llega al umbral (2); la segunda avisa; la tercera ya no repite el aviso
            int antes = avisos.getAsInt();
            long venta1 = venderConDescuento.apply(1);
            assertEquals(antes, avisos.getAsInt());
            venderConDescuento.apply(2);
            assertEquals(antes + 1, avisos.getAsInt(), "al llegar al umbral avisa al dueño");
            venderConDescuento.apply(3);
            assertEquals(antes + 1, avisos.getAsInt(), "una sola vez por cajero, tipo y día");
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM notificacion n JOIN usuario u ON u.id = n.usuario_id "
                    + "JOIN usuario_rol ur ON ur.usuario_id = u.id JOIN rol r ON r.id = ur.rol_id "
                    + "WHERE n.evento = 'ALERTA_CAJERO' AND r.codigo = 'ADMIN_SISTEMA' AND u.empresa_id = ?", Integer.class, empresaA) >= 1);

            // anulaciones: con umbral 1, la primera anulación avisa
            mvc.perform(post("/api/ventas/" + venta1 + "/anular").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"motivo\":\"Error de digitación\",\"autorizacion\":\"" + permiso.apply("ANULAR_VENTA", venta1) + "\"}"))
                    .andExpect(status().isOk());
            assertEquals(antes + 2, avisos.getAsInt());
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM alerta_cajero WHERE empresa_id = ? AND cajero_usuario_id = ?",
                    Integer.class, empresaA, usuarioA2));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM alerta_cajero WHERE empresa_id = ?", Integer.class, empresaB));
        } finally {
            jdbc.update("DELETE FROM alerta_cajero WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE empresa SET umbral_anulaciones_dia = 3, umbral_descuentos_dia = 5 WHERE id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE p FROM venta_pago p JOIN venta v ON v.id = p.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE l FROM venta_linea l JOIN venta v ON v.id = l.venta_id WHERE v.empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM venta WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id IN (?, ?) AND referencia_tipo = 'VENTA'", empresaA, empresaB);
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?", stockAntes,
                    productoA, bodegaA);
            jdbc.update("UPDATE producto SET costo_referencia = NULL, costo_promedio = NULL WHERE id = ?", productoA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void impuestosListasCargaDePreciosCajasYPinRechazanLoInvalidoSinCruzarEmpresas() throws Exception {
        // Spec 010: cobertura de los caminos de error de precios, cajas y autorizaciones (además de la fuga entre empresas)
        String json = MediaType.APPLICATION_JSON_VALUE;
        com.fasterxml.jackson.databind.ObjectMapper lector = new com.fasterxml.jackson.databind.ObjectMapper();
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String duenoB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        String cajeroA = token(empresaA, usuarioA2, "CAJERO");
        Long sedeA = jdbc.queryForObject("SELECT sede_id FROM bodega WHERE id = ?", Long.class, bodegaA);
        try {
            // impuestos: crear, no repetir el código, desactivar; B no toca los de A
            long tarifa = lector.readTree(mvc.perform(post("/api/ventas/impuestos").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"codigo\":\"IVA_PRUEBA\",\"nombre\":\"IVA de prueba\",\"porcentaje\":8}"))
                    .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/ventas/impuestos").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"codigo\":\"IVA_PRUEBA\",\"nombre\":\"Otro\",\"porcentaje\":8}"))
                    .andExpect(status().is4xxClientError());
            mvc.perform(patch("/api/ventas/impuestos/" + tarifa + "?activo=false").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
            mvc.perform(patch("/api/ventas/impuestos/" + tarifa + "?activo=true").header(HttpHeaders.AUTHORIZATION, duenoB))
                    .andExpect(status().isNotFound());

            // listas: crear, renombrar, no repetir el nombre, desactivar
            long lista = lector.readTree(mvc.perform(post("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(json).content("{\"nombre\":\"Lista prueba 010\"}"))
                    .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/ventas/listas/" + lista).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Lista prueba 010 B\",\"activo\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Lista prueba 010 B"));
            mvc.perform(post("/api/ventas/listas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content("{\"nombre\":\"Lista prueba 010 B\"}"))
                    .andExpect(status().is4xxClientError());
            mvc.perform(put("/api/ventas/listas/" + lista).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                            .content("{\"nombre\":\"De B\"}"))
                    .andExpect(status().isNotFound());

            // carga de precios: la plantilla se descarga; archivos y filas malas no guardan nada
            byte[] plantilla = mvc.perform(get("/api/ventas/precios/carga/plantilla").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            assertTrue(plantilla.length > 0);
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.csv", "text/csv", "codigo;precio".getBytes())).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ARCHIVO_INVALIDO"));
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.xlsx", "application/octet-stream", new byte[0])).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ARCHIVO_VACIO"));
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.xlsx", "application/octet-stream", "esto no es un excel".getBytes())).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ARCHIVO_INVALIDO"));
            var sinColumnas = excel(new String[] { "producto", "valor" }, new Object[] { "P-001", 10 });
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.xlsx", sinColumnas.getContentType(), sinColumnas.getBytes())).header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ARCHIVO_INVALIDO"));
            String codigoA = jdbc.queryForObject("SELECT codigo FROM producto WHERE id = ?", String.class, productoA);
            String[] cabecera = { "codigo", "lista", "unidad", "precio", "precio_minimo", "motivo" };
            String incompatible = jdbc.queryForObject("SELECT codigo FROM unidad_medida WHERE activo = 1 AND magnitud <> "
                    + "(SELECT u.magnitud FROM unidad_medida u JOIN producto p ON p.unidad_medida_id = u.id WHERE p.id = ?) LIMIT 1",
                    String.class, productoA);
            var malas = excel(cabecera,
                    new Object[] { "NO-EXISTE", "General", null, 1000, null, null },
                    new Object[] { codigoA, "General", null, "abc", null, null },
                    new Object[] { codigoA, "General", null, -5, null, null },
                    new Object[] { codigoA, "General", null, 1000, 2000, null },
                    new Object[] { codigoA, "Lista que no existe", null, 1000, null, null },
                    new Object[] { codigoA, "General", "UNIDAD-RARA", 1000, null, null },
                    new Object[] { codigoA, "General", null, null, null, null },
                    new Object[] { null, "General", null, 1000, null, null },
                    new Object[] { null, null, null, null, null, null },
                    new Object[] { codigoA, "Lista prueba 010 B", null, 1000, null, null },
                    new Object[] { codigoA, "General", incompatible, 1000, null, null },
                    new Object[] { codigoA, "General", null, 1000, 0, null },
                    new Object[] { codigoA, "General", null, 1000, null, "x".repeat(301) },
                    new Object[] { codigoA, "General", null, "1500,5", null, null },
                    new Object[] { codigoA, "General", null, 1e20, null, null },
                    new Object[] { codigoA, "General", null, 10.123, null, null });
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.xlsx", malas.getContentType(), malas.getBytes())).param("soloValidar", "true")
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(false))
                    .andExpect(jsonPath("$.errores.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(13)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM precio_producto WHERE empresa_id = ?", Integer.class, empresaA));
            var buena = excel(cabecera, new Object[] { codigoA, "General", null, 1500, 1200, "Precio de prueba" });
            mvc.perform(multipart("/api/ventas/precios/carga").file(new org.springframework.mock.web.MockMultipartFile("archivo",
                            "precios.xlsx", buena.getContentType(), buena.getBytes())).param("soloValidar", "true")
                            .header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.aplicado").value(false));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM precio_producto WHERE empresa_id = ?", Integer.class, empresaA),
                    "solo validar no guarda nada");

            // cajas: nombre y prefijo únicos, editar, no desactivar con turno abierto, la de otra empresa no existe
            String caja = "{\"nombre\":\"%s\",\"sedeId\":" + sedeA + ",\"bodegaId\":" + bodegaA
                    + ",\"prefijoConsecutivo\":\"%s\",\"topeEfectivo\":1000%s}";
            long cajaId = lector.readTree(mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(caja.formatted("Caja cobertura", "CV", "")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(caja.formatted("caja COBERTURA", "CW", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CAJA_DUPLICADA"));
            mvc.perform(post("/api/cajas").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(caja.formatted("Caja cobertura 2", "cv", "")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PREFIJO_DUPLICADO"));
            mvc.perform(put("/api/cajas/" + cajaId).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(caja.formatted("Caja cobertura editada", "CV", "")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Caja cobertura editada"));
            mvc.perform(put("/api/cajas/" + cajaId).header(HttpHeaders.AUTHORIZATION, duenoB).contentType(json)
                            .content(caja.formatted("De B", "CB", "")))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/cajas?activa=true").header(HttpHeaders.AUTHORIZATION, cajeroA))
                    .andExpect(jsonPath("$[?(@.id==" + cajaId + ")]").isNotEmpty());
            long turno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content("{\"cajaId\":" + cajaId + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(put("/api/cajas/" + cajaId).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                            .content(caja.formatted("Caja cobertura editada", "CV", ",\"activa\":false")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CAJA_EN_USO"));

            // PIN: saber si se tiene; quien no es supervisor no autoriza; nadie autoriza lo suyo
            mvc.perform(get("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.tienePin").value(false));
            mvc.perform(put("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                    .content("{\"passwordActual\":\"" + CLAVE + "\",\"pin\":\"654321\"}")).andExpect(status().isNoContent());
            mvc.perform(get("/api/autorizaciones/mi-pin").header(HttpHeaders.AUTHORIZATION, duenoA))
                    .andExpect(jsonPath("$.tienePin").value(true));
            String pedir = "{\"correo\":\"%s\",\"pin\":\"654321\",\"accion\":\"RETIRO\",\"turnoId\":" + turno + "}";
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(pedir.formatted("segundo@mismo.com")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(pedir.formatted("nadie@mismo.com")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZACION_INVALIDA"));
            mvc.perform(post("/api/turnos/" + turno + "/cerrar").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                    .content("{\"contadoEfectivo\":0}")).andExpect(status().isOk());
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(json)
                            .content(pedir.formatted("admin@mismo.com")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_NO_ABIERTO"));
            long turnoDueno = lector.readTree(mvc.perform(post("/api/turnos").header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA, "CAJERO")).contentType(json).content("{\"cajaId\":" + cajaId + ",\"baseApertura\":0}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/autorizaciones").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO"))
                            .contentType(json).content("{\"correo\":\"admin@mismo.com\",\"pin\":\"654321\",\"accion\":\"GASTO\","
                                    + "\"turnoId\":" + turnoDueno + "}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AUTORIZA_LO_SUYO"));
        } finally {
            jdbc.update("DELETE FROM autorizacion_supervisor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM movimiento_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            limpiarArqueos();
            jdbc.update("DELETE FROM turno_caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM caja WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM precio_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM lista_precio WHERE empresa_id = ? AND nombre LIKE 'Lista prueba 010%'", empresaA);
            jdbc.update("DELETE FROM tarifa_impuesto WHERE empresa_id = ? AND codigo = 'IVA_PRUEBA'", empresaA);
            jdbc.update("UPDATE usuario SET pin_supervisor_hash = NULL, pin_intentos_fallidos = 0, pin_bloqueado_hasta = NULL "
                    + "WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void elCatalogoDelProveedorSeCruzaConElInventarioSinQueElProveedorVeaNadaNuestro() throws Exception {
        String portalA = tokenProveedor(empresaA, usuarioA, proveedorA);
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String[] cabecera = { "codigo", "descripcion", "marca", "unidad", "precio", "incluye_iva" };
        String unidad = jdbc.queryForObject("SELECT u.codigo FROM producto p JOIN unidad_medida u ON u.id = p.unidad_medida_id "
                + "WHERE p.id = ?", String.class, productoA);
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 1000 WHERE id = ?", productoA);
            // el proveedor sube su catálogo: uno se parece a nuestro producto, otro no lo manejamos
            var archivo = excel(cabecera, new Object[] { "PR-77", "Cable de la empresa A calibre 12", "Centelsa", unidad, 900, "no" },
                    new Object[] { "PR-78", "Guantes de carnaza talla L", null, "UND", 5000, "si" });
            mvc.perform(multipart("/api/portal/catalogo").file(new org.springframework.mock.web.MockMultipartFile(
                            "archivo", "catalogo.xlsx", archivo.getContentType(), archivo.getBytes()))
                            .header(HttpHeaders.AUTHORIZATION, portalA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aplicado").value(true))
                    .andExpect(jsonPath("$.nuevos").value(2));
            // el proveedor ve su catálogo sin ninguna equivalencia
            mvc.perform(get("/api/portal/catalogo").header(HttpHeaders.AUTHORIZATION, portalA))
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].productoId").doesNotExist())
                    .andExpect(jsonPath("$[0].estadoEquivalencia").doesNotExist());

            // compras ve la sugerencia, la confirma y aparece la oportunidad (10 % más barato)
            String sugeridos = mvc.perform(get("/api/catalogos?estado=SUGERIDA").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(jsonPath("$.contenido[0].productoId").value(productoA))
                    .andReturn().getResponse().getContentAsString();
            long item = new com.fasterxml.jackson.databind.ObjectMapper().readTree(sugeridos).get("contenido").get(0).get("id").asLong();
            mvc.perform(get("/api/catalogos/oportunidades").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(jsonPath("$").isEmpty());    // sin confirmar no hay oportunidad
            mvc.perform(patch("/api/catalogos/" + item).header(HttpHeaders.AUTHORIZATION, comprasA)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CONFIRMADA\",\"productoId\":" + productoA + "}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/catalogos/oportunidades").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(jsonPath("$[0].productoId").value(productoA))
                    .andExpect(jsonPath("$[0].ahorroPct").value(10.0));

            // la otra empresa no ve el catálogo ni puede decidir sobre él; su producto no sirve como equivalencia
            mvc.perform(get("/api/catalogos").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(patch("/api/catalogos/" + item).header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS"))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"DESCARTADA\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(patch("/api/catalogos/" + item).header(HttpHeaders.AUTHORIZATION, comprasA)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CONFIRMADA\",\"productoId\":" + productoB + "}"))
                    .andExpect(status().isNotFound());
            // el proveedor no entra a la vista de compras
            mvc.perform(get("/api/catalogos/oportunidades").header(HttpHeaders.AUTHORIZATION, portalA))
                    .andExpect(status().isForbidden());

            // al volver a subir sin el guante, queda inactivo y la equivalencia confirmada se conserva
            var segundo = excel(cabecera, new Object[] { "PR-77", "Cable de la empresa A calibre 12", "Centelsa", unidad, 950, "no" });
            mvc.perform(multipart("/api/portal/catalogo").file(new org.springframework.mock.web.MockMultipartFile(
                            "archivo", "catalogo.xlsx", segundo.getContentType(), segundo.getBytes()))
                            .header(HttpHeaders.AUTHORIZATION, portalA))
                    .andExpect(jsonPath("$.actualizados").value(1))
                    .andExpect(jsonPath("$.retirados").value(1));
            org.junit.jupiter.api.Assertions.assertEquals("CONFIRMADA", jdbc.queryForObject(
                    "SELECT estado_equivalencia FROM catalogo_item WHERE id = ?", String.class, item));
        } finally {
            jdbc.update("DELETE FROM catalogo_item WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM notificacion WHERE evento = 'CATALOGO_ACTUALIZADO'");
            jdbc.update("UPDATE producto SET costo_referencia = NULL WHERE id = ?", productoA);
        }
    }

    // ------------------------------------------------------------------ consola de plataforma, planes y módulos (SaaS 2)

    private static final String CLAVE_PLATAFORMA = "ClavePlataforma2026";

    /** Crea un dueño de plataforma y entra con su contraseña y un código de MFA real; devuelve el header Authorization. */
    private String entrarALaPlataforma(String correo) throws Exception {
        EmpresaContexto.sinEmpresa(() -> {
            com.proyecto.supply_core.plataforma.entity.UsuarioPlataforma u =
                    new com.proyecto.supply_core.plataforma.entity.UsuarioPlataforma();
            u.setCorreo(correo);
            u.setNombre("Dueño de prueba");
            u.setHashPassword(passwordEncoder.encode(CLAVE_PLATAFORMA));
            return usuariosPlataforma.save(u);
        });
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        String paso1 = mvc.perform(post("/api/plataforma/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"password\":\"" + CLAVE_PLATAFORMA + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaConfigurado").value(false))
                .andReturn().getResponse().getContentAsString();
        String secreto = json.readTree(paso1).get("secretoMfa").asText();
        String desafio = json.readTree(paso1).get("desafio").asText();
        String codigo = totp.codigo(secreto, totp.paso(java.time.Instant.now()));
        String sesion = mvc.perform(post("/api/plataforma/auth/mfa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"desafio\":\"" + desafio + "\",\"codigo\":\"" + codigo + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // el mismo código no se acepta dos veces
        mvc.perform(post("/api/plataforma/auth/mfa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"desafio\":\"" + desafio + "\",\"codigo\":\"" + codigo + "\"}"))
                .andExpect(status().isUnauthorized());
        return "Bearer " + json.readTree(sesion).get("token").asText();
    }

    private void borrarDuenoDePrueba(String correo) {
        jdbc.update("DELETE FROM auditoria_plataforma WHERE usuario_plataforma_id IN "
                + "(SELECT id FROM usuario_plataforma WHERE correo = ?)", correo);
        jdbc.update("DELETE FROM usuario_plataforma WHERE correo = ?", correo);
    }

    /**
     * Borra una empresa de prueba y lo suyo. Si su grupo se queda sin empresas, borra también las cuentas de dueño y el
     * grupo (spec 065: el alta de la consola los crea).
     */
    private void borrarEmpresaDePrueba(Long id) {
        List<Long> grupoDeLaEmpresa = jdbc.queryForList("SELECT grupo_id FROM empresa WHERE id = ? AND grupo_id IS NOT NULL", Long.class, id);
        jdbc.update("DELETE FROM usuario_grupo_empresa WHERE empresa_id = ?", id);
        String deLaEmpresa = "(SELECT id FROM usuario WHERE empresa_id = ?)";
        jdbc.update("DELETE FROM refresh_token WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM notificacion WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM auditoria WHERE empresa_id = ? OR usuario_id IN " + deLaEmpresa, id, id);
        jdbc.update("DELETE FROM usuario_rol WHERE usuario_id IN " + deLaEmpresa, id);
        jdbc.update("DELETE FROM usuario WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM config_pesos_evaluacion_detalle WHERE config_pesos_evaluacion_id IN "
                + "(SELECT id FROM config_pesos_evaluacion WHERE empresa_id = ?)", id);
        jdbc.update("DELETE FROM config_pesos_evaluacion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM empresa_modulo WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM centro_costo WHERE empresa_id = ?", id);   // spec 063: el alta crea el General
        jdbc.update("DELETE FROM producto WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM categoria_producto WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM sede WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM categoria_movimiento_caja WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM checklist_negociacion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM suscripcion WHERE empresa_id = ?", id);
        jdbc.update("DELETE FROM empresa WHERE id = ?", id);
        for (Long g : grupoDeLaEmpresa) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM empresa WHERE grupo_id = ?", Integer.class, g) == 0) {
                borrarCuentasYGrupo(g);
            }
        }
    }

    /** Borra las cuentas de dueño de un grupo (con sus vínculos y usuarios internos) y el grupo. */
    private void borrarCuentasYGrupo(Long grupo) {
        for (Long u : jdbc.queryForList("SELECT uge.usuario_id FROM usuario_grupo_empresa uge JOIN usuario_grupo ug "
                + "ON ug.id = uge.usuario_grupo_id WHERE ug.grupo_id = ?", Long.class, grupo)) {
            jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_id = ?", u);
            borrarUsuarioDePrueba(u);
        }
        jdbc.update("DELETE FROM usuario_grupo WHERE grupo_id = ?", grupo);
        jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", grupo);
    }

    @Test
    void laPlataformaYLasEmpresasNoMezclanSusTokensNiLaPlataformaLeeDatosDeNegocio() throws Exception {
        String correo = "dueno-aislamiento@plataforma.test";
        try {
            String plataforma = entrarALaPlataforma(correo);

            mvc.perform(get("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.nit=='900000999-9')]").isNotEmpty())
                    .andExpect(jsonPath("$[0].codigoPublico").doesNotExist());
            // su token no entra a ninguna API de empresa: ni usuarios, ni productos, ni solicitudes
            for (String ruta : new String[] { "/api/usuarios", "/api/productos", "/api/solicitudes", "/api/empresa" }) {
                mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, plataforma)).andExpect(status().isUnauthorized());
            }
            // y el token de un administrador de empresa no abre la consola
            for (String ruta : new String[] { "/api/plataforma/empresas", "/api/plataforma/planes",
                    "/api/plataforma/auditoria" }) {
                mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                        .andExpect(status().isUnauthorized());
            }
            mvc.perform(get("/api/plataforma/empresas")).andExpect(status().isUnauthorized());
        } finally {
            borrarDuenoDePrueba(correo);
        }
    }

    @Test
    void elAltaDeUnaEmpresaCreaSuAdministradorYElPlanYElEstadoGobiernanLoQuePuedeHacer() throws Exception {
        String correo = "dueno-alta@plataforma.test";
        Long empresaC = null;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        String contentType = MediaType.APPLICATION_JSON_VALUE;
        try {
            String plataforma = entrarALaPlataforma(correo);

            // alta: activa, con su administrador; spec 024: los módulos se eligen en el alta (todos menos Reportes)
            String alta = mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content(alta("{\"razonSocial\":\"Empresa C S.A.S.\",\"nit\":\"901777888-1\","
                                    + "\"codigoPublico\":\"empresa-c-fuga\",\"planCodigo\":\"BASICO\",\"estadoInicial\":\"ACTIVA\","
                                    + "\"adminNombre\":\"Admin de C\",\"adminCorreo\":\"Admin@C.com\",\"adminPassword\":\"ClaveDeC2026\","
                                    + "\"modulos\":[\"INVENTARIO\",\"PROVEEDORES\",\"COMPRAS\",\"RFQ_COTIZACIONES\",\"IA\","
                                    + "\"ORDENES_PAGOS\",\"RECEPCION\",\"DESPACHOS\",\"AUDITORIA\",\"VENTAS\",\"CAJA\",\"CARTERA\"]}")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.empresa.plan").value("BASICO"))
                    .andExpect(jsonPath("$.empresa.estado").value("ACTIVA"))
                    .andExpect(jsonPath("$.modulos[?(@.codigo=='COMPRAS')].activo").value(true))
                    .andExpect(jsonPath("$.modulos[?(@.codigo=='VENTAS')].activo").value(true))
                    .andExpect(jsonPath("$.modulos[?(@.codigo=='REPORTES')].activo").value(false))
                    .andReturn().getResponse().getContentAsString();
            empresaC = json.readTree(alta).get("empresa").get("id").asLong();
            String base = "/api/plataforma/empresas/" + empresaC;
            // NIT y código no se pueden repetir
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"901777888-1\","
                                    + "\"codigoPublico\":\"otra-c\",\"planCodigo\":\"BASICO\",\"adminNombre\":\"X\","
                                    + "\"adminCorreo\":\"x@x.com\",\"adminPassword\":\"ClaveDeC2026\"}")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NIT_DUPLICADO"));

            // el administrador entra con el código de su empresa y solo ve lo suyo
            String login = mvc.perform(post("/api/auth/login").contentType(contentType)
                            .content("{\"correo\":\"admin@c.com\",\"password\":\"ClaveDeC2026\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.usuario.roles[0]").value("ADMIN_SISTEMA"))
                    .andReturn().getResponse().getContentAsString();
            Long adminC = json.readTree(login).get("usuario").get("id").asLong();
            String refreshC = json.readTree(login).get("refreshToken").asText();
            String adminToken = "Bearer " + json.readTree(login).get("token").asText();
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, adminToken))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM config_pesos_evaluacion WHERE empresa_id = ?",
                    Integer.class, empresaC));
            // spec 021: la empresa nueva trae sus categorías de caja por defecto (4 de egreso y 2 de ingreso)
            assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM categoria_movimiento_caja WHERE empresa_id = ?",
                    Integer.class, empresaC));
            mvc.perform(get("/api/empresa/modulos").header(HttpHeaders.AUTHORIZATION, adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.plan").value("BASICO"))
                    .andExpect(jsonPath("$.modulos[?(@=='COMPRAS')]").isNotEmpty())
                    .andExpect(jsonPath("$.modulos[?(@=='VENTAS')]").isNotEmpty())
                    .andExpect(jsonPath("$.modulos[?(@=='REPORTES')]").isEmpty());

            // doble permiso: el módulo lo decide el dueño, el rol lo decide la empresa
            String auditorC = token(empresaC, adminC, "AUDITOR");
            String comprasC = token(empresaC, adminC, "ADMIN_COMPRAS");
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, auditorC))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("MODULO_NO_CONTRATADO"));
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, comprasC)).andExpect(status().isOk());
            // con el módulo pero sin el rol, tampoco
            mvc.perform(put(base + "/modulos/REPORTES").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content("{\"habilitado\":true}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.modulos[?(@.codigo=='REPORTES')].activo").value(true));
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, auditorC)).andExpect(status().isOk());
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, token(empresaC, adminC, "SOLICITANTE")))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
            // spec 024: el plan ya no decide nada. Apagado, ni el plan PROFESIONAL lo devuelve; "{}" lo vuelve a prender
            mvc.perform(put(base + "/modulos/REPORTES").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content("{\"habilitado\":false}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, auditorC)).andExpect(status().isForbidden());
            mvc.perform(put(base + "/plan").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"planCodigo\":\"PROFESIONAL\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresa.plan").value("PROFESIONAL"));
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, auditorC)).andExpect(status().isForbidden());
            mvc.perform(put(base + "/modulos/REPORTES").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content("{}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/reportes/gasto").header(HttpHeaders.AUTHORIZATION, auditorC)).andExpect(status().isOk());
            // ya no se crean ni se editan planes
            mvc.perform(post("/api/plataforma/planes").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"codigo\":\"NUEVO\",\"nombre\":\"Nuevo\",\"modulos\":[\"COMPRAS\"]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PLANES_RETIRADOS"));
            // quitarle a la empresa un módulo
            mvc.perform(put(base + "/modulos/COMPRAS").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content("{\"habilitado\":false}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, comprasC)).andExpect(status().isForbidden());
            mvc.perform(put(base + "/modulos/COMPRAS").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(contentType).content("{}"))
                    .andExpect(status().isOk());

            // morosa: solo consulta
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"MOROSA\"}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"MOROSA\",\"motivo\":\"Debe dos meses\"}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, comprasC)).andExpect(status().isOk());
            mvc.perform(post("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, token(empresaC, adminC, "SOLICITANTE"))
                            .contentType(contentType).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SUSCRIPCION_MOROSA"));

            // suspendida: sin acceso, sin login y sin renovar la sesión; las demás empresas siguen igual
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"SUSPENDIDA\",\"motivo\":\"Sin pago\"}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, comprasC))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SUSCRIPCION_SUSPENDIDA"));
            mvc.perform(post("/api/auth/login").contentType(contentType)
                            .content("{\"correo\":\"admin@c.com\",\"password\":\"ClaveDeC2026\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SUSCRIPCION_SUSPENDIDA"));
            mvc.perform(post("/api/auth/refresh").contentType(contentType).content("{\"refreshToken\":\"" + refreshC + "\"}"))
                    .andExpect(status().is4xxClientError());
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk());
            // la clave mala no revela que está suspendida
            mvc.perform(post("/api/auth/login").contentType(contentType)
                            .content("{\"correo\":\"admin@c.com\",\"password\":\"Mala123456\"}"))
                    .andExpect(status().isUnauthorized());

            // reactivar la devuelve a la normalidad
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"ACTIVA\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresa.motivoEstado").doesNotExist());
            mvc.perform(get("/api/solicitudes").header(HttpHeaders.AUTHORIZATION, comprasC)).andExpect(status().isOk());
            mvc.perform(post("/api/auth/login").contentType(contentType)
                            .content("{\"correo\":\"admin@c.com\",\"password\":\"ClaveDeC2026\"}"))
                    .andExpect(status().isOk());

            // cancelar es final
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"CANCELADA\",\"motivo\":\"Cerró el negocio\"}"))
                    .andExpect(status().isOk());
            mvc.perform(patch(base + "/estado").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(contentType)
                            .content("{\"estado\":\"ACTIVA\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));

            // todo quedó en la auditoría global, con la empresa afectada
            mvc.perform(get("/api/plataforma/auditoria?empresaId=" + empresaC).header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.accion=='EMPRESA_CREAR')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.accion=='EMPRESA_MODULO')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.accion=='EMPRESA_CAMBIAR_PLAN')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.accion=='EMPRESA_ESTADO')]").isNotEmpty());
        } finally {
            if (empresaC != null) {
                borrarEmpresaDePrueba(empresaC);
            }
            borrarDuenoDePrueba(correo);
        }
    }

    private com.fasterxml.jackson.databind.JsonNode entrarComo(String correo, String clave) throws Exception {
        String cuerpo = "{\"correo\":\"" + correo + "\",\"password\":\"" + clave + "\"}";
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void cambiarLaClaveODesactivarCortanElJwtEnCursoYLosRefreshTokensAlInstante() throws Exception {
        String ct = MediaType.APPLICATION_JSON_VALUE;
        Long victima = usuarioInternoDeA("corte@mismo.com", "COMPRADOR");
        String admin = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        try {
            // dos dispositivos con sesión abierta
            var s1 = entrarComo("corte@mismo.com", CLAVE);
            var s2 = entrarComo("corte@mismo.com", CLAVE);
            String t1 = "Bearer " + s1.get("token").asText();
            String t2 = "Bearer " + s2.get("token").asText();
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t1)).andExpect(status().isOk());

            // el admin restablece la clave: los dos JWT y los dos refresh dejan de servir enseguida
            mvc.perform(put("/api/usuarios/" + victima + "/password").header(HttpHeaders.AUTHORIZATION, admin)
                            .contentType(ct).content("{\"passwordNueva\":\"NuevaClave2026\"}"))
                    .andExpect(status().is2xxSuccessful());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t1)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t2)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").contentType(ct)
                            .content("{\"refreshToken\":\"" + s1.get("refreshToken").asText() + "\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"corte@mismo.com\",\"password\":\"" + CLAVE + "\"}"))
                    .andExpect(status().isUnauthorized());

            // con la clave nueva entra y su token sirve
            var s3 = entrarComo("corte@mismo.com", "NuevaClave2026");
            String t3 = "Bearer " + s3.get("token").asText();
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t3)).andExpect(status().isOk());

            // desactivarlo corta su sesión al instante; reactivarlo no revive la sesión vieja
            mvc.perform(patch("/api/usuarios/" + victima + "/desactivar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t3)).andExpect(status().isUnauthorized());
            mvc.perform(patch("/api/usuarios/" + victima + "/activar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t3)).andExpect(status().isUnauthorized());

            // cambiar su propia clave también cierra todas sus sesiones, la actual incluida
            String t4 = "Bearer " + entrarComo("corte@mismo.com", "NuevaClave2026").get("token").asText();
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t4)).andExpect(status().isOk());
            mvc.perform(put("/api/perfil/password").header(HttpHeaders.AUTHORIZATION, t4).contentType(ct)
                            .content("{\"passwordActual\":\"NuevaClave2026\",\"passwordNueva\":\"OtraClave2026\"}"))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t4)).andExpect(status().isUnauthorized());
            entrarComo("corte@mismo.com", "OtraClave2026");

            // la otra empresa no se entera: su admin sigue entrando con su token
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk());
        } finally {
            jdbc.update("DELETE FROM refresh_token WHERE usuario_id = ?", victima);
            jdbc.update("DELETE FROM notificacion WHERE usuario_id = ?", victima);
            jdbc.update("DELETE FROM auditoria WHERE usuario_id = ?", victima);
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", victima);
            jdbc.update("DELETE FROM usuario WHERE id = ?", victima);
        }
    }

    private void borrarUsuarioDePrueba(Long id) {
        jdbc.update("DELETE FROM recuperacion_password WHERE usuario_id = ?", id);
        jdbc.update("DELETE FROM refresh_token WHERE usuario_id = ?", id);
        jdbc.update("DELETE FROM notificacion WHERE usuario_id = ?", id);
        jdbc.update("DELETE FROM auditoria WHERE usuario_id = ?", id);
        jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", id);
        jdbc.update("DELETE FROM usuario WHERE id = ?", id);
    }

    @Test
    void recuperarLaClaveConUnTokenDeUnSoloUsoCortaLasSesionesYNoCruzaEmpresas() throws Exception {
        String ct = MediaType.APPLICATION_JSON_VALUE;
        Long usuario = usuarioInternoDeA("recupera@mismo.com", "COMPRADOR");
        org.mockito.Mockito.clearInvocations(emailClient);
        try {
            var sesion = entrarComo("recupera@mismo.com", CLAVE);
            String t1 = "Bearer " + sesion.get("token").asText();

            // responde lo mismo exista o no el correo o la empresa
            String respuesta = mvc.perform(post("/api/auth/recuperar").contentType(ct)
                            .content("{\"correo\":\"recupera@mismo.com\"}"))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            assertEquals(respuesta, mvc.perform(post("/api/auth/recuperar").contentType(ct)
                            .content("{\"correo\":\"nadie@mismo.com\"}"))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString());
            assertEquals(respuesta, mvc.perform(post("/api/auth/recuperar").contentType(ct)
                            .content("{\"correo\":\"RECUPERA@mismo.com\"}"))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString());

            // solo salió un correo, con el valor en claro; en la base queda únicamente su hash
            org.mockito.ArgumentCaptor<String> cuerpo = org.mockito.ArgumentCaptor.forClass(String.class);
            org.mockito.Mockito.verify(emailClient, org.mockito.Mockito.times(1))
                    .enviar(org.mockito.ArgumentMatchers.eq("recupera@mismo.com"), org.mockito.ArgumentMatchers.anyString(),
                            cuerpo.capture());
            String texto = cuerpo.getValue();
            int desde = texto.indexOf("es: ") + 4;
            String token = texto.substring(desde, texto.indexOf(" .", desde));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM recuperacion_password WHERE token_hash = ?",
                    Integer.class, token));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM recuperacion_password WHERE usuario_id = ?",
                    Integer.class, usuario));

            // pedirlo otra vez enseguida no manda otro correo
            mvc.perform(post("/api/auth/recuperar").contentType(ct)
                            .content("{\"correo\":\"recupera@mismo.com\"}"))
                    .andExpect(status().isAccepted());
            org.mockito.Mockito.verify(emailClient, org.mockito.Mockito.times(1)).enviar(
                    org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.anyString());

            // un token inventado no sirve (no lleva la empresa: se encuentra por su hash), ni uno bueno con una clave débil
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"inventado-" + token + "\",\"passwordNueva\":\"NuevaClave2026\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"" + token + "\",\"passwordNueva\":\"corta\"}"))
                    .andExpect(status().isBadRequest());

            // en su empresa sí: cambia la clave y corta la sesión que había
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"" + token + "\",\"passwordNueva\":\"NuevaClave2026\"}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, t1)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").contentType(ct)
                            .content("{\"refreshToken\":\"" + sesion.get("refreshToken").asText() + "\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"recupera@mismo.com\",\"password\":\"" + CLAVE + "\"}"))
                    .andExpect(status().isUnauthorized());
            entrarComo("recupera@mismo.com", "NuevaClave2026");

            // sirve una sola vez
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"" + token + "\",\"passwordNueva\":\"OtraClave2026\"}"))
                    .andExpect(status().isUnauthorized());

            // vencido tampoco: se reabre el token y se le adelanta la fecha de vencimiento
            jdbc.update("UPDATE recuperacion_password SET usado_en = NULL, expira_en = ? WHERE usuario_id = ?",
                    java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusMinutes(1)), usuario);
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"" + token + "\",\"passwordNueva\":\"OtraClave2026\"}"))
                    .andExpect(status().isUnauthorized());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE usuario_id = ? AND accion = "
                    + "'PASSWORD_RECUPERAR_USAR'", Integer.class, usuario));
        } finally {
            borrarUsuarioDePrueba(usuario);
        }
    }

    @Test
    void elMfaVoluntarioExigeElCodigoAlEntrarYUnAdminPuedeReiniciarlo() throws Exception {
        String ct = MediaType.APPLICATION_JSON_VALUE;
        Long usuario = usuarioInternoDeA("mfa@mismo.com", "COMPRADOR");
        String admin = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        try {
            // sin MFA entra directo y puede vincular su app
            var sesion = entrarComo("mfa@mismo.com", CLAVE);
            String t0 = "Bearer " + sesion.get("token").asText();
            var json = new com.fasterxml.jackson.databind.ObjectMapper();
            String secreto = json.readTree(mvc.perform(post("/api/auth/mfa/configurar").header(HttpHeaders.AUTHORIZATION, t0))
                            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                    .get("secretoMfa").asText();
            mvc.perform(post("/api/auth/mfa/activar").header(HttpHeaders.AUTHORIZATION, t0).contentType(ct)
                            .content("{\"codigo\":\"000000\"}"))
                    .andExpect(status().is4xxClientError());
            long paso = totp.paso(java.time.Instant.now());
            mvc.perform(post("/api/auth/mfa/activar").header(HttpHeaders.AUTHORIZATION, t0).contentType(ct)
                            .content("{\"codigo\":\"" + totp.codigo(secreto, paso) + "\"}"))
                    .andExpect(status().isNoContent());

            // desde ahora el login da un desafío y no una sesión
            var desafio = json.readTree(mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"mfa@mismo.com\",\"password\":\"" + CLAVE + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.mfaConfigurado").value(true))
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(jsonPath("$.secretoMfa").doesNotExist())
                    .andReturn().getResponse().getContentAsString());
            String d = desafio.get("desafioMfa").asText();

            // un código malo, uno ya usado y un token de sesión como desafío no abren nada
            mvc.perform(post("/api/auth/mfa").contentType(ct)
                            .content("{\"desafio\":\"" + d + "\",\"codigo\":\"000000\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/mfa").contentType(ct)
                            .content("{\"desafio\":\"" + d + "\",\"codigo\":\"" + totp.codigo(secreto, paso) + "\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/mfa").contentType(ct)
                            .content("{\"desafio\":\"" + t0.substring(7) + "\",\"codigo\":\"" + totp.codigo(secreto, paso + 1) + "\"}"))
                    .andExpect(status().isUnauthorized());

            // el código bueno y nuevo abre la sesión
            String sesionMfa = json.readTree(mvc.perform(post("/api/auth/mfa").contentType(ct)
                            .content("{\"desafio\":\"" + d + "\",\"codigo\":\"" + totp.codigo(secreto, paso + 1) + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                    .andReturn().getResponse().getContentAsString()).get("token").asText();
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesionMfa))
                    .andExpect(status().isOk());

            // un administrador le reinicia el MFA: se corta su sesión y vuelve a entrar sin segundo factor
            mvc.perform(patch("/api/usuarios/" + usuario + "/mfa/reiniciar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesionMfa))
                    .andExpect(status().isUnauthorized());
            entrarComo("mfa@mismo.com", CLAVE);

            // no se puede reiniciar el propio y la otra empresa no ve a este usuario
            mvc.perform(patch("/api/usuarios/" + usuarioA + "/mfa/reiniciar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().is4xxClientError());
            mvc.perform(patch("/api/usuarios/" + usuario + "/mfa/reiniciar")
                            .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isNotFound());
        } finally {
            borrarUsuarioDePrueba(usuario);
        }
    }

    @Test
    void unCodigoDeIngresoLibreFuncionaEnElLoginYElRegistroYLaConsolaMuestraSuAdministrador() throws Exception {
        String correo = "dueno-codigo@plataforma.test";
        Long empresaD = null;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        String ct = MediaType.APPLICATION_JSON_VALUE;
        try {
            String plataforma = entrarALaPlataforma(correo);

            // el código se guarda como se escribió (mayúsculas, tildes), solo sin espacios de más
            String alta = mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(alta("{\"razonSocial\":\"Ferretería Don Martín S.A.S.\",\"nit\":\"901888999-2\","
                                    + "\"codigoPublico\":\"  Ferretería   Don Martín \",\"planCodigo\":\"BASICO\","
                                    + "\"estadoInicial\":\"ACTIVA\",\"adminNombre\":\"Martín Pérez\","
                                    + "\"adminCorreo\":\"Admin@D.com\",\"adminPassword\":\"ClaveDeD2026\"}")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.empresa.codigoPublico").doesNotExist())
                    .andExpect(jsonPath("$.grupo.duenos[0].nombre").value("Martín Pérez"))
                    .andExpect(jsonPath("$.grupo.duenos[0].correo").value("admin@d.com"))
                    .andReturn().getResponse().getContentAsString();
            empresaD = json.readTree(alta).get("empresa").get("id").asLong();
            // el código no se muestra, pero se guarda como se escribió (lo usa el enlace de registro de proveedores)
            assertEquals("Ferretería Don Martín", jdbc.queryForObject("SELECT codigo_publico FROM empresa WHERE id = ?",
                    String.class, empresaD));

            // la misma empresa con otras mayúsculas ya existe; un código con barra no se acepta
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"901888111-3\","
                                    + "\"codigoPublico\":\"FERRETERÍA DON MARTÍN\",\"planCodigo\":\"BASICO\","
                                    + "\"adminNombre\":\"X\",\"adminCorreo\":\"x@x.com\",\"adminPassword\":\"ClaveDeD2026\"}")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CODIGO_DUPLICADO"));
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"901888222-4\","
                                    + "\"codigoPublico\":\"con/barra\",\"planCodigo\":\"BASICO\","
                                    + "\"adminNombre\":\"X\",\"adminCorreo\":\"y@x.com\",\"adminPassword\":\"ClaveDeD2026\"}")))
                    .andExpect(status().isBadRequest());

            // el administrador entra solo con su correo y su clave, aunque escriba el correo con otras mayúsculas
            for (String escrito : new String[] { "admin@d.com", "Admin@D.com" }) {
                mvc.perform(post("/api/auth/login").contentType(ct)
                                .content("{\"correo\":\"" + escrito + "\",\"password\":\"ClaveDeD2026\"}"))
                        .andExpect(status().isOk());
            }

            // el registro de proveedores resuelve la empresa aunque el código llegue codificado en la dirección
            mvc.perform(post("/api/portal/registro/{empresa}", "Ferretería Don Martín").contentType(ct).content("{}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/portal/registro/{empresa}", "No Existe Esta Empresa").contentType(ct).content("{}"))
                    .andExpect(status().isNotFound());

            // la consola muestra el administrador de cada empresa, sin mezclarlos
            mvc.perform(get("/api/plataforma/empresas/" + empresaD).header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.grupo.duenos[0].correo").value("admin@d.com"))
                    .andExpect(jsonPath("$.administrador").doesNotExist());
            mvc.perform(get("/api/plataforma/empresas/" + empresaA).header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.administrador.correo").value("admin@mismo.com"));
        } finally {
            if (empresaD != null) {
                borrarEmpresaDePrueba(empresaD);
            }
            borrarDuenoDePrueba(correo);
        }
    }

    // ------------------------------------------------------------------ enlace de cotización (spec 031)

    @Autowired private com.proyecto.supply_core.compra.enlace.service.FirmaEnlace firmaEnlace;

    /**
     * Inserta por SQL una RFQ ABIERTA de un producto, con el proveedor invitado y su enlace de cotización.
     *
     * @return {rfq, línea de la RFQ, enlace}
     */
    private Long[] sembrarRfqConEnlace(Long empresa, Long proveedor, Long producto, String consecutivo, int venceEnDias) {
        return jdbc.execute((ConnectionCallback<Long[]>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                long solicitud;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO solicitud_compra (empresa_id, "
                        + "centro_costo_id, usuario_solicitante_id, consecutivo, fecha_requerida, estado) VALUES (?, 1, 1, ?, "
                        + "CURRENT_DATE, 'EN_RFQ')", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, empresa);
                    ps.setString(2, "SOL-" + consecutivo);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        solicitud = rs.getLong(1);
                    }
                }
                long rfq;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO rfq (empresa_id, solicitud_compra_id, "
                        + "usuario_id, consecutivo, fecha_limite, estado, abierta_en) VALUES (?, ?, 1, ?, "
                        + "DATE_ADD(NOW(), INTERVAL 5 DAY), 'ABIERTA', NOW())", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, empresa);
                    ps.setLong(2, solicitud);
                    ps.setString(3, consecutivo);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        rfq = rs.getLong(1);
                    }
                }
                long linea;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO rfq_linea (rfq_id, producto_id, "
                        + "unidad_medida_id, cantidad) SELECT ?, id, unidad_medida_id, 5 FROM producto WHERE id = ?",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, rfq);
                    ps.setLong(2, producto);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        linea = rs.getLong(1);
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO rfq_proveedor (rfq_id, proveedor_id, invitado_en) VALUES (?, ?, NOW())")) {
                    ps.setLong(1, rfq);
                    ps.setLong(2, proveedor);
                    ps.executeUpdate();
                }
                long enlace;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO enlace_cotizacion (empresa_id, rfq_id, "
                        + "proveedor_id, version, vence_en) VALUES (?, ?, ?, 1, DATE_ADD(NOW(), INTERVAL ? DAY))",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, empresa);
                    ps.setLong(2, rfq);
                    ps.setLong(3, proveedor);
                    ps.setInt(4, venceEnDias);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        enlace = rs.getLong(1);
                    }
                }
                st.execute("SET FOREIGN_KEY_CHECKS=1");
                return new Long[] { rfq, linea, enlace };
            }
        });
    }

    private static String cotizacionJson(Long rfqLinea) {
        return "{\"plazoEntregaDias\":3,\"lineas\":[{\"rfqLineaId\":" + rfqLinea + ",\"cantidadOfertada\":5,"
                + "\"unidadOfertada\":\"UND\",\"factorConversion\":1,\"precioUnitarioOfertado\":1000,"
                + "\"impuestoPct\":19}]}";
    }

    @Test
    void elEnlaceDeCotizacionDeUnaEmpresaNuncaMuestraNiGuardaDatosDeOtra() throws Exception {
        MediaType ct = MediaType.APPLICATION_JSON;
        Long[] a = sembrarRfqConEnlace(empresaA, proveedorA, productoA, "RFQ-ENL-A", 5);
        Long[] b = sembrarRfqConEnlace(empresaB, proveedorB, productoB, "RFQ-ENL-B", 5);
        String enlaceA = firmaEnlace.token(a[2], empresaA, 1);
        String enlaceB = firmaEnlace.token(b[2], empresaB, 1);
        String firmaDeA = enlaceA.substring(enlaceA.indexOf('.') + 1);

        // el proveedor de A ve solo la RFQ de A, sin cuenta
        String razonA = jdbc.queryForObject("SELECT razon_social FROM empresa WHERE id = ?", String.class, empresaA);
        mvc.perform(get("/api/publico/cotizar/" + enlaceA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa").value(razonA))
                .andExpect(jsonPath("$.rfq.consecutivo").value("RFQ-ENL-A"))
                .andExpect(jsonPath("$.rfq.lineas.length()").value(1))
                .andExpect(jsonPath("$.rfq.lineas[0].productoId").value(productoA));

        // inventado, con la firma de A sobre el id de B o con otra versión: el mismo 404
        mvc.perform(get("/api/publico/cotizar/" + b[2] + "." + firmaDeA)).andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/cotizar/" + firmaEnlace.token(a[2], empresaA, 2))).andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/cotizar/" + firmaEnlace.token(a[2], empresaB, 1))).andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/cotizar/9999999.abc")).andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/cotizar/no-es-un-enlace")).andExpect(status().isNotFound());

        // con el enlace de A no se puede cotizar una línea de la RFQ de B
        mvc.perform(put("/api/publico/cotizar/" + enlaceA).contentType(ct).content(cotizacionJson(b[1])))
                .andExpect(status().isConflict());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM cotizacion WHERE rfq_id = ?", Integer.class, b[0]));

        // compras de B no ve ni regenera los enlaces de A
        String compradorB = token(empresaB, usuarioB, "COMPRADOR");
        mvc.perform(get("/api/rfqs/" + a[0] + "/enlaces").header(HttpHeaders.AUTHORIZATION, compradorB))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/rfqs/" + a[0] + "/enlaces/" + proveedorA + "/regenerar")
                .header(HttpHeaders.AUTHORIZATION, compradorB)).andExpect(status().isNotFound());

        // compras de A sí ve su enlace pendiente
        String compradorA = token(empresaA, usuarioA, "COMPRADOR");
        mvc.perform(get("/api/rfqs/" + a[0] + "/enlaces").header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].url").value(org.hamcrest.Matchers.endsWith("/cotizar/" + enlaceA)));

        // punta a punta: guarda, envía y el enlace queda cerrado
        mvc.perform(put("/api/publico/cotizar/" + enlaceA).contentType(ct).content(cotizacionJson(a[1])))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("BORRADOR"));
        mvc.perform(post("/api/publico/cotizar/" + enlaceA + "/enviar").contentType(ct).content("{}"))
                .andExpect(status().isNoContent());
        assertEquals("ENVIADA", jdbc.queryForObject("SELECT estado FROM cotizacion WHERE rfq_id = ? AND proveedor_id = ?",
                String.class, a[0], proveedorA));
        assertEquals(empresaA, jdbc.queryForObject("SELECT empresa_id FROM cotizacion WHERE rfq_id = ?", Long.class, a[0]));
        mvc.perform(get("/api/publico/cotizar/" + enlaceA)).andExpect(status().isNotFound());
        mvc.perform(post("/api/publico/cotizar/" + enlaceA + "/enviar").contentType(ct).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/rfqs/" + a[0] + "/enlaces").header(HttpHeaders.AUTHORIZATION, compradorA))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].estado").value("USADO"))
                .andExpect(jsonPath("$[0].url").doesNotExist());

        // el de B sigue sirviendo solo para B
        mvc.perform(get("/api/publico/cotizar/" + enlaceB)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rfq.consecutivo").value("RFQ-ENL-B"));

        // regenerar: el enlace anterior deja de servir
        mvc.perform(post("/api/rfqs/" + b[0] + "/enlaces/" + proveedorB + "/regenerar")
                .header(HttpHeaders.AUTHORIZATION, compradorB)).andExpect(status().isOk());
        mvc.perform(get("/api/publico/cotizar/" + enlaceB)).andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/cotizar/" + firmaEnlace.token(b[2], empresaB, 2))).andExpect(status().isOk());

        // vencido: el mismo 404
        Long[] vencido = sembrarRfqConEnlace(empresaA, proveedorA, productoA, "RFQ-ENL-V", -1);
        mvc.perform(get("/api/publico/cotizar/" + firmaEnlace.token(vencido[2], empresaA, 1)))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ grupos de empresas y super administrador (spec 035)

    private static final String CLAVE_GRUPO = "ClaveDelGrupo2026";

    /** Valor numérico de un campo de una respuesta JSON, por su ruta (por ejemplo {@code totales.neto}). */
    private static java.math.BigDecimal numero(String cuerpo, String ruta) throws Exception {
        com.fasterxml.jackson.databind.JsonNode n = new com.fasterxml.jackson.databind.ObjectMapper().readTree(cuerpo);
        for (String parte : ruta.split("\\.")) {
            n = n.get(parte);
        }
        return n.isNull() ? java.math.BigDecimal.ZERO : new java.math.BigDecimal(n.asText());
    }

    /** Borra todo lo que crea la prueba de grupos para que las demás pruebas de la clase no lo vean. */
    private void limpiarGrupos(String dueno, List<String> correos, List<Long> empresasDelGrupo, List<Long> grupos,
            Long empresaC) {
        correos = new java.util.ArrayList<>(correos);
        for (Long g : grupos) {
            if (g != null) {
                correos.addAll(jdbc.queryForList("SELECT correo FROM usuario_grupo WHERE grupo_id = ?", String.class, g));
            }
        }
        String marcas = String.join(",", java.util.Collections.nCopies(correos.size(), "?"));
        List<Long> usuariosVinculados = jdbc.queryForList("SELECT usuario_id FROM usuario_grupo_empresa WHERE usuario_grupo_id IN "
                + "(SELECT id FROM usuario_grupo WHERE correo IN (" + marcas + "))", Long.class, correos.toArray());
        for (Long id : usuariosVinculados) {
            jdbc.update("DELETE FROM refresh_token WHERE usuario_id = ?", id);
            jdbc.update("DELETE FROM notificacion WHERE usuario_id = ?", id);
            jdbc.update("DELETE FROM recuperacion_password WHERE usuario_id = ?", id);
            jdbc.update("DELETE FROM auditoria WHERE usuario_id = ?", id);
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", id);
        }
        jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_grupo_id IN "
                + "(SELECT id FROM usuario_grupo WHERE correo IN (" + marcas + "))", correos.toArray());
        for (Long id : usuariosVinculados) {
            jdbc.update("DELETE FROM usuario WHERE id = ?", id);
        }
        jdbc.update("DELETE FROM usuario_grupo WHERE correo IN (" + marcas + ")", correos.toArray());
        for (Long e : empresasDelGrupo) {
            jdbc.update("UPDATE empresa SET grupo_id = NULL WHERE id = ?", e);
        }
        for (Long g : grupos) {
            if (g != null) {
                jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", g);
            }
        }
        jdbc.update("DELETE FROM auditoria_plataforma WHERE accion LIKE 'GRUPO_%'");
        if (empresaC != null) {
            borrarEmpresaDePrueba(empresaC);
        }
        borrarDuenoDePrueba(dueno);
    }

    // ------------------------------------------------------------------ dueño y sedes (spec 065)

    /** Entra por el ingreso único con el correo y la clave y devuelve el cuerpo de la respuesta (200). */
    private String loginDueno(String correo, String clave) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"password\":\"" + clave + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** Elige una sede con el comprobante de la elección y devuelve la sesión (200). */
    private String elegirSede(String comprobante, Long empresa) throws Exception {
        return mvc.perform(post("/api/auth/sedes/elegir").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comprobante\":\"" + comprobante + "\",\"empresaId\":" + empresa + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** El header Authorization de una sesión (el campo {@code token} de la respuesta de ingreso). */
    private static String bearer(String sesion) throws Exception {
        return "Bearer " + new com.fasterxml.jackson.databind.ObjectMapper().readTree(sesion).get("token").asText();
    }

    /** El comprobante de elección de una respuesta de ingreso con varias sedes. */
    private static String comprobante(String respuestaLogin) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuestaLogin).get("eleccionSede")
                .get("comprobante").asText();
    }

    /** Crea una empresa suelta (sin grupo) con suscripción activa, solo para pruebas; se borra con borrarEmpresaDePrueba. */
    private Long empresaSuelta(String codigo, String nit) {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "Empresa " + codigo, "Empresa " + codigo, nit, codigo);
        Long id = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = ?", Long.class, codigo);
        jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado) SELECT ?, id, 'ACTIVA' FROM plan WHERE codigo = 'EMPRESARIAL'", id);
        return id;
    }

    /** Valor numérico del reporte de una empresa leído como su administrador de compras. */
    private java.math.BigDecimal reporteDe(Long empresa, Long usuario, String ruta, String campo) throws Exception {
        return numero(mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, token(empresa, usuario, "ADMIN_COMPRAS")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), campo);
    }

    // ------------------------------------------------------------------ empresas y sedes desde la plataforma (spec 060, 065)

    private static final String CLAVE_ADMIN_SEDE = "ClaveDeSede2026";

    /** Crea una categoría y un producto con el código dado dentro de la empresa y devuelve el id del producto. */
    private Long productoEn(Long empresa, String codigo, String nombre) {
        return EmpresaContexto.como(empresa, () -> {
            CategoriaProducto cat = new CategoriaProducto();
            cat.setNombre("Cat " + codigo);
            cat = categorias.save(cat);
            Producto p = new Producto();
            p.setCodigo(codigo);
            p.setNombre(nombre);
            p.setCategoria(cat);
            p.setUnidadMedida(unidades.findAll().get(0));
            return productos.save(p).getId();
        });
    }

    /** Cuerpo del alta de una empresa de prueba (ACTIVA salvo que el estado se cambie después); el administrador es el dueño. */
    private static String cuerpoAlta(String razon, String nombreComercial, String nit, String correoAdmin, String estado) {
        return alta("{\"razonSocial\":\"" + razon + "\",\"nombreComercial\":\"" + nombreComercial + "\",\"nit\":\"" + nit
                + "\",\"estadoInicial\":\"" + estado + "\",\"adminNombre\":\"Dueño " + nombreComercial
                + "\",\"adminCorreo\":\"" + correoAdmin + "\",\"adminPassword\":\"" + CLAVE_ADMIN_SEDE + "\"}");
    }

    /** Cuerpo de "Agregar sede" (spec 065): solo los datos de la sede; el dueño es el del grupo. */
    private static String cuerpoSede(String razon, String nombreComercial, String nit) {
        return "{\"razonSocial\":\"" + razon + "\",\"nombreComercial\":\"" + nombreComercial + "\",\"nit\":\"" + nit
                + "\",\"direccionPrincipal\":\"Calle 9 # 8-7\",\"estadoInicial\":\"PRUEBA\"}";
    }

    /** Borra todo lo que crean las pruebas de esta spec: dueños, grupos, empresas y sus productos. */
    private void limpiarEmpresasDeSedes(String dueno, List<String> correosDueno, String... nits) {
        List<Long> empresasDePrueba = new java.util.ArrayList<>();
        List<Long> gruposDePrueba = new java.util.ArrayList<>();
        for (String nit : nits) {
            empresasDePrueba.addAll(jdbc.queryForList("SELECT id FROM empresa WHERE nit = ?", Long.class, nit));
            gruposDePrueba.addAll(jdbc.queryForList("SELECT DISTINCT grupo_id FROM empresa WHERE nit = ? AND grupo_id IS NOT NULL",
                    Long.class, nit));
        }
        limpiarGrupos(dueno, correosDueno, empresasDePrueba, gruposDePrueba, null);
        for (Long e : empresasDePrueba) {
            borrarEmpresaDePrueba(e);
        }
    }

    @Test
    void agregarSedeCreaUnaEmpresaAisladaEnElGrupoYElDuenoEntraALasDosConSuClave() throws Exception {
        String dueno = "dueno-sede@plataforma.test";
        String correoDueno = "admin@origen-sede.test";
        String nit = "902100100-1";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        try {
            String plataforma = entrarALaPlataforma(dueno);
            // alta con los datos nuevos: marca, subdominio, correos, dirección; crea la sede principal y al dueño
            String origenJson = mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(alta("{\"razonSocial\":\"Ferretería Sede S.A.S.\","
                                    + "\"nombreComercial\":\"Ferretería Sede\",\"nit\":\"" + nit + "\","
                                    + "\"correoEmpresa\":\"info@sede.test\",\"direccionPrincipal\":\"Carrera 7 # 1-2\","
                                    + "\"subdominio\":\"Ferre-Sede\",\"correoEmergencia\":\"urgencia@sede.test\","
                                    + "\"estadoInicial\":\"PRUEBA\",\"diasPrueba\":7,\"adminNombre\":\"Dueño Origen\","
                                    + "\"adminTelefono\":\"3105550000\",\"adminCorreo\":\"" + correoDueno + "\","
                                    + "\"adminPassword\":\"" + CLAVE_ADMIN_SEDE + "\"}")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.empresa.nombreComercial").value("Ferretería Sede"))
                    .andExpect(jsonPath("$.empresa.subdominio").value("ferre-sede"))
                    .andExpect(jsonPath("$.empresa.diasPrueba").value(7))
                    .andExpect(jsonPath("$.empresa.venceEn").value(java.time.LocalDate.now().plusDays(7).toString()))
                    .andExpect(jsonPath("$.grupo.duenos.length()").value(1))
                    .andReturn().getResponse().getContentAsString();
            Long origen = json.readTree(origenJson).get("empresa").get("id").asLong();
            assertEquals("Sede principal", jdbc.queryForObject("SELECT nombre FROM sede WHERE empresa_id = ?", String.class, origen));
            assertEquals("Carrera 7 # 1-2", jdbc.queryForObject("SELECT direccion FROM sede WHERE empresa_id = ?", String.class, origen));
            // el alta dejó el grupo, la cuenta del dueño y su vínculo; el usuario interno no tiene correo de ingreso
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo ug JOIN usuario_grupo_empresa uge "
                    + "ON uge.usuario_grupo_id = ug.id WHERE ug.correo = ? AND uge.empresa_id = ?", Integer.class, correoDueno, origen));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE empresa_id = ? AND correo_login IS NOT NULL",
                    Integer.class, origen));
            // subdominio repetido (sin distinguir mayúsculas) o reservado: se rechaza y no crea nada
            Integer empresasAntes = jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class);
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"902100999-1\",\"subdominio\":\"FERRE-SEDE\","
                                    + "\"adminNombre\":\"X\",\"adminCorreo\":\"x@otra-sede.test\",\"adminPassword\":\"ClaveDeSede2026\"}")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SUBDOMINIO_DUPLICADO"));
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"902100999-1\",\"subdominio\":\"www\","
                                    + "\"adminNombre\":\"X\",\"adminCorreo\":\"x@otra-sede.test\",\"adminPassword\":\"ClaveDeSede2026\"}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("SUBDOMINIO_RESERVADO"));
            // confirmación distinta: 400 y no se crea nada
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"902100999-1\",\"adminNombre\":\"X\","
                                    + "\"adminCorreo\":\"x@otra-sede.test\",\"adminPassword\":\"ClaveDeSede2026\","
                                    + "\"adminPasswordConfirmacion\":\"ClaveDeSede2027\"}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("CONFIRMACION_NO_COINCIDE"));
            // el correo del dueño ya registrado no se repite en otra empresa: 409 y no crea nada
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(alta("{\"razonSocial\":\"Otra\",\"nit\":\"902100999-1\",\"adminNombre\":\"X\","
                                    + "\"adminCorreo\":\"" + correoDueno + "\",\"adminPassword\":\"ClaveDeSede2026\"}")))
                    .andExpect(status().isConflict());
            assertEquals(empresasAntes, jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class));

            // agregar sede a una empresa sin grupo ni dueño: 409 SIN_DUENO y no crea nada
            mvc.perform(post("/api/plataforma/empresas/" + empresaA + "/sedes").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(cuerpoSede("Ferretería Sede S.A.S.", "Ferretería Sin Dueño", "902100777-1")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_DUENO"));
            assertEquals(empresasAntes, jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class));

            String rutaSedes = "/api/plataforma/empresas/" + origen + "/sedes";
            String sedeJson = mvc.perform(post(rutaSedes).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoSede("Ferretería Sede S.A.S.", "Ferretería Sede Norte", nit)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.sede.empresa.nit").value(nit))
                    .andExpect(jsonPath("$.sede.grupo.sedes.length()").value(2))
                    .andExpect(jsonPath("$.duenosVinculados[0]").value(correoDueno))
                    .andReturn().getResponse().getContentAsString();
            Long sede = json.readTree(sedeJson).get("sede").get("empresa").get("id").asLong();
            Long grupo = json.readTree(sedeJson).get("grupoId").asLong();
            assertEquals(grupo, jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, origen));
            assertEquals(grupo, jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, sede));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sede WHERE empresa_id = ?", Integer.class, sede));
            // la sede nueva quedó con el dueño vinculado, sin que nadie le pida correo ni clave
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo_empresa uge JOIN usuario_grupo ug "
                    + "ON ug.id = uge.usuario_grupo_id WHERE ug.correo = ?", Integer.class, correoDueno));

            // la consola ve al dueño del grupo y ningún administrador (el usuario interno del dueño no cuenta)
            mvc.perform(get("/api/plataforma/empresas/" + origen).header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.grupo.duenos[0].correo").value(correoDueno))
                    .andExpect(jsonPath("$.administrador").doesNotExist())
                    .andExpect(jsonPath("$.grupo.sedes.length()").value(2));

            // cada empresa solo ve lo suyo: producto con el mismo código en cada una, sedes físicas propias
            Long internoO = jdbc.queryForObject("SELECT usuario_id FROM usuario_grupo_empresa WHERE empresa_id = ?", Long.class, origen);
            Long internoS = jdbc.queryForObject("SELECT usuario_id FROM usuario_grupo_empresa WHERE empresa_id = ?", Long.class, sede);
            String tokenO = token(origen, internoO, "ADMIN_SISTEMA");
            String tokenS = token(sede, internoS, "ADMIN_SISTEMA");
            Long productoO = productoEn(origen, "P-SEDE", "Cable de la matriz");
            Long productoS = productoEn(sede, "P-SEDE", "Cable de la sede norte");
            mvc.perform(get("/api/productos/" + productoO).header(HttpHeaders.AUTHORIZATION, tokenS)).andExpect(status().isNotFound());
            mvc.perform(get("/api/productos/" + productoS).header(HttpHeaders.AUTHORIZATION, tokenO)).andExpect(status().isNotFound());
            mvc.perform(get("/api/productos/" + productoO).header(HttpHeaders.AUTHORIZATION, tokenO)).andExpect(status().isOk());
            Long sedeFisicaO = jdbc.queryForObject("SELECT id FROM sede WHERE empresa_id = ?", Long.class, origen);
            Long sedeFisicaS = jdbc.queryForObject("SELECT id FROM sede WHERE empresa_id = ?", Long.class, sede);
            mvc.perform(get("/api/sedes").header(HttpHeaders.AUTHORIZATION, tokenO)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(sedeFisicaO));
            mvc.perform(get("/api/sedes").header(HttpHeaders.AUTHORIZATION, tokenS)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(sedeFisicaS));
            // la razón social y el NIT solo los cambia la consola (D58, spec 062): aunque los mande, no cambian
            assertEquals("Ferretería Sede Norte",
                    jdbc.queryForObject("SELECT nombre_comercial FROM empresa WHERE id = ?", String.class, sede));
            String razonAntes = jdbc.queryForObject("SELECT razon_social FROM empresa WHERE id = ?", String.class, sede);
            String nitAjeno = jdbc.queryForObject("SELECT nit FROM empresa WHERE id = ?", String.class, empresaA);
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, tokenS).contentType(ct)
                            .content("{\"razonSocial\":\"Ferretería Sede Norte S.A.S.\",\"nit\":\"" + nitAjeno
                                    + "\",\"nombreComercial\":\"Ferretería Sede Norte\",\"monedaBase\":\"COP\"}"))
                    .andExpect(status().isOk());
            assertEquals(razonAntes,
                    jdbc.queryForObject("SELECT razon_social FROM empresa WHERE id = ?", String.class, sede));
            assertEquals(nit, jdbc.queryForObject("SELECT nit FROM empresa WHERE id = ?", String.class, sede));
            mvc.perform(put("/api/sedes/" + sedeFisicaO).header(HttpHeaders.AUTHORIZATION, tokenS).contentType(ct)
                            .content("{\"nombre\":\"Robada\"}"))
                    .andExpect(status().isNotFound());
            // el administrador de la empresa no crea sedes
            mvc.perform(post("/api/sedes").header(HttpHeaders.AUTHORIZATION, tokenO).contentType(ct)
                            .content("{\"nombre\":\"Nueva\"}"))
                    .andExpect(status().isMethodNotAllowed());

            // el dueño entra con el mismo correo y clave: elige entre las dos sedes y en cada una actúa como administrador
            String login = loginDueno(correoDueno, CLAVE_ADMIN_SEDE);
            assertEquals(2, json.readTree(login).get("eleccionSede").get("sedes").size());
            assertTrue(json.readTree(login).get("token").isNull());
            for (Long e : new Long[] { origen, sede }) {
                String sesion = elegirSede(comprobante(login), e);
                assertEquals(e, jwtUtil.validar(json.readTree(sesion).get("token").asText()).empresaId());
                assertEquals("ADMIN_SISTEMA", json.readTree(sesion).get("usuario").get("roles").get(0).asText());
                assertTrue(json.readTree(sesion).get("usuario").get("dueno").asBoolean());
            }

            // ---- restablecer la clave de un administrador común de la sede (spec 060): el usuario del dueño no se toca
            jdbc.update("INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password) VALUES (?, ?, ?, ?, ?)",
                    sede, "Admin Norte", "admin@norte-sede.test", "admin@norte-sede.test", passwordEncoder.encode(CLAVE_ADMIN_SEDE));
            Long adminS = jdbc.queryForObject("SELECT id FROM usuario WHERE empresa_id = ? AND correo = ?", Long.class, sede,
                    "admin@norte-sede.test");
            jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = 'ADMIN_SISTEMA'", adminS);
            String rutaClave = "/api/plataforma/empresas/" + sede + "/administrador/clave";
            String nueva = "Clave#Nueva2026!";
            String cuerpoClave = "{\"correo\":\"%s\",\"passwordNueva\":\"%s\",\"passwordConfirmacion\":\"%s\",\"reiniciarMfa\":false}";
            mvc.perform(post(rutaClave).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoClave.formatted("admin@norte-sede.test", nueva, "Clave#Otra2026!")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("CONFIRMACION_NO_COINCIDE"));
            mvc.perform(post(rutaClave).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoClave.formatted("admin@norte-sede.test", "debil1", "debil1")))
                    .andExpect(status().isBadRequest());
            // el usuario interno del dueño no se restablece por aquí (se hace en Grupos)
            mvc.perform(post(rutaClave).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoClave.formatted(correoDueno, nueva, nueva)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            // el administrador de la OTRA empresa no es de esta: 404
            mvc.perform(post("/api/plataforma/empresas/" + origen + "/administrador/clave")
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoClave.formatted("admin@norte-sede.test", nueva, nueva)))
                    .andExpect(status().isNotFound());
            String hashDueno = jdbc.queryForObject("SELECT hash_password FROM usuario_grupo WHERE correo = ?", String.class, correoDueno);
            mvc.perform(post(rutaClave).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoClave.formatted("admin@norte-sede.test", nueva, nueva)))
                    .andExpect(status().isNoContent());
            assertEquals(hashDueno, jdbc.queryForObject("SELECT hash_password FROM usuario_grupo WHERE correo = ?", String.class, correoDueno));
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"admin@norte-sede.test\",\"password\":\"" + nueva + "\"}"))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"admin@norte-sede.test\",\"password\":\"" + CLAVE_ADMIN_SEDE + "\"}"))
                    .andExpect(status().isUnauthorized());
            // la clave no queda en ninguna auditoría
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria_plataforma WHERE detalle LIKE ?", Integer.class,
                    "%" + nueva + "%"));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE detalle LIKE ?", Integer.class,
                    "%" + nueva + "%"));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'USUARIO_RESTABLECER_PASSWORD' "
                    + "AND detalle LIKE '%por la plataforma%'", Integer.class, sede) >= 1);
        } finally {
            limpiarEmpresasDeSedes(dueno, List.of(correoDueno), nit);
        }
    }

    @Test
    void laSedePuedeRepetirElNitSoloDentroDelGrupoYLaPruebaSeAjustaSoloEnPrueba() throws Exception {
        String dueno = "dueno-nit@plataforma.test";
        String nitO = "902200200-1";
        String nitX = "902200300-1";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        try {
            String plataforma = entrarALaPlataforma(dueno);
            Long origen = json.readTree(mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(cuerpoAlta("Cliente Nit S.A.S.", "Cliente Nit", nitO, "admin@nit-o.test", "ACTIVA")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("empresa").get("id").asLong();
            Long otra = json.readTree(mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(cuerpoAlta("Otro Cliente S.A.S.", "Otro Cliente", nitX, "admin@nit-x.test", "PRUEBA")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("empresa").get("id").asLong();

            // la sede repite el NIT de su cliente
            String sedeJson = mvc.perform(post("/api/plataforma/empresas/" + origen + "/sedes")
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoSede("Cliente Nit S.A.S.", "Cliente Nit Sur", nitO)))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            Long sede = json.readTree(sedeJson).get("sede").get("empresa").get("id").asLong();
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM empresa WHERE nit = ?", Integer.class, nitO));

            // un alta normal con ese NIT sigue dando 409
            Integer empresasAntes = jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class);
            mvc.perform(post("/api/plataforma/empresas").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(cuerpoAlta("Intruso S.A.S.", "Intruso", nitO, "admin@nit-i.test", "ACTIVA")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NIT_DUPLICADO"));
            // agregar sede a otro cliente con el NIT de ese cliente: 409 y no se crea la empresa
            mvc.perform(post("/api/plataforma/empresas/" + otra + "/sedes").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content(cuerpoSede("Cliente Nit S.A.S.", "Cliente Nit Robada", nitO)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NIT_DUPLICADO"));
            assertEquals(empresasAntes, jdbc.queryForObject("SELECT COUNT(*) FROM empresa", Integer.class));

            // editar: con el NIT de otro grupo se rechaza; dentro del grupo se conserva; la auditoría guarda el cambio
            String edicion = "{\"nombreComercial\":\"%s\",\"razonSocial\":\"Otro Cliente S.A.S.\",\"nit\":\"%s\","
                    + "\"correoEmpresa\":\"info@x.test\",\"telefonoAdmin\":\"3001112222\",\"direccionPrincipal\":\"Calle 5\"}";
            mvc.perform(put("/api/plataforma/empresas/" + otra).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(edicion.formatted("Otro Cliente", nitO)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NIT_DUPLICADO"));
            mvc.perform(put("/api/plataforma/empresas/" + sede).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content(edicion.formatted("Cliente Nit Sur Editada", nitO)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresa.nombreComercial").value("Cliente Nit Sur Editada"));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria_plataforma WHERE accion = 'EMPRESA_EDITAR' AND empresa_id = ? "
                    + "AND detalle LIKE '%nombreComercial: Cliente Nit Sur -> Cliente Nit Sur Editada%'", Integer.class, sede) == 1);

            // ajustar la prueba: la empresa en PRUEBA recalcula el fin; la ACTIVA responde 409
            String hoy = java.time.LocalDate.now().toString();
            mvc.perform(put("/api/plataforma/empresas/" + otra + "/prueba").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"inicioPeriodo\":\"" + hoy + "\",\"diasPrueba\":30}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresa.diasPrueba").value(30))
                    .andExpect(jsonPath("$.empresa.venceEn").value(java.time.LocalDate.now().plusDays(30).toString()));
            mvc.perform(put("/api/plataforma/empresas/" + origen + "/prueba").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"inicioPeriodo\":\"" + hoy + "\",\"diasPrueba\":30}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NO_ESTA_EN_PRUEBA"));
            // ya no se piden fechas fuera de rango
            mvc.perform(put("/api/plataforma/empresas/" + otra + "/prueba").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"inicioPeriodo\":\"2020-01-01\",\"diasPrueba\":30}"))
                    .andExpect(status().isBadRequest());
        } finally {
            limpiarEmpresasDeSedes(dueno, List.of(), "902200200-1", "902200300-1");
        }
    }


    @Test
    void unTokenDeEmpresaNoEntraALasRutasNuevasDeLaConsola() throws Exception {
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String ct = MediaType.APPLICATION_JSON_VALUE;
        String base = "/api/plataforma/empresas/" + empresaA;
        mvc.perform(put(base).header(HttpHeaders.AUTHORIZATION, adminA).contentType(ct).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(base + "/prueba").header(HttpHeaders.AUTHORIZATION, adminA).contentType(ct).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(base + "/administrador/clave").header(HttpHeaders.AUTHORIZATION, adminA).contentType(ct).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(base + "/sedes").header(HttpHeaders.AUTHORIZATION, adminA).contentType(ct).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(base + "/sedes").contentType(ct).content("{}")).andExpect(status().isUnauthorized());
    }

    @Test
    void restablecerLaClaveDelAdminSoloTocaSuEmpresa() throws Exception {
        String dueno = "dueno-clave@plataforma.test";
        String hashB = jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, usuarioB);
        try {
            String plataforma = entrarALaPlataforma(dueno);
            // el correo del administrador de B en la ruta de A: 404 y el hash de B no cambia
            mvc.perform(post("/api/plataforma/empresas/" + empresaA + "/administrador/clave")
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"correo\":\"admin@mismob.com\",\"passwordNueva\":\"Clave#Nueva2026!\","
                                    + "\"passwordConfirmacion\":\"Clave#Nueva2026!\",\"reiniciarMfa\":true}"))
                    .andExpect(status().isNotFound());
            assertEquals(hashB, jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, usuarioB));
            // un correo que no es de administrador de A tampoco
            mvc.perform(post("/api/plataforma/empresas/" + empresaA + "/administrador/clave")
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"correo\":\"nadie@x.com\",\"passwordNueva\":\"Clave#Nueva2026!\","
                                    + "\"passwordConfirmacion\":\"Clave#Nueva2026!\",\"reiniciarMfa\":false}"))
                    .andExpect(status().isNotFound());
        } finally {
            borrarDuenoDePrueba(dueno);
        }
    }

    @Test
    void laBaseYaNoExigeNitUnicoYTodaEmpresaTieneNombreComercialYSede() {
        String nitA = jdbc.queryForObject("SELECT nit FROM empresa WHERE id = ?", String.class, empresaA);
        // V75: el índice del NIT ya no es único (lo exige Java, salvo dentro de un grupo)
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "Misma razón", "Misma marca", nitA, "mismo-nit-v75");
        try {
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM empresa WHERE nit = ?", Integer.class, nitA));
        } finally {
            jdbc.update("DELETE FROM empresa WHERE codigo_publico = 'mismo-nit-v75'");
        }
        // las empresas que ya existían quedaron con marca (= razón social) y con sede
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM empresa WHERE nombre_comercial IS NULL OR nombre_comercial = ''",
                Integer.class));
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM sede WHERE empresa_id = ?", Integer.class, empresaA) >= 1);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM permiso WHERE codigo = 'SEDE_GESTIONAR' "
                + "AND nombre <> 'Editar sede (nombre, dirección y mapa)'", Integer.class));
    }

    @Test
    void elDuenoEntraASusSedesSinVolverAIngresarYNadieVeLoDeOtroGrupo() throws Exception {
        String dueno = "dueno-grupo@plataforma.test";
        String correoS1 = "super1@grupo.test";
        String correoS2 = "super2@grupo.test";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        Long empresaC = null;
        Long grupo1 = null;
        Long grupo2 = null;
        // inventario valorizado de A y B: costo 50 y 4 unidades (se restaura al terminar)
        java.math.BigDecimal costoA = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        java.math.BigDecimal costoB = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoB);
        List<java.math.BigDecimal> stockPrevio = new java.util.ArrayList<>();
        for (Object[] par : new Object[][] { { empresaA, productoA, bodegaA }, { empresaB, productoB, bodegaB } }) {
            List<java.math.BigDecimal> previo = jdbc.queryForList("SELECT cantidad FROM stock_producto_bodega "
                    + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, par[1], par[2]);
            stockPrevio.add(previo.isEmpty() ? null : previo.get(0));
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 4) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 4", par[0], par[1], par[2]);
        }
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 50 WHERE id IN (?, ?)", productoA, productoB);
            String plataforma = entrarALaPlataforma(dueno);
            empresaC = empresaSuelta("empresa-c-grupo", "900000777-7");

            // ---- la plataforma arma dos grupos: {A, B} con S1, y {C} con S2
            grupo1 = json.readTree(mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Grupo Uno Fuga\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            grupo2 = json.readTree(mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Grupo Dos Fuga\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"grupo uno fuga\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("GRUPO_DUPLICADO"));

            // clave débil: se rechaza sin crear nada
            String ruta1 = "/api/plataforma/grupos/" + grupo1 + "/super-admin";
            mvc.perform(post(ruta1).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"S1\",\"correo\":\"" + correoS1 + "\",\"password\":\"Corta123\"}"))
                    .andExpect(status().isBadRequest());
            String s1 = mvc.perform(post(ruta1).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"Dueño Uno\",\"correo\":\"" + correoS1.toUpperCase() + "\",\"confirmarCorreo\":\""
                                    + correoS1 + "\",\"password\":\"" + CLAVE_GRUPO + "\",\"confirmarPassword\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.correo").value(correoS1))
                    .andExpect(jsonPath("$.hashPassword").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            Long idS1 = json.readTree(s1).get("id").asLong();
            mvc.perform(post(ruta1).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"Otro\",\"correo\":\"" + correoS1 + "\",\"confirmarCorreo\":\"" + correoS1
                                    + "\",\"password\":\"" + CLAVE_GRUPO + "\",\"confirmarPassword\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CORREO_DUPLICADO"));

            // al asignar las empresas queda un usuario vinculado en cada una (el de C sigue sin existir)
            for (Long e : new Long[] { empresaA, empresaB }) {
                mvc.perform(put("/api/plataforma/empresas/" + e + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                                .contentType(ct).content("{\"grupoId\":" + grupo1 + "}"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.grupoId").value(grupo1));
            }
            mvc.perform(put("/api/plataforma/empresas/" + empresaC + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":" + grupo2 + "}"))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/plataforma/grupos/" + grupo2 + "/super-admin").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Dueño Dos\",\"correo\":\"" + correoS2 + "\",\"confirmarCorreo\":\"" + correoS2
                                    + "\",\"password\":\"" + CLAVE_GRUPO + "\",\"confirmarPassword\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isCreated());
            String vinculado = "SELECT COUNT(*) FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id JOIN rol r ON r.id = ur.rol_id "
                    + "WHERE u.empresa_id = ? AND u.correo = ? AND u.activo = 1 AND r.codigo = 'ADMIN_SISTEMA'";
            assertEquals(1, jdbc.queryForObject(vinculado, Integer.class, empresaA, correoS1));
            assertEquals(1, jdbc.queryForObject(vinculado, Integer.class, empresaB, correoS1));
            assertEquals(0, jdbc.queryForObject(vinculado, Integer.class, empresaC, correoS1));
            assertEquals(1, jdbc.queryForObject(vinculado, Integer.class, empresaC, correoS2));
            assertEquals(0, jdbc.queryForObject(vinculado, Integer.class, empresaA, correoS2));
            // un correo que ya usa otro usuario (de cualquier empresa) no sirve para un dueño: el mismo 409 genérico
            mvc.perform(post(ruta1).header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"Choca\",\"correo\":\"admin@mismo.com\",\"confirmarCorreo\":\"admin@mismo.com\",\"password\":\""
                                    + CLAVE_GRUPO + "\",\"confirmarPassword\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CORREO_DUPLICADO"));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM usuario_grupo WHERE correo = 'admin@mismo.com'", Integer.class));
            // la consola lista el grupo con sus empresas y su dueño
            mvc.perform(get("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + grupo1 + ")].empresas.length()").value(2))
                    .andExpect(jsonPath("$[?(@.id==" + grupo1 + ")].superAdmins[0].correo").value(correoS1));

            // ---- ingreso único: una clave equivocada da 401; con dos sedes hay que elegir; con una entra directo
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"" + correoS1 + "\",\"password\":\"otraClave123\"}"))
                    .andExpect(status().isUnauthorized());
            String loginS1 = loginDueno(correoS1, CLAVE_GRUPO);
            assertTrue(json.readTree(loginS1).get("token").isNull());
            assertEquals(2, json.readTree(loginS1).get("eleccionSede").get("sedes").size());
            String sesionC = loginDueno(correoS2, CLAVE_GRUPO);
            String tokenC = bearer(sesionC);
            assertEquals(empresaC, jwtUtil.validar(tokenC.substring(7)).empresaId());
            assertTrue(json.readTree(sesionC).get("usuario").get("dueno").asBoolean());
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, tokenC))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(empresaC));

            // ---- entrar a cada sede sin volver a escribir la clave: sesión normal de esa sede
            String sesionA = elegirSede(comprobante(loginS1), empresaA);
            String sesionB = elegirSede(comprobante(loginS1), empresaB);
            String tokenA = bearer(sesionA);
            String tokenB = bearer(sesionB);
            String refreshA = json.readTree(sesionA).get("refreshToken").asText();
            assertEquals(empresaA, jwtUtil.validar(tokenA.substring(7)).empresaId());
            assertEquals(empresaB, jwtUtil.validar(tokenB.substring(7)).empresaId());
            assertEquals("ADMIN_SISTEMA", json.readTree(sesionA).get("usuario").get("roles").get(0).asText());
            // dentro de A solo se ve lo de A (y su propio usuario vinculado), nunca lo de B ni el vínculo de C
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido[?(@.correo=='" + correoS1 + "')]").isNotEmpty())
                    .andExpect(jsonPath("$.contenido[?(@.correo=='" + correoS2 + "')]").isEmpty());
            String productosA = mvc.perform(get("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertTrue(productosA.contains("Cable de la empresa A") && !productosA.contains("Cable de la empresa B"));
            // la sesión normal se renueva con su refresh token
            mvc.perform(post("/api/auth/refresh").contentType(ct).content("{\"refreshToken\":\"" + refreshA + "\"}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, tokenA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

            // ---- una sede de otro grupo, o inexistente, da 404 (en las dos direcciones)
            mvc.perform(post("/api/auth/sedes/" + empresaC + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/999999/entrar").header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/" + empresaA + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenC)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/" + empresaB + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenC)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());

            // ---- un administrador normal de A no ve nada del grupo ni de B
            String normalA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, normalA)).andExpect(status().isNotFound());
            mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, normalA)).andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/" + empresaB + "/entrar").header(HttpHeaders.AUTHORIZATION, normalA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/plataforma/empresas/" + empresaB + "/grupo").header(HttpHeaders.AUTHORIZATION, normalA)
                            .contentType(ct).content("{\"grupoId\":null}"))
                    .andExpect(status().isUnauthorized());

            // ---- los tokens no se cruzan: el de plataforma no entra al dueño y el de empresa no abre la consola
            mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, plataforma)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, plataforma)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/dueno/tablero")).andExpect(status().isUnauthorized());
            // las rutas viejas del grupo ya no existen: sin token, 401 igual que cualquier ruta protegida
            mvc.perform(get("/api/grupo/empresas")).andExpect(status().isUnauthorized());

            // ---- el tablero suma lo que cada empresa ve en sus propios reportes
            String hoy = java.time.LocalDate.now().toString();
            String inicio = java.time.LocalDate.now().withDayOfMonth(1).toString();
            String tablero = mvc.perform(get("/api/dueno/tablero?desde=" + inicio + "&hasta=" + hoy)
                            .header(HttpHeaders.AUTHORIZATION, tokenA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresas.length()").value(2))
                    .andReturn().getResponse().getContentAsString();
            var filas = json.readTree(tablero).get("empresas");
            java.math.BigDecimal sumaVentas = java.math.BigDecimal.ZERO;
            java.math.BigDecimal sumaCompras = java.math.BigDecimal.ZERO;
            java.math.BigDecimal sumaInventario = java.math.BigDecimal.ZERO;
            for (var fila : filas) {
                Long id = fila.get("empresaId").asLong();
                String tokenEmpresa = id.equals(empresaA) ? tokenA : tokenB;
                String consulta = "?desde=" + inicio + "&hasta=" + hoy;
                // el dueño no tiene los permisos de reportes de compras e inventario de la empresa: se leen con el jefe de compras
                String comprador = id.equals(empresaA) ? token(empresaA, usuarioA, "ADMIN_COMPRAS") : token(empresaB, usuarioB, "ADMIN_COMPRAS");
                java.math.BigDecimal ventas = numero(mvc.perform(get("/api/reportes/ventas" + consulta)
                        .header(HttpHeaders.AUTHORIZATION, tokenEmpresa)).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString(), "totales.neto");
                java.math.BigDecimal compras = numero(mvc.perform(get("/api/reportes/gasto" + consulta)
                        .header(HttpHeaders.AUTHORIZATION, comprador)).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString(), "total");
                java.math.BigDecimal inventario = numero(mvc.perform(get("/api/reportes/inventario")
                        .header(HttpHeaders.AUTHORIZATION, comprador)).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString(), "valorTotal");
                assertEquals(0, ventas.compareTo(new java.math.BigDecimal(fila.get("ventasNetas").asText())), "ventas " + id);
                assertEquals(0, compras.compareTo(new java.math.BigDecimal(fila.get("compras").asText())), "compras " + id);
                assertEquals(0, inventario.compareTo(new java.math.BigDecimal(fila.get("inventarioValorizado").asText())),
                        "inventario " + id);
                assertTrue(compras.signum() > 0 && inventario.signum() > 0, "la prueba necesita cifras reales en " + id);
                sumaVentas = sumaVentas.add(ventas);
                sumaCompras = sumaCompras.add(compras);
                sumaInventario = sumaInventario.add(inventario);
            }
            var total = json.readTree(tablero).get("total");
            assertEquals(0, sumaVentas.compareTo(new java.math.BigDecimal(total.get("ventasNetas").asText())));
            assertEquals(0, sumaCompras.compareTo(new java.math.BigDecimal(total.get("compras").asText())));
            assertEquals(0, sumaInventario.compareTo(new java.math.BigDecimal(total.get("inventarioValorizado").asText())));
            // el otro dueño solo ve su sede (vacía): nada de A ni de B
            mvc.perform(get("/api/dueno/tablero?desde=" + inicio + "&hasta=" + hoy).header(HttpHeaders.AUTHORIZATION, tokenC))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresas.length()").value(1))
                    .andExpect(jsonPath("$.empresas[0].empresaId").value(empresaC))
                    .andExpect(jsonPath("$.total.compras").value(0.0));

            // ---- sacar a B del grupo corta lo suyo: su usuario vinculado queda inactivo y su sesión deja de valer
            mvc.perform(put("/api/plataforma/empresas/" + empresaB + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":null}"))
                    .andExpect(status().isOk());
            assertEquals(0, jdbc.queryForObject(vinculado, Integer.class, empresaB, correoS1));
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenB)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/sedes/" + empresaB + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, tokenA))
                    .andExpect(jsonPath("$.length()").value(1));

            // ---- desactivar al dueño corta su sesión y la de sus sedes, y no puede volver a entrar
            mvc.perform(patch("/api/plataforma/grupos/" + grupo1 + "/super-admin/" + idS1)
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct).content("{\"activo\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenA)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").contentType(ct).content("{\"refreshToken\":\"" + refreshA + "\"}"))
                    .andExpect(status().isUnauthorized());
            assertEquals(0, jdbc.queryForObject(vinculado, Integer.class, empresaA, correoS1));
            mvc.perform(post("/api/auth/login").contentType(ct)
                            .content("{\"correo\":\"" + correoS1 + "\",\"password\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isUnauthorized());
            // reactivarlo devuelve el acceso a las sedes que siguen en su grupo (con el mismo usuario, sin duplicarlo)
            mvc.perform(patch("/api/plataforma/grupos/" + grupo1 + "/super-admin/" + idS1)
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct).content("{\"activo\":true}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(true));
            assertEquals(1, jdbc.queryForObject(vinculado, Integer.class, empresaA, correoS1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE empresa_id = ? AND correo = ?",
                    Integer.class, empresaA, correoS1));
        } finally {
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoA, productoA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoB, productoB);
            Object[][] filasStock = { { productoA, bodegaA }, { productoB, bodegaB } };
            for (int i = 0; i < filasStock.length; i++) {
                if (stockPrevio.get(i) == null) {
                    jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", filasStock[i]);
                } else {
                    jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?",
                            stockPrevio.get(i), filasStock[i][0], filasStock[i][1]);
                }
            }
            List<Long> grupos = new java.util.ArrayList<>(java.util.Arrays.asList(grupo1, grupo2));
            grupos.addAll(jdbc.queryForList("SELECT DISTINCT grupo_id FROM empresa WHERE id IN (?, ?, ?) AND grupo_id IS NOT NULL",
                    Long.class, empresaA, empresaB, empresaC == null ? -1L : empresaC));
            limpiarGrupos(dueno, List.of(correoS1, correoS2), List.of(empresaA, empresaB, empresaC == null ? -1L : empresaC),
                    grupos, empresaC);
        }
    }

    /**
     * El usuario interno de un dueño lo administra solo el grupo: el admin de la empresa no puede cambiarle clave,
     * datos, estado, MFA ni permisos (409), el login normal no lo acepta aun con una clave conocida puesta en la base, y
     * al reiniciar el MFA del dueño se cortan sus sesiones de sede (token y refresh).
     */
    @Test
    void elUsuarioInternoDelDuenoNoSeTocaNiSeEntraPorSuClaveYReiniciarMfaCortaSusSesiones() throws Exception {
        String dueno = "dueno-guardas@plataforma.test";
        String correoS = "super-guardas@grupo.test";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        Long grupo = null;
        try {
            String plataforma = entrarALaPlataforma(dueno);
            grupo = json.readTree(mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Grupo Guardas Fuga\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            String respuestaS = mvc.perform(post("/api/plataforma/grupos/" + grupo + "/super-admin")
                            .header(HttpHeaders.AUTHORIZATION, plataforma).contentType(ct)
                            .content("{\"nombre\":\"Dueño Guardas\",\"correo\":\"" + correoS + "\",\"confirmarCorreo\":\"" + correoS
                                    + "\",\"password\":\"" + CLAVE_GRUPO + "\",\"confirmarPassword\":\"" + CLAVE_GRUPO + "\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            Long idS = json.readTree(respuestaS).get("id").asLong();
            mvc.perform(put("/api/plataforma/empresas/" + empresaA + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":" + grupo + "}"))
                    .andExpect(status().isOk());
            Long vinculadoId = jdbc.queryForObject("SELECT usuario_id FROM usuario_grupo_empresa WHERE usuario_grupo_id = ? "
                    + "AND empresa_id = ?", Long.class, idS, empresaA);

            // ---- el admin normal de la empresa no puede tocarlo: 409 USUARIO_DE_GRUPO y nada cambia
            String admin = token(empresaA, usuarioA, "ADMIN_SISTEMA");
            String hashAntes = jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, vinculadoId);
            String base = "/api/usuarios/" + vinculadoId;
            mvc.perform(put(base + "/password").header(HttpHeaders.AUTHORIZATION, admin).contentType(ct)
                            .content("{\"passwordNueva\":\"ClaveFuerte-Nueva-2026\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            mvc.perform(put(base).header(HttpHeaders.AUTHORIZATION, admin).contentType(ct)
                            .content("{\"nombreCompleto\":\"Otro\",\"correo\":\"cambiado@x.test\",\"roles\":[\"CAJERO\"]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            mvc.perform(patch(base + "/desactivar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            mvc.perform(patch(base + "/activar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            mvc.perform(patch(base + "/mfa/reiniciar").header(HttpHeaders.AUTHORIZATION, admin))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            mvc.perform(put(base + "/permisos").header(HttpHeaders.AUTHORIZATION, admin).contentType(ct)
                            .content("{\"ajustes\":[]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("USUARIO_DE_GRUPO"));
            assertEquals(hashAntes, jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, vinculadoId));
            assertEquals(correoS, jdbc.queryForObject("SELECT correo FROM usuario WHERE id = ?", String.class, vinculadoId));

            // ---- la clave del usuario interno no sirve: el ingreso único compara con la cuenta del dueño
            jdbc.update("UPDATE usuario SET hash_password = ? WHERE id = ?", passwordEncoder.encode("ClaveConocida-2026"), vinculadoId);
            for (String clave : new String[] { "ClaveConocida-2026", "otra-clave-cualquiera" }) {
                mvc.perform(post("/api/auth/login").contentType(ct).content("{\"correo\":\"" + correoS
                                + "\",\"password\":\"" + clave + "\"}"))
                        .andExpect(status().isUnauthorized());
            }

            // ---- la sesión de sede abierta por el dueño se renueva... hasta que se reinicia su MFA
            String sesion = loginDueno(correoS, CLAVE_GRUPO);
            String tokenEmpresa = bearer(sesion);
            String refresh = json.readTree(sesion).get("refreshToken").asText();
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenEmpresa)).andExpect(status().isOk());

            mvc.perform(post("/api/plataforma/grupos/" + grupo + "/super-admin/" + idS + "/reiniciar-mfa")
                            .header(HttpHeaders.AUTHORIZATION, plataforma))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, tokenEmpresa)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").contentType(ct).content("{\"refreshToken\":\"" + refresh + "\"}"))
                    .andExpect(status().isUnauthorized());
            // el usuario vinculado sigue activo (solo se cortaron sus sesiones)
            assertEquals(1, jdbc.queryForObject("SELECT activo FROM usuario WHERE id = ?", Integer.class, vinculadoId));
        } finally {
            List<Long> grupos = new java.util.ArrayList<>(java.util.Arrays.asList(grupo));
            grupos.addAll(jdbc.queryForList("SELECT DISTINCT grupo_id FROM empresa WHERE id = ? AND grupo_id IS NOT NULL",
                    Long.class, empresaA));
            limpiarGrupos(dueno, List.of(correoS), List.of(empresaA), grupos, null);
        }
    }

    // ------------------------------------------------------------------ pruebas de fuga del dueño (spec 065, §5)

    /** Fuga 1 y 4: el dueño no elige ni cambia a una sede de otro grupo, ni con su comprobante ni con su sesión. */
    @Test
    void duenoNoEligeNiCambiaASedeDeOtroGrupo() throws Exception {
        Long extra = empresaSuelta("fuga065-extra1", "900065001-1");
        Long[] x = sembrarDueno("unoX", "dueno-fuga1x@a.com", empresaA, extra);
        Long[] y = sembrarDueno("unoY", "dueno-fuga1y@b.com", empresaB);
        String ct = MediaType.APPLICATION_JSON_VALUE;
        try {
            String login = loginDueno("dueno-fuga1x@a.com", CLAVE);
            String comprobante = comprobante(login);
            // el comprobante de X con la sede de Y (otro grupo): 404
            mvc.perform(post("/api/auth/sedes/elegir").contentType(ct)
                            .content("{\"comprobante\":\"" + comprobante + "\",\"empresaId\":" + empresaB + "}"))
                    .andExpect(status().isNotFound());
            // un comprobante alterado: 401
            mvc.perform(post("/api/auth/sedes/elegir").contentType(ct)
                            .content("{\"comprobante\":\"" + comprobante.substring(0, comprobante.length() - 3)
                                    + "abc\",\"empresaId\":" + empresaA + "}"))
                    .andExpect(status().isUnauthorized());
            // la de su grupo sí
            String sesionX = elegirSede(comprobante, empresaA);
            String tokenX = bearer(sesionX);
            String refreshX = new com.fasterxml.jackson.databind.ObjectMapper().readTree(sesionX).get("refreshToken").asText();
            // con su sesión: cambiar a la sede de Y da 404; a su otra sede, 200
            mvc.perform(post("/api/auth/sedes/" + empresaB + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenX)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/" + extra + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenX)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + refreshX + "\"}"))
                    .andExpect(status().isOk());
            // y el dueño de Y tampoco entra a las de X
            String tokenY = bearer(loginDueno("dueno-fuga1y@b.com", CLAVE));
            mvc.perform(post("/api/auth/sedes/" + empresaA + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/sedes/" + extra + "/entrar").header(HttpHeaders.AUTHORIZATION, tokenY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
        } finally {
            borrarDueno(x);
            borrarDueno(y);
            borrarEmpresaDePrueba(extra);
        }
    }

    /** Fuga 2: una sede con el vínculo (usuario interno) desactivado no aparece ni deja entrar. */
    @Test
    void duenoNoEntraASedeConVinculoInactivo() throws Exception {
        Long extra = empresaSuelta("fuga065-extra2", "900065002-2");
        Long[] x = sembrarDueno("dosX", "dueno-fuga2@a.com", empresaA, extra);
        try {
            jdbc.update("UPDATE usuario SET activo = 0 WHERE id = ?", x[3]);
            // con una sola sede activa entra directo a ella
            String token = bearer(loginDueno("dueno-fuga2@a.com", CLAVE));
            assertEquals(empresaA, jwtUtil.validar(token.substring(7)).empresaId());
            mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(empresaA));
            mvc.perform(post("/api/auth/sedes/" + extra + "/entrar").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isNotFound());
        } finally {
            borrarDueno(x);
            borrarEmpresaDePrueba(extra);
        }
    }

    /** Fuga 3: un ADMIN_SISTEMA sin vínculo a una cuenta de dueño no ve ni cambia sedes ni abre el tablero. */
    @Test
    void administradorSinVinculoNoVeNiCambiaSedes() throws Exception {
        String admin = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        mvc.perform(get("/api/auth/sedes").header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/sedes/" + empresaB + "/entrar").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/sedes/" + empresaA + "/entrar").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isNotFound());
    }

    /** Fuga 5: el tablero del dueño suma solo sus sedes con vínculo activo; ni la sede con vínculo inactivo ni otra empresa. */
    @Test
    void tableroDelDuenoSumaSoloSusSedesActivas() throws Exception {
        Long[] x = sembrarDueno("cincoX", "dueno-fuga5@a.com", empresaA, empresaB);
        java.math.BigDecimal costoA = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoA);
        java.math.BigDecimal costoB = jdbc.queryForObject("SELECT costo_referencia FROM producto WHERE id = ?",
                java.math.BigDecimal.class, productoB);
        List<java.math.BigDecimal> stockPrevio = new java.util.ArrayList<>();
        for (Object[] par : new Object[][] { { empresaA, productoA, bodegaA }, { empresaB, productoB, bodegaB } }) {
            List<java.math.BigDecimal> previo = jdbc.queryForList("SELECT cantidad FROM stock_producto_bodega "
                    + "WHERE producto_id = ? AND bodega_id = ?", java.math.BigDecimal.class, par[1], par[2]);
            stockPrevio.add(previo.isEmpty() ? null : previo.get(0));
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 4) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 4", par[0], par[1], par[2]);
        }
        try {
            jdbc.update("UPDATE producto SET costo_referencia = 50 WHERE id IN (?, ?)", productoA, productoB);
            jdbc.update("UPDATE usuario SET activo = 0 WHERE id = ?", x[3]);     // el vínculo con B queda inactivo
            String hoy = java.time.LocalDate.now().toString();
            String inicio = java.time.LocalDate.now().withDayOfMonth(1).toString();
            String tokenX = bearer(loginDueno("dueno-fuga5@a.com", CLAVE));
            String tablero = mvc.perform(get("/api/dueno/tablero?desde=" + inicio + "&hasta=" + hoy)
                            .header(HttpHeaders.AUTHORIZATION, tokenX))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.empresas.length()").value(1))
                    .andExpect(jsonPath("$.empresas[0].empresaId").value(empresaA))
                    .andReturn().getResponse().getContentAsString();
            java.math.BigDecimal inventarioA = reporteDe(empresaA, usuarioA, "/api/reportes/inventario", "valorTotal");
            java.math.BigDecimal inventarioB = reporteDe(empresaB, usuarioB, "/api/reportes/inventario", "valorTotal");
            assertTrue(inventarioA.signum() > 0 && inventarioB.signum() > 0, "la prueba necesita inventario en las dos");
            assertEquals(0, inventarioA.compareTo(numero(tablero, "total.inventarioValorizado")));
            assertTrue(inventarioA.add(inventarioB).compareTo(numero(tablero, "total.inventarioValorizado")) != 0,
                    "el total no suma la sede con vínculo inactivo");
        } finally {
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoA, productoA);
            jdbc.update("UPDATE producto SET costo_referencia = ? WHERE id = ?", costoB, productoB);
            Object[][] filasStock = { { productoA, bodegaA }, { productoB, bodegaB } };
            for (int i = 0; i < filasStock.length; i++) {
                if (stockPrevio.get(i) == null) {
                    jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id = ? AND bodega_id = ?", filasStock[i]);
                } else {
                    jdbc.update("UPDATE stock_producto_bodega SET cantidad = ? WHERE producto_id = ? AND bodega_id = ?",
                            stockPrevio.get(i), filasStock[i][0], filasStock[i][1]);
                }
            }
            borrarDueno(x);
        }
    }

    /** Fuga 7: recuperar la clave del dueño crea una sola fila en la empresa de su sede y no toca nada de otras empresas. */
    @Test
    void recuperarDelDuenoNoTocaOtraEmpresa() throws Exception {
        String correo = "dueno-fuga7@a.com";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        Long[] x = sembrarDueno("sieteX", correo, empresaA);
        String hashDeOtros = jdbc.queryForObject("SELECT GROUP_CONCAT(hash_password ORDER BY id) FROM usuario WHERE id <> ?",
                String.class, x[2]);
        Integer versionesDeOtros = jdbc.queryForObject("SELECT COALESCE(SUM(version_sesion), 0) FROM usuario WHERE id <> ?",
                Integer.class, x[2]);
        Integer filasAntes = jdbc.queryForObject("SELECT COUNT(*) FROM recuperacion_password", Integer.class);
        org.mockito.Mockito.clearInvocations(emailClient);
        try {
            mvc.perform(post("/api/auth/recuperar").contentType(ct).content("{\"correo\":\"" + correo + "\"}"))
                    .andExpect(status().isAccepted());
            assertEquals(filasAntes + 1, jdbc.queryForObject("SELECT COUNT(*) FROM recuperacion_password", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM recuperacion_password WHERE usuario_id = ? AND empresa_id = ?",
                    Integer.class, x[2], empresaA));
            org.mockito.ArgumentCaptor<String> cuerpo = org.mockito.ArgumentCaptor.forClass(String.class);
            org.mockito.Mockito.verify(emailClient, org.mockito.Mockito.times(1))
                    .enviar(org.mockito.ArgumentMatchers.eq(correo), org.mockito.ArgumentMatchers.anyString(), cuerpo.capture());
            String texto = cuerpo.getValue();
            int desde = texto.indexOf("es: ") + 4;
            String token = texto.substring(desde, texto.indexOf(" .", desde));

            String hashCuentaAntes = jdbc.queryForObject("SELECT hash_password FROM usuario_grupo WHERE id = ?", String.class, x[1]);
            String hashInternoAntes = jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, x[2]);
            String nueva = "Dueno#Nuevo2026!";
            mvc.perform(post("/api/auth/restablecer").contentType(ct)
                            .content("{\"token\":\"" + token + "\",\"passwordNueva\":\"" + nueva + "\"}"))
                    .andExpect(status().is2xxSuccessful());
            // cambia la clave de la cuenta, no la del usuario interno ni la de nadie más
            assertTrue(!hashCuentaAntes.equals(
                    jdbc.queryForObject("SELECT hash_password FROM usuario_grupo WHERE id = ?", String.class, x[1])));
            assertEquals(hashInternoAntes, jdbc.queryForObject("SELECT hash_password FROM usuario WHERE id = ?", String.class, x[2]));
            assertEquals(hashDeOtros, jdbc.queryForObject("SELECT GROUP_CONCAT(hash_password ORDER BY id) FROM usuario WHERE id <> ?",
                    String.class, x[2]));
            assertEquals(versionesDeOtros, jdbc.queryForObject("SELECT COALESCE(SUM(version_sesion), 0) FROM usuario WHERE id <> ?",
                    Integer.class, x[2]));
            loginDueno(correo, nueva);
            mvc.perform(post("/api/auth/login").contentType(ct).content("{\"correo\":\"" + correo + "\",\"password\":\"" + CLAVE + "\"}"))
                    .andExpect(status().isUnauthorized());
        } finally {
            jdbc.update("DELETE FROM recuperacion_password WHERE usuario_id = ?", x[2]);
            borrarDueno(x);
        }
    }


    // ------------------------------------------------------------------ traslados entre empresas del grupo (spec 035)

    /** Valor entero de un campo de una respuesta JSON por su ruta con puntos (por ejemplo {@code resumen.id}). */
    private static long entero(String cuerpo, String ruta) throws Exception {
        com.fasterxml.jackson.databind.JsonNode n = new com.fasterxml.jackson.databind.ObjectMapper().readTree(cuerpo);
        for (String parte : ruta.split("\\.")) {
            n = n.get(parte);
        }
        return n.asLong();
    }

    /** Existencia de un producto en una bodega (0 si no hay fila). */
    private java.math.BigDecimal existencia(Long producto, Long bodega) {
        List<java.math.BigDecimal> l = jdbc.queryForList("SELECT cantidad FROM stock_producto_bodega WHERE producto_id = ? "
                + "AND bodega_id = ?", java.math.BigDecimal.class, producto, bodega);
        return l.isEmpty() ? java.math.BigDecimal.ZERO : l.get(0);
    }

    private static String envioJson(Long destino, Long bodega, Long producto, String cantidad) {
        return "{\"empresaDestinoId\":" + destino + ",\"bodegaOrigenId\":" + bodega + ",\"lineas\":[{\"productoId\":" + producto
                + ",\"cantidad\":" + cantidad + "}],\"nota\":\"Para la sede B\"}";
    }

    @Test
    void losTrasladosEntreEmpresasDelGrupoMuevenElStockEnLasDosYNingunaOtraEmpresaLosVe() throws Exception {
        String dueno = "dueno-traslado@plataforma.test";
        String ct = MediaType.APPLICATION_JSON_VALUE;
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        Long empresaC = null;
        Long grupo1 = null;
        Long grupo2 = null;
        // se guarda lo que había para dejar las demás pruebas como estaban
        List<java.util.Map<String, Object>> stockPrevio = jdbc.queryForList("SELECT producto_id, bodega_id, cantidad FROM "
                + "stock_producto_bodega WHERE producto_id IN (?, ?)", productoA, productoB);
        java.util.Map<String, Object> costosPrevios = jdbc.queryForMap("SELECT "
                + "(SELECT costo_promedio FROM producto WHERE id = ?) AS cpa, (SELECT costo_referencia FROM producto WHERE id = ?) AS cra, "
                + "(SELECT costo_promedio FROM producto WHERE id = ?) AS cpb, (SELECT costo_referencia FROM producto WHERE id = ?) AS crb",
                productoA, productoA, productoB, productoB);
        try {
            jdbc.update("UPDATE stock_producto_bodega SET cantidad = 0 WHERE producto_id IN (?, ?)", productoA, productoB);
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 20) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 20", empresaA, productoA, bodegaA);
            jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 5) "
                    + "ON DUPLICATE KEY UPDATE cantidad = 5", empresaB, productoB, bodegaB);
            jdbc.update("UPDATE producto SET costo_promedio = 80, costo_referencia = 80 WHERE id = ?", productoA);
            jdbc.update("UPDATE producto SET costo_promedio = 100, costo_referencia = 100 WHERE id = ?", productoB);

            String plataforma = entrarALaPlataforma(dueno);
            jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                    "Empresa C Traslados S.A.S.", "Empresa C Traslados S.A.S.", "900000888-8", "empresa-c-traslados");
            empresaC = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'empresa-c-traslados'", Long.class);
            jdbc.update("INSERT INTO suscripcion (empresa_id, plan_id, estado) SELECT ?, id, 'ACTIVA' FROM plan "
                    + "WHERE codigo = 'EMPRESARIAL'", empresaC);
            Long usuarioC = EmpresaContexto.como(empresaC, () -> {
                Usuario u = new Usuario();
                u.setNombreCompleto("Dueño de C");
                u.setCorreo("dueno@c.com");
                u.setHashPassword(passwordEncoder.encode(CLAVE));
                u.getRoles().add(roles.findByCodigo("ADMIN_SISTEMA").orElseThrow());
                return usuarios.save(u).getId();
            });
            grupo1 = json.readTree(mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Grupo Traslados Uno\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            grupo2 = json.readTree(mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"nombre\":\"Grupo Traslados Dos\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
            for (Long e : new Long[] { empresaA, empresaB }) {
                mvc.perform(put("/api/plataforma/empresas/" + e + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                        .contentType(ct).content("{\"grupoId\":" + grupo1 + "}")).andExpect(status().isOk());
            }
            mvc.perform(put("/api/plataforma/empresas/" + empresaC + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                    .contentType(ct).content("{\"grupoId\":" + grupo2 + "}")).andExpect(status().isOk());

            String ta = token(empresaA, usuarioA, "ALMACENISTA");
            String tb = token(empresaB, usuarioB, "ALMACENISTA");
            String tc = token(empresaC, usuarioC, "ADMIN_SISTEMA");
            String cajeroA = token(empresaA, usuarioA, "CAJERO");
            final String base = "/api/traslados-grupo";

            // ---- destinos: solo las otras empresas del mismo grupo (id y nombre); el cajero no tiene el permiso
            mvc.perform(get(base + "/destinos").header(HttpHeaders.AUTHORIZATION, ta)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(empresaB))
                    .andExpect(jsonPath("$[0].nit").doesNotExist());
            mvc.perform(get(base + "/destinos").header(HttpHeaders.AUTHORIZATION, tb)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(empresaA));
            mvc.perform(get(base + "/destinos").header(HttpHeaders.AUTHORIZATION, tc)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get(base + "/destinos").header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, cajeroA).contentType(ct)
                    .content(envioJson(empresaB, bodegaA, productoA, "1"))).andExpect(status().isForbidden());

            // ---- enviar a otro grupo, a sí misma o a una que no existe: 404 y no se mueve nada
            for (Long destino : new Long[] { empresaC, empresaA, 999999L }) {
                mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                        .content(envioJson(destino, bodegaA, productoA, "1"))).andExpect(status().isNotFound());
            }
            assertEquals(0, new java.math.BigDecimal("20").compareTo(existencia(productoA, bodegaA)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM traslado_grupo", Integer.class));

            // ---- sin pareja de código en la destino: 409 con la lista, y nada sale de la origen
            jdbc.update("UPDATE producto SET codigo = 'P-777' WHERE id = ?", productoB);
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(envioJson(empresaB, bodegaA, productoA, "3")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRODUCTOS_SIN_PAREJA"))
                    .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("P-001")));
            assertEquals(0, new java.math.BigDecimal("20").compareTo(existencia(productoA, bodegaA)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM traslado_grupo", Integer.class));
            // con el mismo código de barras sí se empareja (aunque el código sea otro)
            jdbc.update("UPDATE producto SET codigo_barras = '7701234567890' WHERE id IN (?, ?)", productoA, productoB);

            // ---- un producto o una bodega de la otra empresa no existen para quien envía
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(envioJson(empresaB, bodegaB, productoA, "1"))).andExpect(status().isNotFound());
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(envioJson(empresaB, bodegaA, productoB, "1"))).andExpect(status().isNotFound());

            // ---- enviar T1 (10 u): baja el stock de A al instante, con kardex y costo; queda en tránsito
            String t1 = mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(envioJson(empresaB, bodegaA, productoA, "10")))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.resumen.estado").value("EN_TRANSITO"))
                    .andExpect(jsonPath("$.resumen.sentido").value("ENVIADO"))
                    .andExpect(jsonPath("$.resumen.consecutivo").value(org.hamcrest.Matchers.startsWith("TG-")))
                    .andExpect(jsonPath("$.lineas[0].codigo").value("P-001"))
                    .andExpect(jsonPath("$.lineas[0].costoUnitario").value(80.0))
                    .andReturn().getResponse().getContentAsString();
            long id1 = entero(t1, "resumen.id");
            long linea1 = json.readTree(t1).get("lineas").get(0).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));
            assertEquals(0, new java.math.BigDecimal("5").compareTo(existencia(productoB, bodegaB)), "B no recibe hasta que reciba");
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE empresa_id = ? AND "
                    + "tipo = 'SALIDA_TRASLADO_GRUPO' AND referencia_tipo = 'TRASLADO_GRUPO' AND referencia_id = ? AND cantidad = 10 "
                    + "AND costo_unitario = 80", Integer.class, empresaA, id1));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'TRASLADO_GRUPO_ENVIAR'",
                    Integer.class, empresaA));
            // aviso a quien recibe en la destino, y a nadie en la origen
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? AND evento = "
                    + "'TRASLADO_GRUPO_ENVIADO'", Integer.class, usuarioB));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? AND evento = "
                    + "'TRASLADO_GRUPO_ENVIADO'", Integer.class, usuarioA));

            // ---- sin stock suficiente: 409 y no queda ni el traslado ni el consecutivo gastado
            int antes = jdbc.queryForObject("SELECT COUNT(*) FROM traslado_grupo", Integer.class);
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(envioJson(empresaB, bodegaA, productoA, "100")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"));
            assertEquals(antes, jdbc.queryForObject("SELECT COUNT(*) FROM traslado_grupo", Integer.class));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));

            // ---- ninguna otra empresa ve ni toca T1; la origen y la destino sí, cada una con SUS productos
            String ruta1 = base + "/" + id1;
            mvc.perform(get(ruta1).header(HttpHeaders.AUTHORIZATION, tc)).andExpect(status().isNotFound());
            mvc.perform(post(ruta1 + "/recibir").header(HttpHeaders.AUTHORIZATION, tc).contentType(ct)
                    .content("{\"bodegaDestinoId\":" + bodegaB + ",\"lineas\":[{\"lineaId\":" + linea1
                            + ",\"cantidadRecibida\":1}]}")).andExpect(status().isNotFound());
            mvc.perform(post(ruta1 + "/anular").header(HttpHeaders.AUTHORIZATION, tc).contentType(ct)
                    .content("{\"motivo\":\"x\"}")).andExpect(status().isNotFound());
            mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, tc)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido.length()").value(0));
            mvc.perform(get(ruta1).header(HttpHeaders.AUTHORIZATION, ta)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.lineas[0].codigo").value("P-001"));
            mvc.perform(get(ruta1).header(HttpHeaders.AUTHORIZATION, tb)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.resumen.sentido").value("RECIBIDO"))
                    .andExpect(jsonPath("$.lineas[0].codigo").value("P-777"))
                    .andExpect(jsonPath("$.lineas[0].productoId").value(productoB));
            mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, tb)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.contenido.length()").value(1));
            mvc.perform(get(ruta1).header(HttpHeaders.AUTHORIZATION, cajeroA)).andExpect(status().isForbidden());
            // la destino no anula y la origen no recibe: nada se mueve
            mvc.perform(post(ruta1 + "/anular").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content("{\"motivo\":\"x\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SOLO_ORIGEN_ANULA"));
            mvc.perform(post(ruta1 + "/recibir").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content("{\"bodegaDestinoId\":" + bodegaA + ",\"lineas\":[{\"lineaId\":" + linea1
                                    + ",\"cantidadRecibida\":1}]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SOLO_DESTINO_RECIBE"));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));

            // ---- T2 (4 u): anular devuelve el stock a la origen con su movimiento y ya no se puede recibir
            String t2 = mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(envioJson(empresaB, bodegaA, productoA, "4")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long id2 = entero(t2, "resumen.id");
            long linea2 = json.readTree(t2).get("lineas").get(0).get("id").asLong();
            assertEquals(0, new java.math.BigDecimal("6").compareTo(existencia(productoA, bodegaA)));
            String reciboT2 = "{\"bodegaDestinoId\":" + bodegaB + ",\"lineas\":[{\"lineaId\":" + linea2 + ",\"cantidadRecibida\":%s}]}";
            mvc.perform(post(base + "/" + id2 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content(reciboT2.formatted("5")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CANTIDAD_INVALIDA"));
            mvc.perform(post(base + "/" + id2 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content("{\"bodegaDestinoId\":" + bodegaA + ",\"lineas\":[{\"lineaId\":" + linea2
                                    + ",\"cantidadRecibida\":1}]}"))
                    .andExpect(status().isNotFound()); // una bodega de la OTRA empresa no existe para la destino
            mvc.perform(post(base + "/" + id2 + "/anular").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content("{\"motivo\":\" \"}")).andExpect(status().isBadRequest());
            mvc.perform(post(base + "/" + id2 + "/anular").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content("{\"motivo\":\"Me equivoqué de cantidad\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.resumen.estado").value("ANULADO"))
                    .andExpect(jsonPath("$.motivoAnulacion").value("Me equivoqué de cantidad"));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE empresa_id = ? AND "
                    + "tipo = 'ENTRADA_TRASLADO_GRUPO' AND referencia_id = ? AND cantidad = 4", Integer.class, empresaA, id2));
            mvc.perform(post(base + "/" + id2 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content(reciboT2.formatted("4")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADO_NO_EN_TRANSITO"));
            mvc.perform(post(base + "/" + id2 + "/anular").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content("{\"motivo\":\"otra vez\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADO_NO_EN_TRANSITO"));
            assertEquals(0, new java.math.BigDecimal("5").compareTo(existencia(productoB, bodegaB)));

            // ---- con un traslado en tránsito no se saca a A ni a B del grupo ni se pasa a otro (409)
            mvc.perform(put("/api/plataforma/empresas/" + empresaA + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":null}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADOS_EN_TRANSITO"));
            mvc.perform(put("/api/plataforma/empresas/" + empresaA + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":" + grupo2 + "}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADOS_EN_TRANSITO"));
            mvc.perform(put("/api/plataforma/empresas/" + empresaB + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":null}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADOS_EN_TRANSITO"));
            assertEquals(grupo1, jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, empresaA));
            assertEquals(grupo1, jdbc.queryForObject("SELECT grupo_id FROM empresa WHERE id = ?", Long.class, empresaB));

            // ---- recibir T1 con faltante: sube B con lo que llegó (7), al costo de la línea y con su costo promedio
            mvc.perform(post(ruta1 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content("{\"bodegaDestinoId\":" + bodegaB + ",\"lineas\":[{\"lineaId\":" + linea1
                                    + ",\"cantidadRecibida\":7}],\"nota\":\"Faltaron 3\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.resumen.estado").value("RECIBIDO"))
                    .andExpect(jsonPath("$.lineas[0].cantidad").value(10.0))
                    .andExpect(jsonPath("$.lineas[0].cantidadRecibida").value(7.0))
                    .andExpect(jsonPath("$.lineas[0].faltante").value(3.0))
                    .andExpect(jsonPath("$.notaRecepcion").value("Faltaron 3"));
            assertEquals(0, new java.math.BigDecimal("12").compareTo(existencia(productoB, bodegaB)));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));
            // (5 × 100 + 7 × 80) ÷ 12 = 88,3333
            java.math.BigDecimal promedioB = jdbc.queryForObject("SELECT costo_promedio FROM producto WHERE id = ?",
                    java.math.BigDecimal.class, productoB);
            assertTrue(promedioB.subtract(new java.math.BigDecimal("88.3333")).abs().compareTo(new java.math.BigDecimal("0.001")) < 0,
                    "costo promedio de B: " + promedioB);
            assertEquals(0, new java.math.BigDecimal("80").compareTo(jdbc.queryForObject("SELECT costo_promedio FROM producto "
                    + "WHERE id = ?", java.math.BigDecimal.class, productoA)), "el costo de A no cambia");
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE empresa_id = ? AND "
                    + "tipo = 'ENTRADA_TRASLADO_GRUPO' AND referencia_id = ? AND cantidad = 7 AND costo_unitario = 80 "
                    + "AND bodega_destino_id = ?", Integer.class, empresaB, id1, bodegaB));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? AND accion = 'TRASLADO_GRUPO_RECIBIR'",
                    Integer.class, empresaB));
            // los 3 que no llegaron no aparecen en ninguna: el stock total del grupo bajó en 3
            assertEquals(0, new java.math.BigDecimal("22").compareTo(existencia(productoA, bodegaA).add(existencia(productoB, bodegaB))));
            // no se recibe dos veces ni se anula uno recibido
            mvc.perform(post(ruta1 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content("{\"bodegaDestinoId\":" + bodegaB + ",\"lineas\":[{\"lineaId\":" + linea1
                                    + ",\"cantidadRecibida\":7}]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADO_NO_EN_TRANSITO"));
            mvc.perform(post(ruta1 + "/anular").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content("{\"motivo\":\"tarde\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADO_NO_EN_TRANSITO"));
            assertEquals(0, new java.math.BigDecimal("12").compareTo(existencia(productoB, bodegaB)));

            // ---- si A ya no es del grupo del traslado, B no lo recibe (409); se simula por SQL porque la API ya lo impide
            String t3 = mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(envioJson(empresaB, bodegaA, productoA, "2")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long id3 = entero(t3, "resumen.id");
            long linea3 = json.readTree(t3).get("lineas").get(0).get("id").asLong();
            jdbc.update("UPDATE empresa SET grupo_id = NULL WHERE id = ?", empresaA);
            mvc.perform(post(base + "/" + id3 + "/recibir").header(HttpHeaders.AUTHORIZATION, tb).contentType(ct)
                            .content("{\"bodegaDestinoId\":" + bodegaB + ",\"lineas\":[{\"lineaId\":" + linea3
                                    + ",\"cantidadRecibida\":2}]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRASLADO_FUERA_DEL_GRUPO"));
            assertEquals(0, new java.math.BigDecimal("12").compareTo(existencia(productoB, bodegaB)));
            jdbc.update("UPDATE empresa SET grupo_id = ? WHERE id = ?", grupo1, empresaA);
            // anulado T3, ya se puede sacar a A del grupo
            mvc.perform(post(base + "/" + id3 + "/anular").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content("{\"motivo\":\"Prueba\"}")).andExpect(status().isOk());
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(productoA, bodegaA)));
            mvc.perform(put("/api/plataforma/empresas/" + empresaA + "/grupo").header(HttpHeaders.AUTHORIZATION, plataforma)
                            .contentType(ct).content("{\"grupoId\":null}"))
                    .andExpect(status().isOk());
            // y ya sin grupo no tiene a quién enviar
            mvc.perform(get(base + "/destinos").header(HttpHeaders.AUTHORIZATION, ta)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(envioJson(empresaB, bodegaA, productoA, "1"))).andExpect(status().isNotFound());
        } finally {
            jdbc.update("DELETE FROM movimiento_inventario WHERE referencia_tipo = 'TRASLADO_GRUPO'");
            jdbc.update("DELETE FROM traslado_grupo_linea");
            jdbc.update("DELETE FROM traslado_grupo");
            jdbc.update("DELETE FROM consecutivo WHERE prefijo = 'TG'");
            jdbc.update("DELETE FROM auditoria WHERE entidad = 'TRASLADO_GRUPO'");
            jdbc.update("DELETE FROM notificacion WHERE evento = 'TRASLADO_GRUPO_ENVIADO'");
            jdbc.update("UPDATE producto SET codigo = 'P-001', codigo_barras = NULL WHERE id IN (?, ?)", productoA, productoB);
            jdbc.update("UPDATE producto SET costo_promedio = ?, costo_referencia = ? WHERE id = ?", costosPrevios.get("cpa"),
                    costosPrevios.get("cra"), productoA);
            jdbc.update("UPDATE producto SET costo_promedio = ?, costo_referencia = ? WHERE id = ?", costosPrevios.get("cpb"),
                    costosPrevios.get("crb"), productoB);
            jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id IN (?, ?)", productoA, productoB);
            for (var fila : stockPrevio) {
                jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES "
                        + "((SELECT empresa_id FROM producto WHERE id = ?), ?, ?, ?)", fila.get("producto_id"),
                        fila.get("producto_id"), fila.get("bodega_id"), fila.get("cantidad"));
            }
            for (Long e : new Long[] { empresaA, empresaB, empresaC }) {
                if (e != null) {
                    jdbc.update("UPDATE empresa SET grupo_id = NULL WHERE id = ?", e);
                }
            }
            jdbc.update("DELETE FROM grupo_empresa WHERE nombre IN ('Grupo Traslados Uno', 'Grupo Traslados Dos')");
            jdbc.update("DELETE FROM auditoria_plataforma WHERE accion LIKE 'GRUPO_%'");
            if (empresaC != null) {
                borrarEmpresaDePrueba(empresaC);
            }
            borrarDuenoDePrueba(dueno);
        }
    }

    // ------------------------------------------------------------------ meta de ventas (spec 040)

    /** PNG real de 1x1 px para probar el logo. */
    private static final byte[] PNG_PEQUENO = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    @Autowired private com.proyecto.supply_core.empresa.service.LogoEmpresaService logoEmpresa;

    @Test
    void elLogoYElPerfilSonDeCadaEmpresa() throws Exception {
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String adminB = token(empresaB, usuarioB, "ADMIN_SISTEMA");
        try {
            mvc.perform(multipart("/api/empresa/logo").file(new org.springframework.mock.web.MockMultipartFile("archivo", "logo.png", "image/png",
                            PNG_PEQUENO)).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isNoContent());
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombreComercial\":\"Empresa Demo\",\"monedaBase\":\"COP\","
                                    + "\"telefonoPrincipal\":\"601 555 0101\",\"pieFactura\":\"Pie secreto de A\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.tieneLogo").value(true))
                    .andExpect(jsonPath("$.pieFactura").value("Pie secreto de A"))
                    .andExpect(jsonPath("$.logoClave").doesNotExist());
            // A lee su logo; el contenido es el que subió y no se sirve como HTML
            byte[] leido = mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .string("Content-Type", "image/png"))
                    .andReturn().getResponse().getContentAsByteArray();
            assertEquals(PNG_PEQUENO.length, leido.length);
            // B no tiene logo: 404, nunca los bytes de A; su perfil no trae lo de A
            mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.tieneLogo").value(false))
                    .andExpect(jsonPath("$.pieFactura").doesNotExist())
                    .andExpect(jsonPath("$.telefonoPrincipal").doesNotExist());
            // el logo que va en el tiquete también sale de la empresa de la sesión
            assertNull(EmpresaContexto.como(empresaB, () -> logoEmpresa.logoDataUrl()));
            assertNotNull(EmpresaContexto.como(empresaA, () -> logoEmpresa.logoDataUrl()));
            // quitar el de B no toca el de A
            mvc.perform(delete("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminB))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminA)).andExpect(status().isOk());
            // un archivo que no es PNG ni JPEG no entra, aunque se llame .png
            mvc.perform(multipart("/api/empresa/logo").file(new org.springframework.mock.web.MockMultipartFile("archivo", "logo.png", "image/png",
                            "%PDF-1.7 falso".getBytes())).header(HttpHeaders.AUTHORIZATION, adminA))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("LOGO_FORMATO"));
            // los permisos: un cajero no sube logo
            mvc.perform(multipart("/api/empresa/logo").file(new org.springframework.mock.web.MockMultipartFile("archivo", "logo.png", "image/png",
                            PNG_PEQUENO)).header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO")))
                    .andExpect(status().isForbidden());
        } finally {
            mvc.perform(delete("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, adminA));
            jdbc.update("UPDATE empresa SET logo_clave = NULL, logo_mime = NULL, telefono_principal = NULL, "
                    + "pie_factura = NULL WHERE id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void laMetaDeVentasDiariaEsDeCadaEmpresaYSePuedeQuitar() throws Exception {
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");

        String base = "{\"nombreComercial\":\"Empresa Demo\",\"monedaBase\":\"COP\"";
        try {
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(MediaType.APPLICATION_JSON).content(base + ",\"metaVentasDia\":500000}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.metaVentasDia").value(500000.0));
            assertEquals(0, new java.math.BigDecimal("500000").compareTo(jdbc.queryForObject(
                    "SELECT meta_ventas_dia FROM empresa WHERE id = ?", java.math.BigDecimal.class, empresaA)));
            assertNull(jdbc.queryForObject("SELECT meta_ventas_dia FROM empresa WHERE id = ?",
                    java.math.BigDecimal.class, empresaB));
            mvc.perform(get("/api/empresa").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.metaVentasDia").doesNotExist());
            // sin el campo no cambia; negativa se rechaza; 0 la quita
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(MediaType.APPLICATION_JSON).content(base + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.metaVentasDia").value(500000.0));
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(MediaType.APPLICATION_JSON).content(base + ",\"metaVentasDia\":-1}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(MediaType.APPLICATION_JSON).content(base + ",\"metaVentasDia\":0}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.metaVentasDia").doesNotExist());
        } finally {
            jdbc.update("UPDATE empresa SET meta_ventas_dia = NULL WHERE id IN (?, ?)", empresaA, empresaB);
        }
    }

    // ------------------------------------------------------------------ eliminar sin perder historial (spec 046)

    @Autowired private com.proyecto.supply_core.common.service.DocumentosAbiertosService documentosAbiertos;

    /** Crea un producto vigente de la empresa con ese código (sin stock ni documentos). */
    private Long productoNuevo(Long empresa, Long categoria, String codigo) {
        return EmpresaContexto.como(empresa, () -> {
            Producto p = new Producto();
            p.setCodigo(codigo);
            p.setNombre("Producto " + codigo);
            p.setCategoria(categorias.findById(categoria).orElseThrow());
            p.setUnidadMedida(unidades.findAll().get(0));
            return productos.save(p).getId();
        });
    }

    /** Crea un proveedor habilitado y vigente de la empresa con ese NIT. */
    private Long proveedorNuevo(Long empresa, String nit) {
        return EmpresaContexto.como(empresa, () -> {
            Proveedor p = new Proveedor();
            p.setRazonSocial("Proveedor " + nit);
            p.setNit(nit);
            p.setEstado(com.proyecto.supply_core.proveedor.enums.EstadoProveedor.HABILITADO);
            return proveedores.save(p).getId();
        });
    }

    /** Borra a mano una orden sembrada (apagando las llaves foráneas solo mientras tanto). */
    private void borrarOrdenSembrada(Long ordenId) {
        jdbc.update("SET FOREIGN_KEY_CHECKS=0");
        jdbc.update("DELETE FROM orden_compra_linea WHERE orden_compra_id = ?", ordenId);
        jdbc.update("DELETE FROM orden_compra WHERE id = ?", ordenId);
        jdbc.update("SET FOREIGN_KEY_CHECKS=1");
    }

    /** Spec 046: A no elimina ni restaura productos ni proveedores de B (404) y B queda intacto. */
    @Test
    void unaEmpresaNoEliminaNiRestauraProductosNiProveedoresDeLaOtra() throws Exception {
        Long prodB = productoNuevo(empresaB, categoriaB, "DEL-FUGA-B");
        Long provB = proveedorNuevo(empresaB, "811000001");
        Long prodBEliminado = productoNuevo(empresaB, categoriaB, "DEL-FUGA-B2");
        Long provBEliminado = proveedorNuevo(empresaB, "811000002");
        jdbc.update("UPDATE producto SET eliminado_en = NOW(), activo = 0 WHERE id = ?", prodBEliminado);
        jdbc.update("UPDATE proveedor SET eliminado_en = NOW() WHERE id = ?", provBEliminado);
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        try {
            mvc.perform(delete("/api/productos/" + prodB).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/productos/" + prodBEliminado + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            mvc.perform(delete("/api/proveedores/" + provB).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + provBEliminado + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isNotFound());
            assertNull(jdbc.queryForObject("SELECT eliminado_en FROM producto WHERE id = ?", java.sql.Timestamp.class, prodB));
            assertNull(jdbc.queryForObject("SELECT eliminado_en FROM proveedor WHERE id = ?", java.sql.Timestamp.class, provB));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE id = ? AND eliminado_en IS NOT NULL",
                    Integer.class, prodBEliminado));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM proveedor WHERE id = ? AND eliminado_en IS NOT NULL",
                    Integer.class, provBEliminado));
            // y el panel de eliminados de A no ve los de B
            mvc.perform(get("/api/productos?eliminados=true").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(0));
            mvc.perform(get("/api/proveedores?eliminados=true").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(0));
        } finally {
            jdbc.update("DELETE FROM producto WHERE codigo LIKE 'DEL-FUGA-%'");
            jdbc.update("DELETE FROM proveedor WHERE nit IN ('811000001', '811000002')");
        }
    }

    /**
     * Spec 046: la revisión de documentos abiertos corre sus consultas de verdad (una por tipo) y solo mira la empresa
     * de la sesión: lo de B no frena eliminar nada de A.
     */
    @Test
    void losDocumentosAbiertosSeBuscanSoloEnLaEmpresaDeLaSesion() {
        // la orden DESPACHADA de la siembra está por recibir
        assertTrue(EmpresaContexto.como(empresaA, () -> documentosAbiertos.deProductos(List.of(productoA)))
                .contains("Orden OC-FUGA-A"));
        assertTrue(EmpresaContexto.como(empresaA, () -> documentosAbiertos.deProveedor(proveedorA))
                .contains("Orden OC-FUGA-A"));
        // desde A no se ven los documentos de B, aunque se pregunte por sus ids
        assertTrue(EmpresaContexto.como(empresaA, () -> documentosAbiertos.deProductos(List.of(productoB))).isEmpty());
        assertTrue(EmpresaContexto.como(empresaA, () -> documentosAbiertos.deProveedor(proveedorB)).isEmpty());
    }

    /**
     * Spec 046: con un documento abierto no se elimina (409 con el consecutivo); ya cerrado se elimina, el historial
     * sigue mostrando el producto, el código queda libre y restaurar el viejo choca con el nuevo.
     */
    @Test
    void eliminarUnProductoConservaElHistorialYLiberaSuCodigo() throws Exception {
        Long prod = productoNuevo(empresaA, categoriaA, "DEL-HIST-1");
        Long[] orden = sembrarOrden(empresaA, proveedorA, bodegaA, prod, "OC-HIST-1");
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String json = MediaType.APPLICATION_JSON_VALUE;
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, prod);
        try {
            mvc.perform(delete("/api/productos/" + prod).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRODUCTO_CON_DOCUMENTOS_ABIERTOS"))
                    .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("OC-HIST-1")));
            assertNull(jdbc.queryForObject("SELECT eliminado_en FROM producto WHERE id = ?", java.sql.Timestamp.class, prod));

            jdbc.update("UPDATE orden_compra SET estado = 'CERRADA' WHERE id = ?", orden[0]);
            mvc.perform(delete("/api/productos/" + prod).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false))
                    .andExpect(jsonPath("$.eliminadoEn").exists()).andExpect(jsonPath("$.eliminadoPor").value("Admin a@x.com"));
            mvc.perform(delete("/api/productos/" + prod).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRODUCTO_YA_ELIMINADO"));
            mvc.perform(patch("/api/productos/" + prod + "/activar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRODUCTO_ELIMINADO"));

            // el historial lo sigue mostrando con su código y nombre
            mvc.perform(get("/api/ordenes/" + orden[0]).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.lineas[0].productoCodigo").value("DEL-HIST-1"))
                    .andExpect(jsonPath("$.lineas[0].productoNombre").value("Producto DEL-HIST-1"));
            // la fila sigue y deja libre su código; no sale en las listas normales sino en el panel de eliminados
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM producto WHERE id = ? AND codigo_vigente IS NULL",
                    Integer.class, prod));
            mvc.perform(get("/api/productos?texto=DEL-HIST-1").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(0));
            mvc.perform(get("/api/productos?texto=DEL-HIST-1&eliminados=true").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(1));

            // el mismo código se puede usar de nuevo; entonces el viejo no se restaura
            mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json)
                            .content("{\"codigo\":\"DEL-HIST-1\",\"nombre\":\"Nuevo\",\"categoriaId\":%d,\"unidadMedidaId\":%d,\"stockMinimo\":0}"
                                    .formatted(categoriaA, unidad)))
                    .andExpect(status().isCreated());
            mvc.perform(post("/api/productos/" + prod + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CODIGO_EN_USO"));
            // libre el código, restaura
            jdbc.update("DELETE FROM producto WHERE codigo = 'DEL-HIST-1' AND eliminado_en IS NULL");
            mvc.perform(post("/api/productos/" + prod + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(true))
                    .andExpect(jsonPath("$.eliminadoEn").doesNotExist());
        } finally {
            borrarOrdenSembrada(orden[0]);
            jdbc.update("DELETE FROM producto WHERE codigo = 'DEL-HIST-1'");
        }
    }

    /** Spec 046: con stock no se elimina un producto, y el mensaje pide ajustar el inventario. */
    @Test
    void unProductoConStockNoSeElimina() throws Exception {
        Long prod = productoNuevo(empresaA, categoriaA, "DEL-STOCK-1");
        jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, 5)",
                empresaA, prod, bodegaA);
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        try {
            mvc.perform(delete("/api/productos/" + prod).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRODUCTO_CON_STOCK"));
            assertNull(jdbc.queryForObject("SELECT eliminado_en FROM producto WHERE id = ?", java.sql.Timestamp.class, prod));
        } finally {
            jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id = ?", prod);
            jdbc.update("DELETE FROM producto WHERE id = ?", prod);
        }
    }

    /**
     * Spec 046: un proveedor con orden por recibir no se elimina; sin documentos abiertos sí, deja libre el NIT, su
     * historial sigue y restaurar choca si otro tomó el NIT.
     */
    @Test
    void eliminarUnProveedorConservaSuHistorialYLiberaSuNit() throws Exception {
        Long prov = proveedorNuevo(empresaA, "822000001");
        Long[] orden = sembrarOrden(empresaA, prov, bodegaA, productoA, "OC-HIST-P");
        String comprasA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String json = MediaType.APPLICATION_JSON_VALUE;
        try {
            mvc.perform(delete("/api/proveedores/" + prov).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PROVEEDOR_CON_DOCUMENTOS_ABIERTOS"))
                    .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("OC-HIST-P")));

            jdbc.update("UPDATE orden_compra SET estado = 'CERRADA' WHERE id = ?", orden[0]);
            mvc.perform(delete("/api/proveedores/" + prov).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.eliminadoEn").exists())
                    .andExpect(jsonPath("$.estado").value("HABILITADO"));
            mvc.perform(delete("/api/proveedores/" + prov).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PROVEEDOR_YA_ELIMINADO"));

            // el historial lo sigue mostrando
            mvc.perform(get("/api/ordenes/" + orden[0]).header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.proveedorRazonSocial").value("Proveedor 822000001"));
            // fuera de la lista normal y en la de eliminados
            mvc.perform(get("/api/proveedores?texto=822000001").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(0));
            mvc.perform(get("/api/proveedores?texto=822000001&eliminados=true").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(1));
            // el NIT queda libre y el viejo no se restaura mientras el nuevo exista
            mvc.perform(post("/api/proveedores").header(HttpHeaders.AUTHORIZATION, comprasA).contentType(json)
                            .content("{\"razonSocial\":\"Nuevo con el mismo NIT\",\"nit\":\"822000001\"}"))
                    .andExpect(status().isCreated());
            mvc.perform(post("/api/proveedores/" + prov + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("NIT_EN_USO"));
            jdbc.update("DELETE FROM proveedor WHERE nit = '822000001' AND eliminado_en IS NULL");
            mvc.perform(post("/api/proveedores/" + prov + "/restaurar").header(HttpHeaders.AUTHORIZATION, comprasA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.eliminadoEn").doesNotExist());
        } finally {
            borrarOrdenSembrada(orden[0]);
            jdbc.update("DELETE FROM proveedor WHERE nit = '822000001'");
        }
    }

    /** Spec 046: un proveedor eliminado no opera y no se ofrece para elegir ni invitar. */
    @Test
    void unProveedorEliminadoNoOperaNiSeOfrece() {
        Long prov = proveedorNuevo(empresaA, "833000001");
        try {
            jdbc.update("UPDATE proveedor SET eliminado_en = NOW() WHERE id = ?", prov);
            assertFalse(EmpresaContexto.como(empresaA, () -> proveedores.findById(prov)).orElseThrow().puedeOperar());
            assertTrue(EmpresaContexto.como(empresaA, () -> proveedores
                    .findByEstadoOrderByRazonSocialAsc(com.proyecto.supply_core.proveedor.enums.EstadoProveedor.HABILITADO))
                    .stream().noneMatch(p -> p.getId().equals(prov)));
            assertTrue(EmpresaContexto.como(empresaA, () -> proveedores.findHabilitadosPorCategoria(categoriaA))
                    .stream().noneMatch(p -> p.getId().equals(prov)));
            assertFalse(EmpresaContexto.como(empresaA, () -> proveedores.existsByNitIgnoreCase("833000001")));
        } finally {
            jdbc.update("DELETE FROM proveedor WHERE id = ?", prov);
        }
    }

    // ------------------------------------------------------------------ indicadores y entregas atrasadas (spec 057)

    @Autowired private com.proyecto.supply_core.recepcion.service.EntregasAtrasadasService entregasAtrasadas;

    @Test
    void lasEntregasAtrasadasSonDeCadaEmpresaYSeAvisanUnaSolaVez() {
        Long[] o = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-ATRASO-A");
        jdbc.update("UPDATE orden_compra SET fecha_entrega_esperada = CURRENT_DATE - INTERVAL 5 DAY, usuario_id = ? "
                + "WHERE id = ?", usuarioA, o[0]);
        java.time.LocalDate hoy = java.time.LocalDate.now();
        try {
            assertTrue(EmpresaContexto.como(empresaA, () -> entregasAtrasadas.listar(hoy)).stream()
                    .anyMatch(e -> e.ordenId().equals(o[0]) && e.diasAtraso() == 5));
            assertTrue(EmpresaContexto.como(empresaB, () -> entregasAtrasadas.listar(hoy)).stream()
                    .noneMatch(e -> e.ordenId().equals(o[0])));

            assertEquals(0, EmpresaContexto.como(empresaB, () -> entregasAtrasadas.avisar(hoy)));
            assertEquals(1, EmpresaContexto.como(empresaA, () -> entregasAtrasadas.avisar(hoy)));
            assertEquals(0, EmpresaContexto.como(empresaA, () -> entregasAtrasadas.avisar(hoy)), "una sola vez");
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM aviso_proveedor WHERE empresa_id = ? "
                    + "AND evento = 'ENTREGA_ATRASADA' AND orden_id = ?", Integer.class, empresaA, o[0]));

            // si la orden cambia de fecha y vuelve a atrasarse, se avisa otra vez
            jdbc.update("UPDATE orden_compra SET fecha_entrega_esperada = CURRENT_DATE - INTERVAL 1 DAY WHERE id = ?", o[0]);
            assertEquals(1, EmpresaContexto.como(empresaA, () -> entregasAtrasadas.avisar(hoy)));
        } finally {
            jdbc.update("DELETE FROM aviso_proveedor WHERE orden_id = ?", o[0]);
            jdbc.update("DELETE FROM notificacion WHERE empresa_id = ? AND evento = 'ENTREGA_ATRASADA'", empresaA);
            jdbc.update("DELETE FROM orden_compra_linea WHERE orden_compra_id = ?", o[0]);
            jdbc.update("DELETE FROM orden_compra WHERE id = ?", o[0]);
        }
    }

    @Test
    void lasMetasDeComprasSonDeCadaEmpresa() throws Exception {
        String compraA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String compraB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        try {
            mvc.perform(put("/api/reportes/indicadores-compras/metas/OTIF").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"valorMeta\":95}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.propia").value(true));
            mvc.perform(get("/api/reportes/indicadores-compras/metas").header(HttpHeaders.AUTHORIZATION, compraB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].indicador").value("OTIF"))
                    .andExpect(jsonPath("$[0].propia").value(false))
                    .andExpect(jsonPath("$[0].valorMeta").value(90));
            mvc.perform(get("/api/reportes/indicadores-compras?mes=2026-11").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.indicadores[0].meta").value(95));
            mvc.perform(put("/api/reportes/indicadores-compras/metas/OTIF").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"valorMeta\":120}"))
                    .andExpect(status().is4xxClientError());
            mvc.perform(get("/api/reportes/indicadores-compras/metas")
                    .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ALMACENISTA")))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM meta_compras WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void losIndicadoresDeComprasSalenDeLosDatosDeLaEmpresa() throws Exception {
        // Octubre de 2026 en la empresa A: una orden recibida completa un día antes de lo esperado, facturada el 5 y
        // pagada el 20 (15 días). La empresa B no tiene nada ese mes.
        Long[] o = sembrarOrden(empresaA, proveedorA, bodegaA, productoA, "OC-IND-A");
        String compraA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        try {
            jdbc.update("UPDATE orden_compra SET estado = 'RECIBIDA_TOTAL', fecha_entrega_esperada = '2026-10-10', "
                    + "creado_en = '2026-10-01 09:00:00' WHERE id = ?", o[0]);
            jdbc.update("INSERT INTO recepcion (empresa_id, orden_compra_id, usuario_id, bodega_id, recibido_en) "
                    + "VALUES (?, ?, ?, ?, '2026-10-09 10:00:00')", empresaA, o[0], usuarioA, bodegaA);
            Long recepcion = jdbc.queryForObject("SELECT MAX(id) FROM recepcion WHERE orden_compra_id = ?", Long.class, o[0]);
            jdbc.update("INSERT INTO recepcion_linea (recepcion_id, orden_compra_linea_id, cantidad_recibida, "
                    + "cantidad_aceptada) VALUES (?, ?, 10, 10)", recepcion, o[1]);
            jdbc.update("INSERT INTO factura_proveedor (empresa_id, orden_compra_id, proveedor_id, usuario_id, numero, "
                    + "fecha_factura, subtotal, impuestos, total, esperado_subtotal, esperado_impuestos, esperado_total, "
                    + "diferencia, estado) VALUES (?, ?, ?, ?, 'FE-IND-1', '2026-10-05', 1000, 0, 1000, 1000, 0, 1000, 0, "
                    + "'CUADRADA')", empresaA, o[0], proveedorA, usuarioA);
            jdbc.update("INSERT INTO pago (empresa_id, orden_compra_id, tipo, usuario_id, metodo, valor, fecha_pago, "
                    + "estado) VALUES (?, ?, 'PAGO_FINAL', ?, 'TRANSFERENCIA', 1000, '2026-10-20', 'REGISTRADO')",
                    empresaA, o[0], usuarioA);

            mvc.perform(get("/api/reportes/indicadores-compras?mes=2026-10").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.indicadores[0].indicador").value("OTIF"))
                    .andExpect(jsonPath("$.indicadores[0].valor").value(100.00))
                    .andExpect(jsonPath("$.indicadores[0].casos").value(1))
                    .andExpect(jsonPath("$.indicadores[0].semaforo").value("VERDE"))
                    .andExpect(jsonPath("$.indicadores[3].indicador").value("COMPRAS_CONTRATO"))
                    .andExpect(jsonPath("$.indicadores[3].valor").value(0.00))
                    .andExpect(jsonPath("$.indicadores[4].indicador").value("DIAS_PAGO"))
                    .andExpect(jsonPath("$.indicadores[4].valor").value(15.00));
            mvc.perform(get("/api/reportes/indicadores-compras/OTIF/detalle?mes=2026-10&sedeId=999999")
                    .header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get("/api/reportes/indicadores-compras?mes=2026-10")
                    .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.indicadores[0].valor").doesNotExist())
                    .andExpect(jsonPath("$.indicadores[4].casos").value(0));
            mvc.perform(get("/api/pagos/calendario").header(HttpHeaders.AUTHORIZATION,
                    token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk());
        } finally {
            jdbc.update("DELETE FROM pago WHERE orden_compra_id = ?", o[0]);
            jdbc.update("DELETE FROM factura_proveedor WHERE orden_compra_id = ?", o[0]);
            jdbc.update("DELETE FROM recepcion_linea WHERE orden_compra_linea_id = ?", o[1]);
            jdbc.update("DELETE FROM recepcion WHERE orden_compra_id = ?", o[0]);
            jdbc.update("DELETE FROM orden_compra_linea WHERE orden_compra_id = ?", o[0]);
            jdbc.update("DELETE FROM orden_compra WHERE id = ?", o[0]);
        }
    }

    // ------------------------------------------------------------------ clasificación de productos (spec 058)

    @Autowired private com.proyecto.supply_core.compra.clasificacion.service.ClasificacionJob clasificacionJob;

    /** Inserta una salida de venta de un producto, hace 10 días y a $ 100 la unidad. */
    private void salidaSembrada(Long empresa, Long producto, Long bodega, Long usuario, String cantidad) {
        jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                + "cantidad, stock_resultante, costo_unitario, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_VENTA', ?, 0, 100, "
                + "NOW() - INTERVAL 10 DAY)", empresa, producto, bodega, usuario, new java.math.BigDecimal(cantidad));
    }

    /**
     * Spec 058: dos empresas con la misma categoría, productos y orden de gasto muy distinto. Cada una recalcula y ve
     * solo lo suyo: gasto, proveedores activos, cumplimiento y salidas no se mezclan; los productos de la otra son 404;
     * los umbrales y la tarea programada tampoco cruzan.
     */
    @Test
    void laClasificacionDeProductosNoSeCruzaEntreEmpresas() throws Exception {
        Long prodA = productoNuevo(empresaA, categoriaA, "CLF-A");
        Long prodB = productoNuevo(empresaB, categoriaB, "CLF-B");
        Long provA = proveedorNuevo(empresaA, "812000001");
        Long provB1 = proveedorNuevo(empresaB, "812000002");
        Long provB2 = proveedorNuevo(empresaB, "812000003");
        jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id IN (?, ?, ?)", provA, provB1, provB2);
        jdbc.update("INSERT INTO proveedor_categoria (proveedor_id, categoria_producto_id) VALUES (?, ?)", provA, categoriaA);
        jdbc.update("INSERT INTO proveedor_categoria (proveedor_id, categoria_producto_id) VALUES (?, ?)", provB1, categoriaB);
        jdbc.update("INSERT INTO proveedor_categoria (proveedor_id, categoria_producto_id) VALUES (?, ?)", provB2, categoriaB);
        Long[] oa = sembrarOrden(empresaA, provA, bodegaA, prodA, "OC-CLF-A");
        Long[] ob = sembrarOrden(empresaB, provB1, bodegaB, prodB, "OC-CLF-B");
        jdbc.update("UPDATE orden_compra_linea SET subtotal = 999999 WHERE id = ?", ob[1]);
        jdbc.update("INSERT INTO evaluacion_proveedor (empresa_id, proveedor_id, orden_compra_id, puntualidad, "
                + "cumplimiento_cantidad, incidencias) VALUES (?, ?, ?, 100, 100, 100)", empresaA, provA, oa[0]);
        jdbc.update("INSERT INTO evaluacion_proveedor (empresa_id, proveedor_id, orden_compra_id, puntualidad, "
                + "cumplimiento_cantidad, incidencias) VALUES (?, ?, ?, 0, 0, 0)", empresaB, provB1, ob[0]);
        salidaSembrada(empresaA, prodA, bodegaA, usuarioA, "3");
        salidaSembrada(empresaB, prodB, bodegaB, usuarioB, "500");
        String compraA = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String compraB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        String base = "/api/compras/clasificacion";
        try {
            mvc.perform(post(base + "/recalcular").header(HttpHeaders.AUTHORIZATION, compraA)).andExpect(status().isOk());
            mvc.perform(post(base + "/recalcular").header(HttpHeaders.AUTHORIZATION, compraB)).andExpect(status().isOk());

            // (1) ninguna fila apunta a un producto de otra empresa
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto c JOIN producto p "
                    + "ON p.id = c.producto_id WHERE c.empresa_id <> p.empresa_id", Integer.class));

            // (2) gasto, proveedores activos, cumplimiento y salidas de A no suman nada de B
            java.util.Map<String, Object> filaA = jdbc.queryForMap("SELECT * FROM clasificacion_producto "
                    + "WHERE empresa_id = ? AND producto_id = ? AND vigente = 1", empresaA, prodA);
            java.util.Map<String, Object> filaB = jdbc.queryForMap("SELECT * FROM clasificacion_producto "
                    + "WHERE empresa_id = ? AND producto_id = ? AND vigente = 1", empresaB, prodB);
            assertEquals(new java.math.BigDecimal("1000.00"), filaA.get("gasto_12m"));
            assertEquals(new java.math.BigDecimal("999999.00"), filaB.get("gasto_12m"));
            int activosA = jdbc.queryForObject("SELECT COUNT(DISTINCT p.id) FROM proveedor_categoria pc "
                    + "JOIN proveedor p ON p.id = pc.proveedor_id WHERE p.empresa_id = ? AND pc.categoria_producto_id = ? "
                    + "AND p.estado = 'HABILITADO' AND p.eliminado_en IS NULL", Integer.class, empresaA, categoriaA);
            int activosPorNombre = jdbc.queryForObject("SELECT COUNT(DISTINCT p.id) FROM proveedor_categoria pc "
                    + "JOIN categoria_producto c ON c.id = pc.categoria_producto_id JOIN proveedor p ON p.id = pc.proveedor_id "
                    + "WHERE c.nombre = 'Eléctricos' AND p.estado = 'HABILITADO' AND p.eliminado_en IS NULL", Integer.class);
            assertEquals(activosA, filaA.get("proveedores_activos"));
            assertEquals(2, filaB.get("proveedores_activos"));
            assertTrue(activosPorNombre > activosA, "la prueba necesita proveedores de B en la misma categoría");
            assertEquals(new java.math.BigDecimal("100.00"), filaA.get("cumplimiento"));
            assertEquals(new java.math.BigDecimal("0.00"), filaB.get("cumplimiento"));
            assertEquals(new java.math.BigDecimal("300.00"), filaA.get("valor_salidas_12m"));
            assertEquals(new java.math.BigDecimal("50000.00"), filaB.get("valor_salidas_12m"));

            // (3) A no ve ni corrige ni quita la corrección de un producto de B
            mvc.perform(get(base + "/productos/" + prodB).header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isNotFound());
            mvc.perform(put(base + "/productos/" + prodB + "/correccion").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"cuadrante\":\"ESTRATEGICO\",\"justificacion\":\"Intento de cruzar empresas\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(delete(base + "/productos/" + prodB + "/correccion").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isNotFound());
            assertNull(jdbc.queryForObject("SELECT cuadrante_manual FROM clasificacion_producto WHERE empresa_id = ? "
                    + "AND producto_id = ? AND vigente = 1", String.class, empresaB, prodB));
            // y lo suyo sí se corrige y se quita
            mvc.perform(put(base + "/productos/" + prodA + "/correccion").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"cuadrante\":\"ESTRATEGICO\",\"justificacion\":\"Es lo que más rota en la obra\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cuadrante").value("ESTRATEGICO"));
            mvc.perform(post(base + "/recalcular").header(HttpHeaders.AUTHORIZATION, compraA)).andExpect(status().isOk());
            mvc.perform(get(base + "/productos/" + prodA).header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.fila.cuadranteManual").value("ESTRATEGICO"))
                    .andExpect(jsonPath("$.justificacionManual").value("Es lo que más rota en la obra"));
            mvc.perform(delete(base + "/productos/" + prodA + "/correccion").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk());
            mvc.perform(delete(base + "/productos/" + prodA + "/correccion").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_CORRECCION"));

            // (4) las etiquetas de ids de B salen vacías para A
            mvc.perform(get(base + "/etiquetas?productoIds=" + prodB).header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get(base + "/etiquetas?productoIds=" + prodB + "," + prodA)
                    .header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].productoId").value(prodA));

            // (5) la matriz, la lista y los proveedores en riesgo de A no muestran nada de B
            int unidadesA = jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? "
                    + "AND vigente = 1 AND tipo_unidad <> 'VARIANTE'", Integer.class, empresaA);
            mvc.perform(get(base + "/matriz").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.unidades").value(unidadesA));
            mvc.perform(get(base + "/productos?q=CLF-B").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get(base + "/productos?q=CLF-A").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1));
            mvc.perform(get(base + "/productos?q=CLF-A").header(HttpHeaders.AUTHORIZATION, compraB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
            mvc.perform(get(base + "/proveedores-riesgo").header(HttpHeaders.AUTHORIZATION, compraA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.proveedorId==" + provB1 + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.proveedorId==" + proveedorB + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.proveedorId==" + provA + ")]").isNotEmpty());
            mvc.perform(get(base + "/proveedores-riesgo").header(HttpHeaders.AUTHORIZATION, compraB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.proveedorId==" + provA + ")]").isEmpty());

            // (6) los umbrales de A no cambian los de B
            mvc.perform(put(base + "/umbrales").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"impacto\":90,\"riesgo\":40,\"xyzX\":0.4,\"xyzZ\":1.5,\"minEstrategico\":3,"
                            + "\"minApalancado\":4,\"minCuelloBotella\":3,\"minRutinario\":2}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.impacto").value(90.0));
            mvc.perform(get(base + "/umbrales").header(HttpHeaders.AUTHORIZATION, compraB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.impacto").value(80.0))
                    .andExpect(jsonPath("$.riesgo").value(50.0)).andExpect(jsonPath("$.minApalancado").value(3));
            mvc.perform(put(base + "/umbrales").header(HttpHeaders.AUTHORIZATION, compraA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"impacto\":80,\"riesgo\":50,\"xyzX\":1,\"xyzZ\":0.5,\"minEstrategico\":2,"
                            + "\"minApalancado\":3,\"minCuelloBotella\":2,\"minRutinario\":1}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("UMBRAL_INVALIDO"));

            // (7) la tarea programada recalcula las dos empresas, cada una con sus filas, una sola vigente por producto
            clasificacionJob.recalcular();
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto c JOIN producto p "
                    + "ON p.id = c.producto_id WHERE c.empresa_id <> p.empresa_id", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? "
                    + "AND producto_id = ? AND vigente = 1", Integer.class, empresaA, prodA));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? "
                    + "AND producto_id = ? AND vigente = 1", Integer.class, empresaB, prodB));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? "
                    + "AND producto_id = ?", Integer.class, empresaA, prodB));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT empresa_id, producto_id "
                    + "FROM clasificacion_producto WHERE vigente = 1 GROUP BY empresa_id, producto_id HAVING COUNT(*) > 1) x",
                    Integer.class));
        } finally {
            jdbc.update("DELETE FROM clasificacion_producto WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM auditoria WHERE accion LIKE 'CLASIFICACION_%' AND empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM notificacion WHERE evento = 'FUENTE_UNICA' AND empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM evaluacion_proveedor WHERE orden_compra_id IN (?, ?)", oa[0], ob[0]);
            jdbc.update("DELETE FROM movimiento_inventario WHERE producto_id IN (?, ?)", prodA, prodB);
            jdbc.update("DELETE FROM proveedor_categoria WHERE proveedor_id IN (?, ?, ?)", provA, provB1, provB2);
            borrarOrdenSembrada(oa[0]);
            borrarOrdenSembrada(ob[0]);
            jdbc.update("DELETE FROM producto WHERE id IN (?, ?)", prodA, prodB);
            jdbc.update("DELETE FROM proveedor WHERE id IN (?, ?, ?)", provA, provB1, provB2);
            jdbc.update("UPDATE empresa SET kraljic_umbral_impacto = 80, kraljic_umbral_riesgo = 50, xyz_umbral_x = 0.5, "
                    + "xyz_umbral_z = 1, min_prov_estrategico = 2, min_prov_apalancado = 3, min_prov_cuello_botella = 2, "
                    + "min_prov_rutinario = 1 WHERE id IN (?, ?)", empresaA, empresaB);
        }
    }

    // ------------------------------------------------------------------ cronograma de compras (spec 058-B)

    /**
     * Spec 058-B: B tiene un producto con salidas bajo su mínimo y un contrato activo que vence en 20 días; el
     * cronograma de A no trae ni el producto ni el contrato, y el de B sí (prueba de que el caso no está vacío). Sin
     * REABASTECIMIENTO_VER es 403. (La oferta de contrato de una solicitud de B desde A ya la cubre
     * {@code laOrdenDirectaDeContratoUsaLaBaseRealRespetaElTopeYNoCruzaEmpresas}: 404.)
     */
    @Test
    void elCronogramaDeComprasNoSeCruzaEntreEmpresas() throws Exception {
        String estadoB = jdbc.queryForObject("SELECT estado FROM proveedor WHERE id = ?", String.class, proveedorB);
        String json = MediaType.APPLICATION_JSON_VALUE;
        String compradorA = token(empresaA, usuarioA, "COMPRADOR");
        String compradorB = token(empresaB, usuarioB, "COMPRADOR");
        String adminComprasB = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        try {
            jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id = ?", proveedorB);
            jdbc.update("UPDATE producto SET stock_minimo = 100 WHERE id = ?", productoB);
            jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                    + "cantidad, stock_resultante, creado_en) VALUES (?, ?, ?, ?, 'SALIDA_CONSUMO', 900, 0, NOW())",
                    empresaB, productoB, bodegaB, usuarioB);
            mvc.perform(post("/api/contratos").header(HttpHeaders.AUTHORIZATION, adminComprasB).contentType(json)
                            .content(contratoJson(proveedorB, "CT-CRONO", productoB, "800", null, hoy, hoy.plusDays(20))))
                    .andExpect(status().isCreated());

            // B sí los ve: el producto bajo su mínimo y el contrato que vence (el caso no está vacío)
            mvc.perform(get("/api/reabastecimiento/cronograma?meses=6").header(HttpHeaders.AUTHORIZATION, compradorB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meses.length()").value(6))
                    .andExpect(jsonPath("$.meses[*].compras[?(@.productoId==" + productoB + ")]").isNotEmpty())
                    .andExpect(jsonPath("$.meses[*].contratos[?(@.numero=='CT-CRONO')]").isNotEmpty());
            // A no ve nada de B
            mvc.perform(get("/api/reabastecimiento/cronograma?meses=6").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meses.length()").value(6))
                    .andExpect(jsonPath("$.meses[*].compras[?(@.productoId==" + productoB + ")]").isEmpty())
                    .andExpect(jsonPath("$.meses[*].contratos[?(@.numero=='CT-CRONO')]").isEmpty());
            // sin REABASTECIMIENTO_VER no entra, y los meses fuera de 1 a 6 se rechazan
            mvc.perform(get("/api/reabastecimiento/cronograma").header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA, "CAJERO")))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/reabastecimiento/cronograma?meses=7").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("MESES_INVALIDO"));
        } finally {
            jdbc.update("DELETE FROM contrato_precio WHERE contrato_id IN (SELECT id FROM contrato_proveedor "
                    + "WHERE numero = 'CT-CRONO')");
            jdbc.update("DELETE FROM contrato_proveedor WHERE numero = 'CT-CRONO'");
            jdbc.update("DELETE FROM movimiento_inventario WHERE empresa_id = ? AND cantidad = 900", empresaB);
            jdbc.update("UPDATE producto SET stock_minimo = 0 WHERE id = ?", productoB);
            jdbc.update("UPDATE proveedor SET estado = ? WHERE id = ?", estadoB, proveedorB);
        }
    }

    // ------------------------------------------------------------------ vencimiento de la suscripción (spec 061)

    @Autowired private com.proyecto.supply_core.plataforma.service.VencimientoSuscripcionPaso vencimientoPaso;

    @Test
    void elVencimientoDelDuenoEsDeSuEmpresa() throws Exception {
        java.time.LocalDate hoy = java.time.LocalDate.now();
        jdbc.update("UPDATE suscripcion SET vence_en = ? WHERE empresa_id = ?", hoy.plusDays(2), empresaA);
        jdbc.update("UPDATE suscripcion SET vence_en = ? WHERE empresa_id = ?", hoy.plusDays(60), empresaB);
        Long[] vinculoA = vincularComoDueno("vencimientoA", empresaA, usuarioA);
        Long[] vinculoB = vincularComoDueno("vencimientoB", empresaB, usuarioB);
        try {
            // el Dueño de A ve la fecha de A
            mvc.perform(get("/api/empresa/modulos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vencimiento.venceEn").value(hoy.plusDays(2).toString()))
                    .andExpect(jsonPath("$.vencimiento.situacion").value("POR_VENCER"))
                    .andExpect(jsonPath("$.vencimiento.diasParaVencer").value(2));
            // el Dueño de B, al día, no ve nada (ni la fecha de A)
            mvc.perform(get("/api/empresa/modulos").header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_SISTEMA")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vencimiento").doesNotExist());
            // un cajero de A, aunque su empresa esté por vencer, no ve la franja
            mvc.perform(get("/api/empresa/modulos").header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "CAJERO")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vencimiento").doesNotExist());
        } finally {
            desvincularDueno(vinculoA);
            desvincularDueno(vinculoB);
            jdbc.update("UPDATE suscripcion SET vence_en = NULL WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void unTokenDeEmpresaNoEntraALosPagosDeLaConsola() throws Exception {
        String dueno = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        String pago = "{\"empresaId\":" + empresaA + ",\"valor\":100000,\"metodo\":\"EFECTIVO\",\"estado\":\"PENDIENTE\","
                + "\"meses\":1,\"fechaPago\":\"" + java.time.LocalDate.now() + "\"}";

        mvc.perform(get("/api/plataforma/pagos").header(HttpHeaders.AUTHORIZATION, dueno))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/plataforma/pagos").contentType(MediaType.APPLICATION_JSON).content(pago)
                        .header(HttpHeaders.AUTHORIZATION, dueno))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/plataforma/empresas/" + empresaA + "/suscripcion").header(HttpHeaders.AUTHORIZATION, dueno))
                .andExpect(status().is4xxClientError());
        mvc.perform(put("/api/plataforma/empresas/" + empresaA + "/vencimiento").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"venceEn\":\"" + java.time.LocalDate.now().plusDays(30) + "\",\"motivo\":\"x\"}")
                        .header(HttpHeaders.AUTHORIZATION, dueno))
                .andExpect(status().is4xxClientError());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pago_suscripcion WHERE empresa_id IN (?, ?)",
                Integer.class, empresaA, empresaB));
    }

    @Test
    void losAvisosDeVencimientoSoloLlegaALosDuenosDeSuEmpresa() {
        java.time.LocalDate hoy = java.time.LocalDate.now();
        jdbc.update("UPDATE suscripcion SET vence_en = ? WHERE empresa_id = ?", hoy.plusDays(2), empresaA);
        jdbc.update("UPDATE suscripcion SET vence_en = ? WHERE empresa_id = ?", hoy.plusDays(60), empresaB);
        try {
            var accion = EmpresaContexto.como(empresaA, () -> vencimientoPaso.revisar(empresaA, hoy));
            var deB = EmpresaContexto.como(empresaB, () -> vencimientoPaso.revisar(empresaB, hoy));

            assertEquals(com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion.AVISO_PREVIO, accion);
            assertEquals(com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion.NADA, deB);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE empresa_id = ? "
                    + "AND evento = 'SUSCRIPCION_POR_VENCER' AND usuario_id = ?", Integer.class, empresaA, usuarioA));
            // el segundo usuario de A no es Dueño (ADMIN_COMPRAS) y B no recibe nada
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE usuario_id = ? "
                    + "AND evento = 'SUSCRIPCION_POR_VENCER'", Integer.class, usuarioA2));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM notificacion WHERE empresa_id = ? "
                    + "AND evento LIKE 'SUSCRIPCION_%'", Integer.class, empresaB));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM aviso_suscripcion WHERE empresa_id = ?",
                    Integer.class, empresaB));
        } finally {
            jdbc.update("DELETE FROM notificacion WHERE evento LIKE 'SUSCRIPCION_%'");
            jdbc.update("DELETE FROM aviso_suscripcion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM auditoria_plataforma WHERE empresa_id IN (?, ?) AND accion = 'SUSCRIPCION_AVISO'",
                    empresaA, empresaB);
            jdbc.update("UPDATE suscripcion SET vence_en = NULL WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    // ------------------------------------------------------------------ bodegas con sus productos (spec 062-A)

    /** Crea un producto en la empresa con ese código. */
    private Long productoDeLote(Long empresa, Long categoria, String codigo) {
        return EmpresaContexto.como(empresa, () -> {
            Producto p = new Producto();
            p.setCodigo(codigo);
            p.setNombre("Producto " + codigo);
            p.setCategoria(categorias.findById(categoria).orElseThrow());
            p.setUnidadMedida(unidades.findAll().get(0));
            return productos.save(p).getId();
        });
    }

    private Long bodegaDeLote(Long empresa, String nombre) {
        return EmpresaContexto.como(empresa, () -> {
            Bodega b = new Bodega();
            b.setNombre(nombre);
            return bodegas.save(b).getId();
        });
    }

    private void ponerStock(Long empresa, Long producto, Long bodega, String cantidad) {
        jdbc.update("INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad) VALUES (?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE cantidad = ?", empresa, producto, bodega, cantidad, cantidad);
    }

    private void limpiarLote(List<Long> productosIds, List<Long> bodegasIds) {
        for (Long p : productosIds) {
            jdbc.update("DELETE FROM movimiento_inventario WHERE producto_id = ?", p);
            jdbc.update("DELETE FROM stock_producto_bodega WHERE producto_id = ?", p);
            jdbc.update("DELETE FROM producto WHERE id = ?", p);
        }
        for (Long b : bodegasIds) {
            jdbc.update("DELETE FROM bodega WHERE id = ?", b);
        }
        jdbc.update("DELETE FROM auditoria WHERE accion = 'INVENTARIO_LOTE'");
    }

    private static String loteJson(String tipo, Long origen, Long destino, String motivo, String lineas) {
        return "{\"tipo\":\"" + tipo + "\"" + (origen == null ? "" : ",\"bodegaOrigenId\":" + origen)
                + ",\"bodegaDestinoId\":" + destino + (motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"")
                + ",\"lineas\":[" + lineas + "]}";
    }

    @Test
    void elLoteEsTodoONadaYDejaSuKardex() throws Exception {
        Long p1 = productoDeLote(empresaA, categoriaA, "LOTE-1");
        Long p2 = productoDeLote(empresaA, categoriaA, "LOTE-2");
        Long destino = bodegaDeLote(empresaA, "Bodega lote destino");
        try {
            ponerStock(empresaA, p1, bodegaA, "10");
            ponerStock(empresaA, p2, bodegaA, "1");
            String ta = token(empresaA, usuarioA, "ALMACENISTA");
            String ct = MediaType.APPLICATION_JSON_VALUE;
            String lineas = "{\"productoId\":" + p1 + ",\"cantidad\":5},{\"productoId\":" + p2 + ",\"cantidad\":5}";

            // la segunda línea no alcanza: 409 y ni la primera queda aplicada
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(loteJson("TRASLADO", bodegaA, destino, null, lineas)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"))
                    .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("LOTE-2")));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE producto_id IN (?, ?)",
                    Integer.class, p1, p2));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(p1, bodegaA)));
            assertEquals(0, new java.math.BigDecimal("1").compareTo(existencia(p2, bodegaA)));
            assertEquals(0, java.math.BigDecimal.ZERO.compareTo(existencia(p1, destino)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE accion = 'INVENTARIO_LOTE'", Integer.class));

            // repetidos y tipo no permitido: 400 sin tocar nada
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(loteJson("TRASLADO", bodegaA, destino, null,
                                    "{\"productoId\":" + p1 + ",\"cantidad\":1},{\"productoId\":" + p1 + ",\"cantidad\":2}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("PRODUCTO_REPETIDO"));
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(loteJson("SALIDA_CONSUMO", bodegaA, destino, null,
                                    "{\"productoId\":" + p1 + ",\"cantidad\":1}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("TIPO_NO_PERMITIDO_EN_LOTE"));
            // quien no mueve inventario no puede
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION,
                            token(empresaA, usuarioA, "COMPRADOR")).contentType(ct)
                            .content(loteJson("TRASLADO", bodegaA, destino, null, "{\"productoId\":" + p1 + ",\"cantidad\":1}")))
                    .andExpect(status().isForbidden());

            // lote correcto: cada producto queda con su TRASLADO y los saldos de origen y destino
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                            .content(loteJson("TRASLADO", bodegaA, destino, null,
                                    "{\"productoId\":" + p1 + ",\"cantidad\":5},{\"productoId\":" + p2 + ",\"cantidad\":1}")))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.lineas").value(2));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE tipo = 'TRASLADO' "
                    + "AND referencia_tipo = 'LOTE' AND producto_id IN (?, ?) AND bodega_origen_id = ? AND bodega_destino_id = ?",
                    Integer.class, p1, p2, bodegaA, destino));
            assertEquals(0, new java.math.BigDecimal("5").compareTo(jdbc.queryForObject(
                    "SELECT stock_resultante FROM movimiento_inventario WHERE producto_id = ?", java.math.BigDecimal.class, p1)));
            assertEquals(0, new java.math.BigDecimal("5").compareTo(jdbc.queryForObject(
                    "SELECT stock_resultante_destino FROM movimiento_inventario WHERE producto_id = ?",
                    java.math.BigDecimal.class, p1)));
            assertEquals(0, new java.math.BigDecimal("5").compareTo(existencia(p1, destino)));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE accion = 'INVENTARIO_LOTE' AND empresa_id = ?",
                    Integer.class, empresaA));
        } finally {
            limpiarLote(List.of(p1, p2), List.of(destino));
        }
    }

    @Test
    void elLoteNoUsaBodegasNiProductosDeOtraEmpresa() throws Exception {
        Long p1 = productoDeLote(empresaA, categoriaA, "FUGA-LOTE-1");
        Long destinoA = bodegaDeLote(empresaA, "Bodega fuga destino A");
        Long pB = productoDeLote(empresaB, categoriaB, "FUGA-LOTE-B");
        try {
            ponerStock(empresaA, p1, bodegaA, "10");
            ponerStock(empresaB, pB, bodegaB, "10");
            String ta = token(empresaA, usuarioA, "ALMACENISTA");
            String ct = MediaType.APPLICATION_JSON_VALUE;
            String linea = "{\"productoId\":" + p1 + ",\"cantidad\":2}";

            // destino de B
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(loteJson("TRASLADO", bodegaA, bodegaB, null, linea))).andExpect(status().isNotFound());
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(loteJson("AJUSTE_POSITIVO", null, bodegaB, "Existencia inicial", linea)))
                    .andExpect(status().isNotFound());
            // origen de B
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(loteJson("TRASLADO", bodegaB, destinoA, null, linea))).andExpect(status().isNotFound());
            // producto de B
            mvc.perform(post("/api/inventario/movimientos/lote").header(HttpHeaders.AUTHORIZATION, ta).contentType(ct)
                    .content(loteJson("TRASLADO", bodegaA, destinoA, null, "{\"productoId\":" + pB + ",\"cantidad\":2}")))
                    .andExpect(status().isNotFound());

            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(pB, bodegaB)));
            assertEquals(0, new java.math.BigDecimal("10").compareTo(existencia(p1, bodegaA)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_inventario WHERE producto_id IN (?, ?)",
                    Integer.class, p1, pB));
        } finally {
            limpiarLote(List.of(p1, pB), List.of(destinoA));
        }
    }

    @Test
    void elConteoDeProductosPorBodegaEsDeSuEmpresa() throws Exception {
        Long p1 = productoDeLote(empresaA, categoriaA, "CONTEO-1");
        Long p2 = productoDeLote(empresaA, categoriaA, "CONTEO-2");
        Long p3 = productoDeLote(empresaA, categoriaA, "CONTEO-3");
        Long bodegaVacia = bodegaDeLote(empresaA, "Bodega conteo A");
        try {
            ponerStock(empresaA, p1, bodegaVacia, "4");
            ponerStock(empresaA, p2, bodegaVacia, "1");
            ponerStock(empresaA, p3, bodegaVacia, "0"); // sin existencia: no cuenta
            String ta = token(empresaA, usuarioA, "ALMACENISTA");
            String tb = token(empresaB, usuarioB, "ALMACENISTA");

            mvc.perform(get("/api/bodegas").header(HttpHeaders.AUTHORIZATION, ta)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + bodegaVacia + ")].productosConExistencia").value(2));
            mvc.perform(get("/api/bodegas").header(HttpHeaders.AUTHORIZATION, tb)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id==" + bodegaVacia + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.id==" + bodegaB + ")].productosConExistencia").value(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM stock_producto_bodega WHERE bodega_id = ? AND cantidad > 0", Integer.class, bodegaB)));
            mvc.perform(get("/api/bodegas/" + bodegaVacia).header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/bodegas/" + bodegaVacia).header(HttpHeaders.AUTHORIZATION, ta))
                    .andExpect(jsonPath("$.productosConExistencia").value(2));
        } finally {
            limpiarLote(List.of(p1, p2, p3), List.of(bodegaVacia));
        }
    }

    // ------------------------------------------------------------------ spec 059: proveedores por cuadrante

    /** Siembra los pesos iniciales (todos los cuadrantes) y el mínimo de una empresa insertada por SQL. */
    private void sembrarPesos059(Long empresa) {
        jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id = ?", empresa);
        for (String c : List.of("ESTRATEGICO", "APALANCADO", "CUELLO_BOTELLA", "RUTINARIO")) {
            jdbc.update("INSERT INTO pesos_calificacion_proveedor (empresa_id, cuadrante, puntualidad, cantidad, calidad, "
                    + "precio, respuesta, incidencias) VALUES (?, ?, 20, 20, 20, 20, 10, 10)", empresa, c);
        }
    }

    @Test
    void losPesosYElMinimoDeProveedoresSonDeCadaEmpresa() throws Exception {
        sembrarPesos059(empresaA);
        sembrarPesos059(empresaB);
        String ta = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String tb = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        BigDecimal minimoA = jdbc.queryForObject("SELECT puntaje_minimo_proveedor FROM empresa WHERE id = ?",
                BigDecimal.class, empresaA);
        try {
            mvc.perform(put("/api/proveedores/calificacion/pesos/ESTRATEGICO").header(HttpHeaders.AUTHORIZATION, tb)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"puntualidad\":40,\"cantidad\":10,\"calidad\":30,\"precio\":10,\"respuesta\":5,\"incidencias\":5}"))
                    .andExpect(status().isOk());
            mvc.perform(put("/api/proveedores/calificacion/minimo").header(HttpHeaders.AUTHORIZATION, tb)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"puntajeMinimo\":85}"))
                    .andExpect(status().isOk());

            assertEquals(0, new BigDecimal("40").compareTo(jdbc.queryForObject(
                    "SELECT puntualidad FROM pesos_calificacion_proveedor WHERE empresa_id = ? AND cuadrante = "
                            + "'ESTRATEGICO' AND activo = 1", BigDecimal.class, empresaB)));
            assertEquals(0, new BigDecimal("20").compareTo(jdbc.queryForObject(
                    "SELECT puntualidad FROM pesos_calificacion_proveedor WHERE empresa_id = ? AND cuadrante = "
                            + "'ESTRATEGICO' AND activo = 1", BigDecimal.class, empresaA)));
            assertEquals(0, minimoA.compareTo(jdbc.queryForObject(
                    "SELECT puntaje_minimo_proveedor FROM empresa WHERE id = ?", BigDecimal.class, empresaA)));
            mvc.perform(get("/api/proveedores/calificacion/pesos").header(HttpHeaders.AUTHORIZATION, ta))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.puntajeMinimo").value(minimoA.doubleValue()))
                    .andExpect(jsonPath("$.pesos.length()").value(4));
            mvc.perform(get("/api/proveedores/calificacion/pesos/historial").header(HttpHeaders.AUTHORIZATION, ta))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(4));
        } finally {
            jdbc.update("UPDATE empresa SET puntaje_minimo_proveedor = 70 WHERE id = ?", empresaB);
            jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id = ?", empresaB);
        }
    }

    @Test
    void periodosPlanesYRevisionesDeOtraEmpresaDanNotFound() throws Exception {
        sembrarPesos059(empresaA);
        sembrarPesos059(empresaB);
        String ta = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        String tb = token(empresaB, usuarioB, "ADMIN_COMPRAS");
        try {
            // A abre un plan de mejora a su proveedor
            mvc.perform(post("/api/proveedores/" + proveedorA + "/planes-mejora").header(HttpHeaders.AUTHORIZATION, ta)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"hallazgo\":\"Entregas tardías\"}"))
                    .andExpect(status().isCreated());
            Long plan = jdbc.queryForObject("SELECT id FROM plan_mejora_proveedor WHERE proveedor_id = ?", Long.class,
                    proveedorA);

            // B no ve ni toca nada del proveedor ni del plan de A
            mvc.perform(get("/api/proveedores/" + proveedorA + "/periodos").header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/proveedores/" + proveedorA + "/planes-mejora").header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + proveedorA + "/planes-mejora").header(HttpHeaders.AUTHORIZATION, tb)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"hallazgo\":\"Otro\"}"))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/proveedores/" + proveedorA + "/planes-mejora/" + plan)
                    .header(HttpHeaders.AUTHORIZATION, tb).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"accion\":\"x\"}")).andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + proveedorA + "/planes-mejora/" + plan + "/comunicar")
                    .header(HttpHeaders.AUTHORIZATION, tb)).andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + proveedorA + "/planes-mejora/" + plan + "/cerrar")
                    .header(HttpHeaders.AUTHORIZATION, tb).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resultado\":\"CUMPLIDO\",\"observacion\":\"listo\"}")).andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + proveedorA + "/observacion/quitar")
                    .header(HttpHeaders.AUTHORIZATION, tb).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"motivo\":\"Motivo suficiente\"}")).andExpect(status().isNotFound());
            mvc.perform(get("/api/proveedores/" + proveedorA + "/revisiones").header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/proveedores/" + proveedorA + "/revisiones").header(HttpHeaders.AUTHORIZATION, tb)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":\"Revisado\"}"))
                    .andExpect(status().isNotFound());

            // la bandeja de planes de B no trae el plan de A
            mvc.perform(get("/api/proveedores/calificacion/planes").header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.id==" + plan + ")]").isEmpty());
            mvc.perform(get("/api/proveedores/calificacion/planes").header(HttpHeaders.AUTHORIZATION, ta))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.id==" + plan + ")]").isNotEmpty());
        } finally {
            jdbc.update("DELETE FROM plan_mejora_proveedor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void procesarElPeriodoDeUnaEmpresaNoCreaFilasEnOtra() throws Exception {
        sembrarPesos059(empresaA);
        sembrarPesos059(empresaB);
        String ta = token(empresaA, usuarioA, "ADMIN_COMPRAS");
        try {
            int antesB = jdbc.queryForObject("SELECT COUNT(*) FROM periodo_proveedor WHERE empresa_id = ?",
                    Integer.class, empresaB);
            mvc.perform(post("/api/proveedores/calificacion/periodos/procesar").header(HttpHeaders.AUTHORIZATION, ta))
                    .andExpect(status().isOk());
            assertEquals(antesB, jdbc.queryForObject("SELECT COUNT(*) FROM periodo_proveedor WHERE empresa_id = ?",
                    Integer.class, empresaB));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM periodo_proveedor p JOIN proveedor v ON "
                    + "v.id = p.proveedor_id WHERE p.empresa_id <> v.empresa_id", Integer.class));
        } finally {
            jdbc.update("DELETE FROM periodo_proveedor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
            jdbc.update("DELETE FROM pesos_calificacion_proveedor WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void laNegociacionDeUnaRfqNoSeVeNiSeTocaDesdeOtraEmpresaYNoSaleAlProveedor() throws Exception {
        Long[] a = sembrarRfqConEnlace(empresaA, proveedorA, productoA, "RFQ-NEG-A", 5);
        Long[] b = sembrarRfqConEnlace(empresaB, proveedorB, productoB, "RFQ-NEG-B", 5);
        jdbc.update("INSERT INTO rfq_checklist (rfq_id, empresa_id, item, orden) VALUES (?, ?, 'Fijar el precio objetivo', 1)",
                b[0], empresaB);
        Long itemB = jdbc.queryForObject("SELECT id FROM rfq_checklist WHERE rfq_id = ?", Long.class, b[0]);
        String ta = token(empresaA, usuarioA, "COMPRADOR");
        String compradorA = token(empresaA, usuarioA, "COMPRADOR");
        try {
            // A fija sus precios internos
            mvc.perform(put("/api/rfqs/" + a[0] + "/negociacion/precios").header(HttpHeaders.AUTHORIZATION, ta)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"lineas\":[{\"rfqLineaId\":" + a[1] + ",\"precioObjetivo\":900,\"precioMaximo\":1100}]}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.lineas[0].precioMaximo").value(1100));

            // B no ve la negociación de A ni sus líneas, ni toca el checklist de A
            String tb = token(empresaB, usuarioB, "COMPRADOR");
            mvc.perform(get("/api/rfqs/" + a[0] + "/negociacion").header(HttpHeaders.AUTHORIZATION, tb))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/rfqs/" + a[0] + "/negociacion/precios").header(HttpHeaders.AUTHORIZATION, tb)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"lineas\":[{\"rfqLineaId\":" + a[1] + ",\"precioObjetivo\":1,\"precioMaximo\":2}]}"))
                    .andExpect(status().isNotFound());
            // una línea de B con la RFQ de A es 404
            mvc.perform(put("/api/rfqs/" + a[0] + "/negociacion/precios").header(HttpHeaders.AUTHORIZATION, ta)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"lineas\":[{\"rfqLineaId\":" + b[1] + ",\"precioObjetivo\":1,\"precioMaximo\":2}]}"))
                    .andExpect(status().isNotFound());
            // el ítem del checklist de B no se marca desde A, ni con la RFQ de A ni con la de B
            mvc.perform(put("/api/rfqs/" + a[0] + "/negociacion/checklist/" + itemB).header(HttpHeaders.AUTHORIZATION, ta)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"cumplido\":true}"))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/rfqs/" + b[0] + "/negociacion/checklist/" + itemB).header(HttpHeaders.AUTHORIZATION, ta)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"cumplido\":true}"))
                    .andExpect(status().isNotFound());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rfq_checklist WHERE cumplido = 1 AND rfq_id = ?",
                    Integer.class, b[0]));

            // sobre cerrado: ni el enlace público ni el portal del proveedor traen los precios internos
            String enlaceA = firmaEnlace.token(a[2], empresaA, 1);
            String publico = mvc.perform(get("/api/publico/cotizar/" + enlaceA)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString();
            assertFalse(publico.contains("precioObjetivo") || publico.contains("precioMaximo"), publico);
            assertFalse(publico.contains("900") && publico.contains("1100"), publico);
            String portal = mvc.perform(get("/api/portal/rfqs/" + a[0])
                    .header(HttpHeaders.AUTHORIZATION, tokenProveedor(empresaA, usuarioA, proveedorA)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertFalse(portal.contains("precioObjetivo") || portal.contains("precioMaximo"), portal);
            // la vista interna de compras sí los trae
            mvc.perform(get("/api/rfqs/" + a[0] + "/negociacion").header(HttpHeaders.AUTHORIZATION, compradorA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.lineas[0].precioObjetivo").value(900));
        } finally {
            jdbc.update("DELETE FROM rfq_checklist WHERE rfq_id = ?", b[0]);
        }
    }

    @Test
    void laPlantillaDelChecklistEsDeCadaEmpresa() throws Exception {
        jdbc.update("DELETE FROM checklist_negociacion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        jdbc.update("INSERT INTO checklist_negociacion (empresa_id, cuadrante, item, orden) VALUES (?, NULL, "
                + "'Solo de B', 1)", empresaB);
        try {
            mvc.perform(get("/api/rfqs/checklist-plantilla")
                    .header(HttpHeaders.AUTHORIZATION, token(empresaA, usuarioA, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get("/api/rfqs/checklist-plantilla")
                    .header(HttpHeaders.AUTHORIZATION, token(empresaB, usuarioB, "ADMIN_COMPRAS")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].item").value("Solo de B"));
        } finally {
            jdbc.update("DELETE FROM checklist_negociacion WHERE empresa_id IN (?, ?)", empresaA, empresaB);
        }
    }

    @Test
    void loQueElSolicitanteVeDeProveedoresNoCruzaEmpresas() throws Exception {
        String ta = token(empresaA, usuarioA, "SOLICITANTE");
        mvc.perform(get("/api/solicitudes/proveedores?productoIds=" + productoB).header(HttpHeaders.AUTHORIZATION, ta))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + proveedorB + ")]").isEmpty());
    }

    // ------------------------------------------------------------------ centro de costo General (spec 063)

    @Autowired private com.proyecto.supply_core.empresa.service.CentroCostoGeneral centroGeneral;
    @Autowired private com.proyecto.supply_core.usuario.service.CentroCostoUsuario centroCostoUsuario;

    @Test
    void cadaEmpresaVeSoloSuGeneral() throws Exception {
        String json = MediaType.APPLICATION_JSON_VALUE;
        Long generalA = jdbc.queryForObject("SELECT id FROM centro_costo WHERE empresa_id = ? AND sistema = 1", Long.class,
                empresaA);
        Long generalB = EmpresaContexto.como(empresaB, () -> centroGeneral.asegurar());
        assertNotEquals(generalA, generalB);
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");

        // A ve un solo General y es el suyo
        mvc.perform(get("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, duenoA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sistema==true)].id").value(generalA.intValue()))
                .andExpect(jsonPath("$[?(@.id==" + generalB + ")]").isEmpty());
        // el General de B no existe para A: 404 (antes que el 409 de la protección)
        mvc.perform(get("/api/centros-costo/" + generalB).header(HttpHeaders.AUTHORIZATION, duenoA))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/centros-costo/" + generalB).header(HttpHeaders.AUTHORIZATION, duenoA).contentType(json)
                        .content("{\"codigo\":\"OTRO\",\"nombre\":\"Intento\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/centros-costo/" + generalB + "/desactivar").header(HttpHeaders.AUTHORIZATION, duenoA))
                .andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject("SELECT activo FROM centro_costo WHERE id = ?", Integer.class, generalB));
    }

    @Test
    void elUsuarioNuevoRecibeElGeneralDeSuEmpresa() throws Exception {
        Long generalA = jdbc.queryForObject("SELECT id FROM centro_costo WHERE empresa_id = ? AND sistema = 1", Long.class,
                empresaA);
        Long generalB = EmpresaContexto.como(empresaB, () -> centroGeneral.asegurar());
        String duenoA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        Long nuevo = null;
        try {
            String alta = mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, duenoA)
                            .contentType(MediaType.APPLICATION_JSON_VALUE)
                            .content("{\"nombreCompleto\":\"Comprador General\",\"correo\":\"general063@a.com\","
                                    + "\"password\":\"Secreta123\",\"roles\":[\"COMPRADOR\"]}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.centroCostoId").value(generalA.intValue()))
                    .andReturn().getResponse().getContentAsString();
            nuevo = new com.fasterxml.jackson.databind.ObjectMapper().readTree(alta).get("id").asLong();
            assertEquals(generalA, jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, nuevo));
            assertNotEquals(generalB, jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, nuevo));
        } finally {
            if (nuevo != null) {
                borrarUsuarioDePrueba(nuevo);
            }
        }
    }

    @Test
    void elAjusteDeSolicitarLeeSoloSuEmpresa() {
        Long permiso = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'SOLICITUD_GESTIONAR'", Long.class);
        jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ? AND permiso_id = ?", usuarioB, permiso);
        jdbc.update("INSERT INTO usuario_permiso (usuario_id, permiso_id, empresa_id, concedido) VALUES (?, ?, ?, 0)",
                usuarioB, permiso, empresaB);
        try {
            // en B se lee el ajuste; en A, con el mismo id de usuario, la fila de B no cuenta
            assertEquals(Boolean.FALSE, EmpresaContexto.como(empresaB, () -> centroCostoUsuario.ajusteSolicitar(usuarioB)));
            assertNull(EmpresaContexto.como(empresaA, () -> centroCostoUsuario.ajusteSolicitar(usuarioB)));
        } finally {
            jdbc.update("DELETE FROM usuario_permiso WHERE usuario_id = ? AND permiso_id = ?", usuarioB, permiso);
        }
    }

    // ------------------------------------------------------------------ un solo dueño (spec 065)

    @Autowired private com.proyecto.supply_core.grupo.service.DuenoVinculos duenoVinculos;

    /** Prefijo de los grupos y correos de las pruebas de la spec 065 (así se borran). */
    private static final String PREFIJO_065 = "fuga065";

    /**
     * Siembra un dueño: un grupo, su cuenta de dueño (clave {@link #CLAVE}) y, en cada empresa dada, un usuario interno
     * ADMIN_SISTEMA vinculado a ella (sin {@code correo_login}, como los deja la V81).
     *
     * @param nombre    sufijo del grupo (el grupo se llama {@code fuga065 <nombre>})
     * @param correo    correo de la cuenta de dueño
     * @param empresas  empresas donde queda vinculado
     * @return {@code [grupoId, cuentaId, usuarioInterno1, usuarioInterno2...]}
     */
    private Long[] sembrarDueno(String nombre, String correo, Long... empresas) {
        jdbc.update("INSERT INTO grupo_empresa (nombre, activo) VALUES (?, 1)", PREFIJO_065 + " " + nombre);
        Long grupo = jdbc.queryForObject("SELECT id FROM grupo_empresa WHERE nombre = ?", Long.class, PREFIJO_065 + " " + nombre);
        jdbc.update("INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password) VALUES (?, ?, ?, ?)", grupo,
                "Dueño " + nombre, correo, passwordEncoder.encode(CLAVE));
        Long cuenta = jdbc.queryForObject("SELECT id FROM usuario_grupo WHERE correo = ?", Long.class, correo);
        Long[] ids = new Long[2 + empresas.length];
        ids[0] = grupo;
        ids[1] = cuenta;
        int i = 2;
        for (Long e : empresas) {
            jdbc.update("INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password) "
                    + "VALUES (?, ?, ?, NULL, ?)", e, "Dueño " + nombre, correo, passwordEncoder.encode("!interno-" + nombre));
            Long usuario = jdbc.queryForObject("SELECT id FROM usuario WHERE empresa_id = ? AND correo = ?", Long.class, e, correo);
            jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = 'ADMIN_SISTEMA'", usuario);
            jdbc.update("INSERT INTO usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id) VALUES (?, ?, ?)", cuenta, e, usuario);
            ids[i++] = usuario;
        }
        return ids;
    }

    /**
     * Vuelve dueño a un usuario que ya existe (spec 065, D72): crea un grupo y una cuenta y los vincula. Solo para pruebas
     * que necesitan la excepción del dueño sobre el usuario de siempre; se deshace con {@link #desvincularDueno}.
     *
     * @param nombre  sufijo del grupo y del correo
     * @param empresa empresa del usuario
     * @param usuario usuario que queda como dueño
     * @return {@code [grupoId, cuentaId]}
     */
    private Long[] vincularComoDueno(String nombre, Long empresa, Long usuario) {
        jdbc.update("INSERT INTO grupo_empresa (nombre, activo) VALUES (?, 1)", PREFIJO_065 + " " + nombre);
        Long grupo = jdbc.queryForObject("SELECT id FROM grupo_empresa WHERE nombre = ?", Long.class, PREFIJO_065 + " " + nombre);
        String correo = "vinculo-" + nombre + "@fuga065.test";
        jdbc.update("INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password) VALUES (?, ?, ?, ?)", grupo,
                "Dueño " + nombre, correo, passwordEncoder.encode(CLAVE));
        Long cuenta = jdbc.queryForObject("SELECT id FROM usuario_grupo WHERE correo = ?", Long.class, correo);
        jdbc.update("INSERT INTO usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id) VALUES (?, ?, ?)", cuenta, empresa, usuario);
        return new Long[] { grupo, cuenta };
    }

    /** Deshace {@link #vincularComoDueno}: el usuario vuelve a ser un administrador común. */
    private void desvincularDueno(Long[] vinculo) {
        jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_grupo_id = ?", vinculo[1]);
        jdbc.update("DELETE FROM usuario_grupo WHERE id = ?", vinculo[1]);
        jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", vinculo[0]);
    }

    /** Borra un dueño sembrado con {@link #sembrarDueno}: vínculos, usuarios internos, cuenta y grupo. */
    private void borrarDueno(Long[] dueno) {
        jdbc.update("DELETE FROM usuario_grupo_empresa WHERE usuario_grupo_id = ?", dueno[1]);
        for (int i = 2; i < dueno.length; i++) {
            borrarUsuarioDePrueba(dueno[i]);
        }
        jdbc.update("DELETE FROM usuario_grupo WHERE id = ?", dueno[1]);
        jdbc.update("DELETE FROM grupo_empresa WHERE id = ?", dueno[0]);
    }

    /** Spec 065, fuga 6: el correo de un dueño no sirve para un usuario de otra empresa (alta, edición ni registro). */
    @Test
    void correoDeDuenoNoSirveParaUnUsuarioDeOtraEmpresa() throws Exception {
        String ct = MediaType.APPLICATION_JSON_VALUE;
        String correoDueno = "dueno-fuga6@b.com";
        Long[] dueno = sembrarDueno("seis", correoDueno, empresaB);
        String adminA = token(empresaA, usuarioA, "ADMIN_SISTEMA");
        try {
            // alta como admin de A: 400 de validación (@CorreoUnico) que no revela de quién es el correo
            String alta = mvc.perform(post("/api/usuarios").header(HttpHeaders.AUTHORIZATION, adminA).contentType(ct)
                            .content("{\"nombreCompleto\":\"Intruso\",\"correo\":\"" + correoDueno.toUpperCase()
                                    + "\",\"password\":\"Secreta123\",\"roles\":[\"COMPRADOR\"]}"))
                    .andExpect(status().is4xxClientError()).andReturn().getResponse().getContentAsString();
            sinPistas(alta);
            // edición de un usuario de A: 409 CORREO_DUPLICADO con el mensaje genérico
            String edicion = mvc.perform(put("/api/usuarios/" + usuarioA2).header(HttpHeaders.AUTHORIZATION, adminA)
                            .contentType(ct).content("{\"nombreCompleto\":\"Segundo\",\"correo\":\"" + correoDueno
                                    + "\",\"roles\":[\"ADMIN_COMPRAS\"]}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CORREO_DUPLICADO"))
                    .andReturn().getResponse().getContentAsString();
            sinPistas(edicion);
            // registro público de proveedores en la empresa A
            String registro = mvc.perform(post("/api/portal/registro/{empresa}", "demo").contentType(ct)
                            .content("{\"razonSocial\":\"Nuevo SAS\",\"nit\":\"810000333-4\",\"telefono\":\"+57 300 123 4567\","
                                    + "\"categoriaIds\":[" + categoriaA + "],\"nombreContacto\":\"Laura\",\"correo\":\""
                                    + correoDueno + "\",\"password\":\"Clave1234\"}"))
                    .andExpect(status().is4xxClientError()).andReturn().getResponse().getContentAsString();
            sinPistas(registro);
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE empresa_id = ? AND LOWER(correo) = ?",
                    Integer.class, empresaA, correoDueno));
        } finally {
            borrarDueno(dueno);
        }
    }

    /** La respuesta de un correo repetido no menciona grupos, dueños ni a la otra empresa. */
    private static void sinPistas(String cuerpo) {
        String minusculas = cuerpo.toLowerCase();
        assertFalse(minusculas.contains("grupo"), cuerpo);
        assertFalse(minusculas.contains("dueño"), cuerpo);
        assertFalse(minusculas.contains("empresa b"), cuerpo);
    }

    /** Spec 065, fuga 8: la marca "dueño" y la excepción de D72 solo cuentan dentro de su empresa. */
    @Test
    void marcaDuenoYExcepcionesSoloEnSuEmpresa() {
        Long[] duenoA = sembrarDueno("ochoA", "dueno-fuga8a@a.com", empresaA);
        Long[] duenoB = sembrarDueno("ochoB", "dueno-fuga8b@b.com", empresaB);
        try {
            assertEquals(Set.of(duenoA[2]), duenoVinculos.usuariosDuenos(empresaA));
            assertEquals(Set.of(duenoB[2]), duenoVinculos.usuariosDuenos(empresaB));
            assertTrue(duenoVinculos.esDuenoActivo(duenoA[2], empresaA));
            assertFalse(duenoVinculos.esDuenoActivo(duenoB[2], empresaA));
            assertFalse(duenoVinculos.esDuenoActivo(duenoA[2], empresaB));
            assertFalse(duenoVinculos.esDuenoActivo(usuarioA, empresaA));
            assertTrue(duenoVinculos.cuentaDe(duenoB[2], empresaA).isEmpty());
            assertEquals(duenoB[1], duenoVinculos.cuentaDe(duenoB[2], empresaB).orElseThrow());
        } finally {
            borrarDueno(duenoA);
            borrarDueno(duenoB);
        }
    }
}