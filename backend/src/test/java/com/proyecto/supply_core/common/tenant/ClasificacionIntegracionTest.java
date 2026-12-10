package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionFila;
import com.proyecto.supply_core.compra.clasificacion.dto.EtiquetaResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.MatrizResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.ProveedorRiesgoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesRequest;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionJob;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.inventario.entity.Bodega;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.BodegaRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Clasificación de productos contra MySQL real (spec 058): gasto sin duplicar versiones ni contar canceladas,
 * proveedores activos, agrupador con sus variantes, ABC-XYZ por variante, corrección manual y una sola vigente por
 * producto. Todo en una empresa propia que se borra al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClasificacionIntegracionTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ClasificacionService servicio;
    @Autowired private ClasificacionJob job;
    @Autowired private ProductoRepository productos;
    @Autowired private CategoriaProductoRepository categorias;
    @Autowired private UnidadMedidaRepository unidades;
    @Autowired private ProveedorRepository proveedores;
    @Autowired private SedeRepository sedes;
    @Autowired private BodegaRepository bodegas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;

    private Long empresa;
    private Long usuario;
    private Long bodega;
    private Long categoria;
    private Long simple;
    private Long agrupador;
    private Long variante1;
    private Long variante2;
    private Long varianteEliminada;
    private Long p1;
    private Long p2;
    private Long p3;
    private Long p4;

    @BeforeAll
    void sembrar() {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) VALUES (?, ?, ?, 'COP', ?)",
                "Clasificacion S.A.S.", "Clasificacion S.A.S.", "900000777-7", "clasif-x");
        empresa = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'clasif-x'", Long.class);
        EmpresaContexto.como(empresa, () -> {
            CategoriaProducto cat = new CategoriaProducto();
            cat.setNombre("Tuberia");
            categoria = categorias.save(cat).getId();
            simple = producto("S-1", categoria, null, false);
            agrupador = producto("G-1", categoria, null, true);
            variante1 = producto("G-1-A", categoria, agrupador, false);
            variante2 = producto("G-1-B", categoria, agrupador, false);
            varianteEliminada = producto("G-1-C", categoria, agrupador, false);
            p1 = proveedor("901000001");
            p2 = proveedor("901000002");
            p3 = proveedor("901000003");
            p4 = proveedor("901000004");
            Sede sede = new Sede();
            sede.setNombre("Sede");
            sede = sedes.save(sede);
            Bodega b = new Bodega();
            b.setNombre("Bodega");
            b.setSede(sede);
            bodega = bodegas.save(b).getId();
            Usuario u = new Usuario();
            u.setNombreCompleto("Compras clasificacion");
            u.setCorreo("compras@clasif-x.test");
            u.setHashPassword(passwordEncoder.encode("Secreta123"));
            u.getRoles().add(roles.findByCodigo("ADMIN_COMPRAS").orElseThrow());
            usuario = usuarios.save(u).getId();
        });
        // P3 suspendido y P4 eliminado: no cuentan como fuente
        jdbc.update("UPDATE proveedor SET estado = 'HABILITADO' WHERE id IN (?, ?)", p1, p2);
        jdbc.update("UPDATE proveedor SET estado = 'SUSPENDIDO', motivo_estado = 'prueba' WHERE id = ?", p3);
        jdbc.update("UPDATE proveedor SET estado = 'HABILITADO', eliminado_en = NOW() WHERE id = ?", p4);
        for (Long p : List.of(p1, p2, p3, p4)) {
            jdbc.update("INSERT INTO proveedor_categoria (proveedor_id, categoria_producto_id) VALUES (?, ?)", p,
                    categoria);
        }
        jdbc.update("UPDATE producto SET activo = 0, eliminado_en = NOW() WHERE id = ?", varianteEliminada);

        // órdenes: una REEMPLAZADA con su versión 2, una CANCELADA y una RECHAZADA que no cuentan
        Long oc1 = orden("OC-CL-1", 1, "DESPACHADA", 60, p1, simple, "1000", variante1, "500");
        orden("OC-CL-2", 1, "REEMPLAZADA", 50, p1, simple, "2000");
        orden("OC-CL-2", 2, "DESPACHADA", 49, p1, simple, "3000");
        Long oc3 = orden("OC-CL-3", 1, "DESPACHADA", 40, p2, simple, "1000");
        orden("OC-CL-4", 1, "CANCELADA", 30, p2, simple, "99999");
        orden("OC-CL-5", 1, "RECHAZADA_PROVEEDOR", 20, p2, simple, "77777");
        orden("OC-CL-6", 1, "DESPACHADA", 10, p2, variante2, "1500", varianteEliminada, "500");
        orden("OC-CL-7", 1, "DESPACHADA", 10, p3, simple, "100");
        evaluacion(p1, oc1, "100", "50", "100");
        evaluacion(p2, oc3, "100", "100", null);

        // salidas: V1 vende 80 y le anulan 10 el mismo día; V2 vende 15; S-1 vende 5 (costo 100 cada una)
        movimiento(variante1, "SALIDA_VENTA", "80");
        movimiento(variante1, "ANULACION_VENTA", "10");
        movimiento(variante2, "SALIDA_VENTA", "15");
        movimiento(simple, "SALIDA_VENTA", "5");
        movimiento(simple, "AJUSTE_NEGATIVO", "999");
    }

    @AfterEach
    void sinSesion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @AfterAll
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        String e = String.valueOf(empresa);
        jdbc.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                for (String tabla : List.of("clasificacion_producto", "evaluacion_proveedor", "movimiento_inventario",
                        "notificacion", "auditoria", "config_notificacion")) {
                    st.execute("DELETE FROM " + tabla + " WHERE empresa_id = " + e);
                }
                st.execute("DELETE FROM orden_compra_linea WHERE orden_compra_id IN "
                        + "(SELECT id FROM orden_compra WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM orden_compra WHERE empresa_id = " + e);
                st.execute("DELETE FROM proveedor_categoria WHERE proveedor_id IN "
                        + "(SELECT id FROM proveedor WHERE empresa_id = " + e + ")");
                st.execute("DELETE FROM usuario_rol WHERE usuario_id IN (SELECT id FROM usuario WHERE empresa_id = " + e + ")");
                for (String tabla : List.of("usuario", "proveedor", "bodega", "sede", "producto", "categoria_producto")) {
                    st.execute("DELETE FROM " + tabla + " WHERE empresa_id = " + e);
                }
                st.execute("DELETE FROM empresa WHERE id = " + e);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }

    private static boolean bool(Object valor) {
        return valor instanceof Boolean b ? b : ((Number) valor).intValue() != 0;
    }

    private Long producto(String codigo, Long categoriaId, Long agrupadorId, boolean esAgrupador) {
        Producto p = new Producto();
        p.setCodigo(codigo);
        p.setNombre("Producto " + codigo);
        p.setCategoria(categorias.findById(categoriaId).orElseThrow());
        p.setUnidadMedida(unidades.findAll().get(0));
        p.setEsAgrupador(esAgrupador);
        if (agrupadorId != null) {
            p.setAgrupador(productos.findById(agrupadorId).orElseThrow());
        }
        return productos.save(p).getId();
    }

    private Long proveedor(String nit) {
        Proveedor p = new Proveedor();
        p.setRazonSocial("Proveedor " + nit);
        p.setNit(nit);
        return proveedores.save(p).getId();
    }

    /** Inserta una orden con sus líneas (producto y subtotal, de dos en dos) creada hace {@code dias} días. */
    private Long orden(String consecutivo, int version, String estado, int dias, Long proveedor, Object... lineas) {
        return jdbc.execute((ConnectionCallback<Long>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                long ordenId;
                try (PreparedStatement ps = con.prepareStatement("INSERT INTO orden_compra (empresa_id, adjudicacion_id, "
                        + "proveedor_id, bodega_destino_id, consecutivo, version, subtotal, impuestos, total, "
                        + "lugar_entrega, fecha_entrega_esperada, estado, creado_en) VALUES (?, 1, ?, ?, ?, ?, 0, 0, 0, "
                        + "'Bodega', CURRENT_DATE, ?, NOW() - INTERVAL ? DAY)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, empresa);
                    ps.setLong(2, proveedor);
                    ps.setLong(3, bodega);
                    ps.setString(4, consecutivo);
                    ps.setInt(5, version);
                    ps.setString(6, estado);
                    ps.setInt(7, dias);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        rs.next();
                        ordenId = rs.getLong(1);
                    }
                }
                for (int i = 0; i < lineas.length; i += 2) {
                    try (PreparedStatement ps = con.prepareStatement("INSERT INTO orden_compra_linea (orden_compra_id, "
                            + "producto_id, cantidad, precio_unitario, impuesto_pct, subtotal) VALUES (?, ?, 1, ?, 0, ?)")) {
                        ps.setLong(1, ordenId);
                        ps.setLong(2, (Long) lineas[i]);
                        ps.setBigDecimal(3, new BigDecimal((String) lineas[i + 1]));
                        ps.setBigDecimal(4, new BigDecimal((String) lineas[i + 1]));
                        ps.executeUpdate();
                    }
                }
                st.execute("SET FOREIGN_KEY_CHECKS=1");
                return ordenId;
            }
        });
    }

    private void evaluacion(Long proveedor, Long orden, String puntualidad, String cantidad, String incidencias) {
        jdbc.update("INSERT INTO evaluacion_proveedor (empresa_id, proveedor_id, orden_compra_id, puntualidad, "
                + "cumplimiento_cantidad, incidencias) VALUES (?, ?, ?, ?, ?, ?)", empresa, proveedor, orden,
                new BigDecimal(puntualidad), new BigDecimal(cantidad),
                incidencias == null ? null : new BigDecimal(incidencias));
    }

    private void movimiento(Long producto, String tipo, String cantidad) {
        jdbc.update("INSERT INTO movimiento_inventario (empresa_id, producto_id, bodega_origen_id, usuario_id, tipo, "
                + "cantidad, stock_resultante, costo_unitario, creado_en) VALUES (?, ?, ?, ?, ?, ?, 0, 100, "
                + "NOW() - INTERVAL 10 DAY)", empresa, producto, bodega, usuario, tipo, new BigDecimal(cantidad));
    }

    private void sesion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(usuario, "compras@clasif-x.test", "Compras", Set.of("ADMIN_COMPRAS"), null, empresa));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private <T> T en(java.util.function.Supplier<T> accion) {
        return EmpresaContexto.como(empresa, accion);
    }

    private Map<String, Object> vigente(Long producto) {
        return jdbc.queryForMap("SELECT * FROM clasificacion_producto WHERE empresa_id = ? AND producto_id = ? "
                + "AND vigente = 1", empresa, producto);
    }

    @Test
    void elRecalculoCalculaGastoProveedoresCuadranteYAbcPorVariante() {
        RecalculoResponse r = en(() -> servicio.recalcular(usuario));

        // S-1 (simple), G-1 (agrupador) y sus dos variantes activas; la variante eliminada no entra
        assertEquals(4, r.unidades());
        Map<String, Object> s = vigente(simple);
        // 1000 + 3000 (la versión 2; la 1 está REEMPLAZADA) + 1000; sin la cancelada, la rechazada ni la del suspendido
        // (100 de OC-CL-7 sí cuenta: la orden fue real aunque su proveedor hoy esté suspendido)
        assertEquals(new BigDecimal("5100.00"), s.get("gasto_12m"));
        assertEquals(4, s.get("compras_12m"));
        assertEquals(2, s.get("proveedores_activos"));
        assertEquals(new BigDecimal("87.50"), s.get("cumplimiento"));
        assertEquals("SIMPLE", s.get("tipo_unidad"));
        // 24 (dos proveedores) + 6 (plazo de la empresa, 5 días) + 2,50 (cumplimiento) = 32,50: apalancado
        assertEquals(new BigDecimal("32.50"), s.get("puntaje_riesgo"));
        assertEquals("APALANCADO", s.get("cuadrante_calculado"));
        assertFalse(bool(s.get("provisional")));

        // el agrupador suma sus variantes (la eliminada también: su gasto fue real) y solo tiene Kraljic
        Map<String, Object> g = vigente(agrupador);
        assertEquals("AGRUPADOR", g.get("tipo_unidad"));
        assertEquals(new BigDecimal("2500.00"), g.get("gasto_12m"));
        assertEquals(2, g.get("compras_12m"));
        assertEquals("RUTINARIO", g.get("cuadrante_calculado"));
        assertTrue(bool(g.get("provisional")));
        assertNull(g.get("clase_abc"));
        assertEquals(new BigDecimal("75.00"), g.get("cumplimiento"));

        // cada variante tiene su propio ABC-XYZ y ningún cuadrante propio
        Map<String, Object> v1 = vigente(variante1);
        assertEquals("VARIANTE", v1.get("tipo_unidad"));
        assertNull(v1.get("cuadrante_calculado"));
        // 80 - 10 (anulación) = 70 a $100 = 7.000; una sola semana con consumo: CV = raíz de 51
        assertEquals(new BigDecimal("7000.00"), v1.get("valor_salidas_12m"));
        assertEquals("A", v1.get("clase_abc"));
        assertEquals("Z", v1.get("clase_xyz"));
        assertEquals(new BigDecimal("7.1414"), v1.get("coef_variacion"));
        // total de salidas 9.000 (el ajuste negativo no es demanda): V2 queda en A (antes 77,8 %), S-1 en B (94,4 %)
        assertEquals("A", vigente(variante2).get("clase_abc"));
        assertEquals("B", s.get("clase_abc"));
        // la variante eliminada no tiene fila vigente
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE producto_id = ?",
                Integer.class, varianteEliminada));
    }

    @Test
    void lasConsultasDeLaPantallaLeenLoGuardado() {
        en(() -> servicio.recalcular(usuario));

        MatrizResponse m = en(() -> servicio.matriz());
        assertEquals(2, m.unidades());
        assertEquals(1, m.provisionales());
        assertEquals(1, m.cuadrantes().stream().filter(c -> c.cuadrante() == Cuadrante.APALANCADO).findFirst()
                .orElseThrow().productos());
        assertEquals(new BigDecimal("5100.00"), m.cuadrantes().stream()
                .filter(c -> c.cuadrante() == Cuadrante.APALANCADO).findFirst().orElseThrow().gasto());
        // APALANCADO pide 3 proveedores y S-1 tiene 2: está bajo la meta
        assertEquals(1, m.cuadrantes().stream().filter(c -> c.cuadrante() == Cuadrante.APALANCADO).findFirst()
                .orElseThrow().bajoMeta());

        var solo = en(() -> servicio.lista(new ClasificacionService.Filtro(Cuadrante.APALANCADO, null, null, false,
                "s-1"), PageRequest.of(0, 20)));
        assertEquals(1, solo.totalElementos());
        assertEquals(simple, solo.contenido().get(0).productoId());
        var claseA = en(() -> servicio.lista(new ClasificacionService.Filtro(null, "A", null, false, null),
                PageRequest.of(0, 20)));
        assertEquals(Set.of(variante1, variante2),
                claseA.contenido().stream().map(ClasificacionFila::productoId).collect(java.util.stream.Collectors.toSet()));
        var todas = en(() -> servicio.lista(new ClasificacionService.Filtro(null, null, null, false, null),
                PageRequest.of(0, 20)));
        assertEquals(4, todas.totalElementos());
        // la variante muestra el cuadrante de su producto general
        assertEquals(Cuadrante.RUTINARIO, todas.contenido().stream().filter(f -> f.productoId().equals(variante1))
                .findFirst().orElseThrow().cuadrante());
        assertEquals(0, en(() -> servicio.lista(new ClasificacionService.Filtro(null, null, null, true, null),
                PageRequest.of(0, 20))).totalElementos());

        ClasificacionDetalle d = en(() -> servicio.detalle(simple));
        assertEquals(4, d.factores().size());
        assertEquals(new BigDecimal("24.00"), d.factores().get(0).puntos());
        assertEquals(2, d.proveedores().size());
        // una versión por recálculo (las otras pruebas de la clase también recalculan); solo la primera es la vigente
        assertTrue(d.historia().size() >= 1 && d.historia().get(0).vigente());
        assertEquals(Cuadrante.APALANCADO, d.fila().cuadrante());

        List<EtiquetaResponse> etiquetas = en(() -> servicio.etiquetas(List.of(simple, variante1, 999_999_999L)));
        assertEquals(2, etiquetas.size());
        assertEquals(Cuadrante.RUTINARIO, etiquetas.stream().filter(e -> e.productoId().equals(variante1)).findFirst()
                .orElseThrow().cuadrante());
        assertEquals(Cuadrante.RUTINARIO, en(() -> servicio.cuadrantesDe(List.of(variante2))).get(variante2));
        assertEquals("B", en(() -> servicio.clasesDe(List.of(simple))).get(simple).abc());

        // proveedores en riesgo: P1 (evaluación 83,33, compra S-1 apalancado) = 2 × 2; P2 (100) = 1 × 2;
        // el suspendido y el eliminado no aparecen
        List<ProveedorRiesgoResponse> riesgo = en(() -> servicio.proveedoresEnRiesgo());
        assertEquals(List.of(p1, p2), riesgo.stream().map(ProveedorRiesgoResponse::proveedorId).toList());
        assertEquals(4, riesgo.get(0).riesgo());
        assertEquals("MEDIO", riesgo.get(0).nivel());
        assertEquals(2, riesgo.get(1).riesgo());
        assertEquals("BAJO", riesgo.get(1).nivel());
    }

    @Test
    void dosRecalculosSeguidosDejanUnaSolaVigenteYLaCorreccionManualSobrevive() {
        sesion();
        en(() -> servicio.recalcular(usuario));
        en(() -> servicio.recalcular(null));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT producto_id FROM clasificacion_producto "
                + "WHERE empresa_id = ? AND vigente = 1 GROUP BY producto_id HAVING COUNT(*) > 1) x", Integer.class,
                empresa));
        assertEquals(4, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? "
                + "AND vigente = 1", Integer.class, empresa));

        // corrección manual del simple: manda sobre el cálculo y pasa por los recálculos
        ClasificacionFila c = en(() -> servicio.corregir(simple, Cuadrante.ESTRATEGICO, "Sin esta pieza se para la obra"));
        assertEquals(Cuadrante.ESTRATEGICO, c.cuadrante());
        en(() -> servicio.recalcular(usuario));
        Map<String, Object> v = vigente(simple);
        assertEquals("ESTRATEGICO", v.get("cuadrante_manual"));
        assertEquals("APALANCADO", v.get("cuadrante_calculado"));
        assertEquals("Sin esta pieza se para la obra", v.get("justificacion_manual"));
        assertEquals(usuario, ((Number) v.get("manual_usuario_id")).longValue());
        assertEquals(1, en(() -> servicio.etiquetas(List.of(simple))).size());
        assertEquals(Cuadrante.ESTRATEGICO, en(() -> servicio.cuadrantesDe(List.of(simple))).get(simple));

        // quedan una por recálculo y una por la corrección en la historia, y solo una vigente
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE producto_id = ?",
                Integer.class, simple) >= 4);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE producto_id = ? "
                + "AND vigente = 1", Integer.class, simple));
        // y quedó auditado
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? "
                + "AND accion = 'CLASIFICACION_CORREGIR'", Integer.class, empresa) >= 1);
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE empresa_id = ? "
                + "AND accion = 'CLASIFICACION_RECALCULAR'", Integer.class, empresa) >= 1);

        en(() -> servicio.quitarCorreccion(simple));
        assertNull(vigente(simple).get("cuadrante_manual"));
        assertEquals("APALANCADO", vigente(simple).get("cuadrante_calculado"));
    }

    @Test
    void laTareaProgramadaRecalculaCadaEmpresaConSusPropiasFilas() {
        job.recalcular();

        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto WHERE empresa_id = ? AND vigente = 1",
                Integer.class, empresa) >= 4);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM clasificacion_producto c JOIN producto p "
                + "ON p.id = c.producto_id WHERE c.empresa_id <> p.empresa_id", Integer.class));
    }

    @Test
    void losUmbralesPropiosCambianElResultadoDelProximoRecalculo() {
        sesion();
        en(() -> servicio.cambiarUmbrales(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("30"),
                new BigDecimal("0.5"), new BigDecimal("1"), 2, 3, 2, 1)));
        try {
            // no recalcula solo
            en(() -> servicio.recalcular(null));
            // con riesgo alto desde 30, S-1 (32,50) ya es estratégico
            assertEquals("ESTRATEGICO", vigente(simple).get("cuadrante_calculado"));
            assertEquals(new BigDecimal("30.00"), jdbc.queryForObject(
                    "SELECT kraljic_umbral_riesgo FROM empresa WHERE id = ?", BigDecimal.class, empresa));
        } finally {
            en(() -> servicio.cambiarUmbrales(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"),
                    new BigDecimal("0.5"), new BigDecimal("1"), 2, 3, 2, 1)));
        }
    }

    @Test
    void laMigracionV74DejaLosPermisosLosUmbralesPorDefectoYLaMarcaDeSinSustituto() {
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM rol_permiso rp JOIN rol r ON r.id = rp.rol_id "
                + "JOIN permiso p ON p.id = rp.permiso_id WHERE r.codigo = 'ADMIN_SISTEMA' "
                + "AND p.codigo IN ('KRALJIC_VER', 'KRALJIC_GESTIONAR')", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM rol_permiso rp JOIN rol r ON r.id = rp.rol_id "
                + "JOIN permiso p ON p.id = rp.permiso_id WHERE r.codigo = 'COMPRADOR' AND p.codigo = 'KRALJIC_VER'",
                Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rol_permiso rp JOIN rol r ON r.id = rp.rol_id "
                + "JOIN permiso p ON p.id = rp.permiso_id WHERE r.codigo = 'COMPRADOR' AND p.codigo = 'KRALJIC_GESTIONAR'",
                Integer.class));
        Map<String, Object> e = jdbc.queryForMap("SELECT kraljic_umbral_impacto, kraljic_umbral_riesgo, xyz_umbral_x, "
                + "xyz_umbral_z, min_prov_estrategico, min_prov_apalancado, min_prov_cuello_botella, min_prov_rutinario "
                + "FROM empresa WHERE id = ?", empresa);
        assertEquals(new BigDecimal("80.00"), e.get("kraljic_umbral_impacto"));
        assertEquals(new BigDecimal("0.50"), e.get("xyz_umbral_x"));
        assertEquals(3, ((Number) e.get("min_prov_apalancado")).intValue());
        assertFalse(jdbc.queryForObject("SELECT sin_sustituto FROM producto WHERE id = ?", Boolean.class, simple));
    }
}
