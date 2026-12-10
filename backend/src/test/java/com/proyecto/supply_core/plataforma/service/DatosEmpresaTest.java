package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;

/** Reglas puras de {@link DatosEmpresa} (spec 060). */
class DatosEmpresaTest {

    private static Empresa empresa(Long id, Long grupoId) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setGrupoId(grupoId);
        return e;
    }

    /** El subdominio se guarda en minúsculas y sin espacios; vacío es "sin subdominio". */
    @Test
    void normalizaElSubdominio() {
        assertEquals("xyz", DatosEmpresa.normalizarSubdominio(" XYZ "));
        assertNull(DatosEmpresa.normalizarSubdominio("  "));
        assertNull(DatosEmpresa.normalizarSubdominio(null));
    }

    /** Un subdominio reservado da 400 sin importar las mayúsculas. */
    @Test
    void rechazaSubdominioReservado() {
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirSubdominioPermitido("WWW"));
        assertEquals("SUBDOMINIO_RESERVADO", e.getCodigo());
        DatosEmpresa.exigirSubdominioPermitido("ferreteriaxyz");
        DatosEmpresa.exigirSubdominioPermitido(null);
    }

    /** Correos iguales con otras mayúsculas pasan; una clave con un carácter distinto no. */
    @Test
    void exigeConfirmacion() {
        DatosEmpresa.exigirConfirmacion("Ana@X.com", " ana@x.com ", "adminCorreo", true);
        DatosEmpresa.exigirConfirmacion("Clave#Segura1", "Clave#Segura1", "adminPassword", false);
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirConfirmacion("Clave#Segura1", "Clave#Segura2", "adminPassword", false));
        assertEquals("CONFIRMACION_NO_COINCIDE", e.getCodigo());
        assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirConfirmacion("Clave#Segura1", "clave#segura1", "adminPassword", false));
        assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirConfirmacion(null, "x", "adminPassword", false));
    }

    /** La prueba termina el día que resulta de sumar los días al inicio. */
    @Test
    void calculaElFinDeLaPrueba() {
        assertEquals(LocalDate.of(2026, 12, 25), DatosEmpresa.finPrueba(LocalDate.of(2026, 12, 10), 15));
    }

    /** El inicio acepta hasta 90 días de diferencia con hoy; con 91 da 400. */
    @Test
    void validaElRangoDelInicio() {
        LocalDate hoy = LocalDate.of(2026, 12, 10);
        DatosEmpresa.exigirInicioRazonable(hoy.plusDays(90), hoy);
        DatosEmpresa.exigirInicioRazonable(hoy.minusDays(90), hoy);
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirInicioRazonable(hoy.plusDays(91), hoy));
        assertEquals("INICIO_FUERA_DE_RANGO", e.getCodigo());
        assertThrows(ParametroInvalidoException.class,
                () -> DatosEmpresa.exigirInicioRazonable(hoy.minusDays(91), hoy));
    }

    /** El NIT solo se repite con la empresa permitida o con empresas del grupo permitido. */
    @Test
    void nitPermitidoSoloDentroDelGrupo() {
        assertTrue(DatosEmpresa.nitPermitido(List.of(), null, null));
        assertFalse(DatosEmpresa.nitPermitido(List.of(empresa(1L, null)), null, null));
        assertTrue(DatosEmpresa.nitPermitido(List.of(empresa(1L, 5L)), 5L, 9L));
        assertFalse(DatosEmpresa.nitPermitido(List.of(empresa(1L, 5L), empresa(2L, null)), 5L, 9L));
        assertTrue(DatosEmpresa.nitPermitido(List.of(empresa(9L, null)), null, 9L));
        assertFalse(DatosEmpresa.nitPermitido(List.of(empresa(1L, 5L)), null, 9L));
        assertFalse(DatosEmpresa.nitPermitido(List.of(empresa(1L, null)), 5L, 9L));
    }
}
