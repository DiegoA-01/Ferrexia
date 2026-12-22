package com.proyecto.supply_core.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Statement;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Esquema de la V82 (spec 066) contra MySQL real: el turno en arqueo sigue ocupando la caja y al cajero, el tercer
 * intento del cajero es el último y los montos del arqueo no admiten datos incoherentes. Todo con datos propios
 * (empresa de prefijo {@code v82-}) que se borran al terminar.
 */
@SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AislamientoEmpresasTest.BaseDePruebaConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PrearqueoEsquemaIntegracionTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.proyecto.supply_core.notificacion.email.EmailClient emailClient;

    @Autowired private JdbcTemplate jdbc;

    private Long empresa;
    private Long usuario;
    private Long otroUsuario;
    private Long caja;

    /** Siembra empresa, dos usuarios y una caja propios. */
    @BeforeAll
    void sembrar() {
        jdbc.update("INSERT INTO empresa (razon_social, nombre_comercial, nit, moneda_base, codigo_publico) "
                + "VALUES ('v82 S.A.S.', 'v82-esquema', '900000082-2', 'COP', 'v82-esquema')");
        empresa = jdbc.queryForObject("SELECT id FROM empresa WHERE codigo_publico = 'v82-esquema'", Long.class);
        usuario = usuario("v82-uno@prueba.test");
        otroUsuario = usuario("v82-dos@prueba.test");
        jdbc.update("INSERT INTO sede (empresa_id, nombre) VALUES (?, 'v82-sede')", empresa);
        Long sede = jdbc.queryForObject("SELECT id FROM sede WHERE empresa_id = ?", Long.class, empresa);
        jdbc.update("INSERT INTO bodega (empresa_id, sede_id, nombre) VALUES (?, ?, 'v82-bodega')", empresa, sede);
        Long bodega = jdbc.queryForObject("SELECT id FROM bodega WHERE empresa_id = ?", Long.class, empresa);
        jdbc.update("INSERT INTO caja (empresa_id, sede_id, bodega_id, nombre, prefijo_consecutivo) "
                + "VALUES (?, ?, ?, 'v82-caja', 'V82')", empresa, sede, bodega);
        caja = jdbc.queryForObject("SELECT id FROM caja WHERE empresa_id = ?", Long.class, empresa);
    }

    /** Borra todo lo sembrado, tabla por tabla con empresa_id. */
    @AfterAll
    void limpiar() {
        jdbc.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                var tablas = jdbc.queryForList("SELECT table_name FROM information_schema.columns WHERE table_schema = "
                        + "DATABASE() AND column_name = 'empresa_id' AND table_name <> 'empresa'", String.class);
                for (String tabla : tablas) {
                    st.execute("DELETE FROM `" + tabla + "` WHERE empresa_id = " + empresa);
                }
                st.execute("DELETE FROM empresa WHERE id = " + empresa);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }

    private Long usuario(String correo) {
        jdbc.update("INSERT INTO usuario (empresa_id, nombre_completo, correo, correo_login, hash_password) "
                + "VALUES (?, 'Persona v82', ?, ?, 'x')", empresa, correo, correo);
        return jdbc.queryForObject("SELECT id FROM usuario WHERE empresa_id = ? AND correo = ?", Long.class, empresa, correo);
    }

    private Long turno(String estado, Long cajero) {
        jdbc.update("INSERT INTO turno_caja (empresa_id, caja_id, cajero_usuario_id, estado, base_apertura) "
                + "VALUES (?, ?, ?, ?, 0)", empresa, caja, cajero, estado);
        return jdbc.queryForObject("SELECT MAX(id) FROM turno_caja WHERE empresa_id = ?", Long.class, empresa);
    }

    private void cerrarTodos() {
        jdbc.update("UPDATE turno_caja SET estado = 'CERRADO' WHERE empresa_id = ?", empresa);
    }

    private Long intento(Long turno, String origen, int numero) {
        jdbc.update("INSERT INTO turno_arqueo_intento (empresa_id, turno_id, origen, numero, contado_por_usuario_id, todo_cuadra) "
                + "VALUES (?, ?, ?, ?, ?, 1)", empresa, turno, origen, numero, usuario);
        return jdbc.queryForObject("SELECT MAX(id) FROM turno_arqueo_intento WHERE empresa_id = ?", Long.class, empresa);
    }

    /** (a), (b) y (c): el turno en arqueo ocupa caja y cajero; al cerrarse se liberan. */
    @Test
    void elTurnoEnArqueoSigueOcupandoLaCajaYElCajero() {
        cerrarTodos();
        Long enArqueo = turno("EN_ARQUEO", usuario);
        assertNotNull(jdbc.queryForObject("SELECT abierto_caja FROM turno_caja WHERE id = ?", Long.class, enArqueo));
        assertNotNull(jdbc.queryForObject("SELECT abierto_cajero FROM turno_caja WHERE id = ?", Long.class, enArqueo));
        assertThrows(DuplicateKeyException.class, () -> turno("ABIERTO", otroUsuario)); // misma caja
        jdbc.update("INSERT INTO caja (empresa_id, sede_id, bodega_id, nombre, prefijo_consecutivo) "
                + "SELECT empresa_id, sede_id, bodega_id, 'v82-caja2', 'V822' FROM caja WHERE id = ?", caja);
        Long caja2 = jdbc.queryForObject("SELECT id FROM caja WHERE empresa_id = ? AND nombre = 'v82-caja2'", Long.class, empresa);
        assertThrows(DuplicateKeyException.class, () -> jdbc.update(
                "INSERT INTO turno_caja (empresa_id, caja_id, cajero_usuario_id, estado, base_apertura) "
                        + "VALUES (?, ?, ?, 'ABIERTO', 0)", empresa, caja2, usuario)); // mismo cajero
        jdbc.update("UPDATE turno_caja SET estado = 'CERRADO' WHERE id = ?", enArqueo);
        assertNull(jdbc.queryForObject("SELECT abierto_caja FROM turno_caja WHERE id = ?", Long.class, enArqueo));
        assertNull(jdbc.queryForObject("SELECT abierto_cajero FROM turno_caja WHERE id = ?", Long.class, enArqueo));
        assertNotNull(turno("ABIERTO", usuario));
        cerrarTodos();
    }

    /** (d): el cajero tiene como máximo tres intentos; el supervisor no tiene tope. */
    @Test
    void elCuartoIntentoDelCajeroViolaElCheckPeroElDelSupervisorNo() {
        cerrarTodos();
        Long t = turno("EN_ARQUEO", usuario);
        intento(t, "CAJERO", 1);
        intento(t, "CAJERO", 2);
        intento(t, "CAJERO", 3);
        assertThrows(DataAccessException.class, () -> intento(t, "CAJERO", 4));
        intento(t, "SUPERVISOR", 4);
        assertThrows(DuplicateKeyException.class, () -> intento(t, "CAJERO", 3));
        cerrarTodos();
    }

    /** (e) y (f): los montos del medio son coherentes y un medio no se repite en un intento. */
    @Test
    void losMediosRechazanMontosIncoherentesYRepetidos() {
        cerrarTodos();
        Long t = turno("EN_ARQUEO", usuario);
        Long i = intento(t, "CAJERO", 1);
        String sql = "INSERT INTO turno_arqueo_medio (empresa_id, intento_id, medio, contado, esperado, diferencia, cuadra, recontado) "
                + "VALUES (?, ?, 'EFECTIVO', ?, ?, ?, 1, 1)";
        assertThrows(DataAccessException.class, () -> jdbc.update(sql, empresa, i, -1, 0, -1));
        assertThrows(DataAccessException.class, () -> jdbc.update(sql, empresa, i, 100, 40, 50));
        assertEquals(1, jdbc.update(sql, empresa, i, 100, 40, 60));
        assertThrows(DuplicateKeyException.class, () -> jdbc.update(sql, empresa, i, 100, 40, 60));
        cerrarTodos();
    }
}
