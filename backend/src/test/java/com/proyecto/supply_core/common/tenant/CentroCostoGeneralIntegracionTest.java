package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.compra.solicitud.dto.LineaSolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.empresa.service.CentroCostoService;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.plataforma.service.EmpresaAltaService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.dto.AjustePermisosRequest;
import com.proyecto.supply_core.usuario.dto.RolRequest;
import com.proyecto.supply_core.usuario.dto.UsuarioRequest;
import com.proyecto.supply_core.usuario.service.RolService;
import com.proyecto.supply_core.usuario.service.UsuarioPermisoService;
import com.proyecto.supply_core.usuario.service.UsuarioService;

/**
 * Centro de costo General contra MySQL real (spec 063): la empresa demo lo trae de la V80, el alta de una empresa lo
 * crea y deja a su administrador en él, y quien puede solicitar lo recibe al crearlo, al sumarle el permiso o al
 * dárselo a su rol. Todo en una empresa propia que se borra al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CentroCostoGeneralIntegracionTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EmpresaAltaService alta;
    @Autowired private UsuarioService usuarioService;
    @Autowired private UsuarioPermisoService permisoService;
    @Autowired private RolService rolService;
    @Autowired private CentroCostoService centroService;
    @Autowired private SolicitudService solicitudService;
    @Autowired private ProductoRepository productos;
    @Autowired private CategoriaProductoRepository categorias;
    @Autowired private UnidadMedidaRepository unidades;

    private Long empresa;
    private Long admin;
    private Long general;
    private int consecutivo;

    @BeforeAll
    void sembrar() {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "General063 S.A.S.", "General063", "900000063-3", "general-063");
        empresa = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'general-063'", Long.class);
        EmpresaContexto.como(empresa, () -> alta.sembrarEmpresa("Calle 1"));
        general = jdbc.queryForObject("SELECT id FROM centro_costo WHERE empresa_id = ? AND codigo = 'GEN'", Long.class, empresa);
        // el alta ya no crea usuarios (spec 065): el administrador de la prueba se siembra aparte
        jdbc.update("INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password, centro_costo_id) "
                + "VALUES (?, 'Admin 063', 'admin@general063.test', 'admin@general063.test', 'x', ?)", empresa, general);
        admin = jdbc.queryForObject("SELECT id FROM usuario WHERE empresa_id = ?", Long.class, empresa);
        jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = 'ADMIN_SISTEMA'", admin);
    }

    /** Fija la sesión del administrador (Spring limpia la petición actual antes de cada prueba). */
    @BeforeEach
    void sesion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(admin, "admin@general063.test", "Admin", Set.of("ADMIN_SISTEMA"), null, empresa));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterAll
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        jdbc.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                String e = String.valueOf(empresa);
                st.execute("DELETE FROM solicitud_compra_linea WHERE solicitud_compra_id IN "
                        + "(SELECT id FROM solicitud_compra WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM usuario_rol WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM rol_permiso WHERE rol_id IN (SELECT id FROM rol WHERE empresa_id = " + e + ")");
                var tablas = jdbc.queryForList("SELECT table_name FROM information_schema.columns WHERE table_schema = "
                        + "DATABASE() AND column_name = 'empresa_id' AND table_name <> 'empresa'", String.class);
                for (String tabla : tablas) {
                    st.execute("DELETE FROM `" + tabla + "` WHERE empresa_id = " + e);
                }
                st.execute("DELETE FROM empresa WHERE id = " + e);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }

    private <T> T en(Supplier<T> accion) {
        return EmpresaContexto.como(empresa, accion);
    }

    private Long centroDe(Long usuarioId) {
        return jdbc.queryForObject("SELECT centro_costo_id FROM usuario WHERE id = ?", Long.class, usuarioId);
    }

    private Long crearUsuario(String rol, Long centro) {
        String correo = "u" + (++consecutivo) + "@general063.test";
        return en(() -> usuarioService.crear(new UsuarioRequest("Persona " + consecutivo, correo, "Secreta123",
                Set.of(rol), centro, null)).id());
    }

    /** Tras Flyway, la empresa demo tiene exactamente un centro del sistema, GEN y activo. */
    @Test
    void laEmpresaDemoTieneSuGeneralDeLaMigracion() {
        Long demo = jdbc.queryForObject("SELECT MIN(id) FROM empresa", Long.class);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM centro_costo WHERE empresa_id = ? AND sistema = 1 "
                + "AND codigo = 'GEN' AND activo = 1", Integer.class, demo));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM centro_costo WHERE empresa_id = ? AND sistema = 1",
                Integer.class, demo));
    }

    /** El alta de una empresa crea su General (ya no crea ningún usuario, spec 065). */
    @Test
    void elAltaCreaElGeneral() {
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM centro_costo WHERE empresa_id = ? AND sistema = 1 "
                + "AND activo = 1 AND nombre = 'General'", Integer.class, empresa));
    }

    /** Un Comprador sin centro queda en General; un Cajero, sin centro. */
    @Test
    void elCompradorQuedaEnGeneralYElCajeroSinCentro() {
        assertEquals(general, centroDe(crearUsuario("COMPRADOR", null)));
        assertNull(centroDe(crearUsuario("CAJERO", null)));
    }

    /** Sumarle a mano el permiso de solicitar al Cajero lo deja en General. */
    @Test
    void sumarElPermisoDeSolicitarDejaEnGeneral() {
        Long cajero = crearUsuario("CAJERO", null);
        assertNull(centroDe(cajero));
        en(() -> permisoService.cambiar(cajero, new AjustePermisosRequest(
                List.of(new AjustePermisosRequest.Ajuste("SOLICITUD_GESTIONAR", true)))));
        assertEquals(general, centroDe(cajero));
    }

    /** Un rol propio que gana el permiso de solicitar deja en General a sus usuarios sin centro. */
    @Test
    void darleElPermisoAUnRolPropioDejaEnGeneralASusUsuarios() {
        var rol = en(() -> rolService.crear(new RolRequest("Auxiliar 063", null, Set.of("CAJA_VER"))));
        Long persona = crearUsuario(rol.codigo(), null);
        assertNull(centroDe(persona));
        en(() -> rolService.editar(rol.id(), new RolRequest("Auxiliar 063", null,
                Set.of("CAJA_VER", "SOLICITUD_GESTIONAR"))));
        assertEquals(general, centroDe(persona));
    }

    /** General no se desactiva: 409 y sigue activo. */
    @Test
    void desactivarElGeneralDa409YSigueActivo() {
        var ex = assertThrows(NegocioException.class, () -> en(() -> centroService.cambiarEstado(general, false)));
        assertEquals("CENTRO_GENERAL_PROTEGIDO", ex.getCodigo());
        assertEquals(1, jdbc.queryForObject("SELECT activo FROM centro_costo WHERE id = ?", Integer.class, general));
    }

    /** El admin de una empresa nueva solicita sin SIN_CENTRO_COSTO y la solicitud se carga a General. */
    @Test
    void laPrimeraSolicitudDelAdminSeCargaAGeneral() {
        Long productoId = en(() -> {
            CategoriaProducto cat = new CategoriaProducto();
            cat.setNombre("Categoria 063");
            cat = categorias.save(cat);
            Producto p = new Producto();
            p.setCodigo("P-063");
            p.setNombre("Producto 063");
            p.setCategoria(cat);
            p.setUnidadMedida(unidades.findAll().get(0));
            return productos.save(p).getId();
        });
        Long unidad = jdbc.queryForObject("SELECT unidad_medida_id FROM producto WHERE id = ?", Long.class, productoId);
        var solicitud = en(() -> solicitudService.crear(new SolicitudRequest("Primera solicitud",
                LocalDate.now().plusDays(3), List.of(new LineaSolicitudRequest(productoId, unidad, new BigDecimal("2"))))));
        assertNotNull(solicitud.id());
        assertEquals(general, solicitud.centroCostoId());
        assertEquals(general, jdbc.queryForObject("SELECT centro_costo_id FROM solicitud_compra WHERE id = ?", Long.class,
                solicitud.id()));
    }
}
