package com.proyecto.supply_core.plataforma.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

class EmpresaCrearRequestTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<ConstraintViolation<EmpresaCrearRequest>> validar(String codigo) {
        return validador.validate(new EmpresaCrearRequest("Ferretería Don Martín", "900123456-7", codigo, "BASICO", null,
                "Martín", "martin@donmartin.co", "ClaveSegura1"));
    }

    @Test
    void elCodigoAceptaEspaciosMayusculasTildesYNumeros() {
        for (String codigo : new String[] { "Ferretería Don Martín", "ferreteria don martin", "Tornillos 2000",
                "El Tornillo S.A.S.", "el-tornillo", "ÑANDÚ & Hijos", "Don_Martín (Sede 2)" }) {
            assertTrue(validar(codigo).isEmpty(), "debería aceptar: " + codigo);
        }
    }

    @Test
    void soloSeRechazaLoQueRompeLaDireccionDelRegistroOEsMuyCorto() {
        for (String codigo : new String[] { "a/b c", "x?y z", "ver #1", "100% real", "con\\barra", "campana\u0007x", "ab" }) {
            assertEquals(false, validar(codigo).isEmpty(), "debería rechazar: " + codigo);
        }
    }

    @Test
    void elCodigoEsOpcionalPorqueSeGeneraDesdeLaRazonSocial() {
        // Spec 020: vacío o en blanco = el servicio lo genera
        assertTrue(validar(null).isEmpty());
        assertTrue(validar("").isEmpty());
        assertTrue(validar("   ").isEmpty());
    }

    @Test
    void unCodigoLargoSeRechaza() {
        assertEquals(false, validar("a".repeat(41)).isEmpty());
        assertTrue(validar("a".repeat(40)).isEmpty());
    }

    @Test
    void elCorreoDeLaEmpresaEsOpcionalEnElAltaYEnLaSede() {
        var sinCorreo = new EmpresaCrearRequest("Ferretería", "Ferretería", "900123456-7", null, "Calle 1", null, null, null,
                "BASICO", null, "Martín", "3001234567", "martin@donmartin.co", "martin@donmartin.co", "ClaveSegura1",
                "ClaveSegura1", null, null, null);
        var sede = new EmpresaCambiosRequests.SedeNueva("Ferretería", "Norte", "900123456-7", "", "Calle 1", null, null, null,
                null, null, null, null);
        var malo = new EmpresaCambiosRequests.SedeNueva("Ferretería", "Norte", "900123456-7", "no-es-correo", "Calle 1", null,
                null, null, null, null, null, null);

        assertTrue(validador.validate(sinCorreo).isEmpty());
        assertTrue(validador.validate(sede).isEmpty());
        assertEquals(false, validador.validate(malo).isEmpty());
    }

    @Test
    void laSedeArmaElAltaInternaSinAdministradorYConElTelefonoDeOrigen() {
        var sede = new EmpresaCambiosRequests.SedeNueva("Ferretería", "Norte", "900123456-7", null, "Calle 1", "norte", null,
                "BASICO", null, null, 20, List.of("COMPRAS"));

        EmpresaCrearRequest alta = sede.aAlta("3109998877");

        assertEquals("Norte", alta.nombreComercial());
        assertEquals("norte", alta.subdominio());
        assertEquals("3109998877", alta.adminTelefono());
        assertEquals(null, alta.adminNombre());
        assertEquals(null, alta.adminCorreo());
        assertEquals(null, alta.adminPassword());
        assertEquals(List.of("COMPRAS"), alta.modulos());
        assertEquals(20, alta.diasPrueba());
    }
}
