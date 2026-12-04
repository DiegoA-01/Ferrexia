package com.proyecto.supply_core.contrato.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.contrato.entity.Contrato;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;

/** Pruebas de {@link CalculoContrato} y de su oferta: la oferta exige lo mismo que la emisión (proveedor incluido). */
class CalculoContratoTest {

    /** Un cálculo que cubre todo, cabe en el tope y en lo aprobado, con el proveedor dado. */
    private static CalculoContrato calculo(Proveedor proveedor) {
        Contrato contrato = new Contrato();
        contrato.setId(5L);
        contrato.setNumero("CT-5");
        contrato.setProveedor(proveedor);
        return new CalculoContrato(contrato, List.of(), List.of(), new BigDecimal("1000.00"), BigDecimal.ZERO,
                new BigDecimal("1000.00"), new BigDecimal("2000.00"), false);
    }

    private static Proveedor proveedor(EstadoProveedor estado) {
        Proveedor p = new Proveedor();
        p.setId(40L);
        p.setRazonSocial("Tech SAS");
        p.setEstado(estado);
        return p;
    }

    @Test
    void todoEnReglaConProveedorHabilitadoSePuedeEmitir() {
        CalculoContrato c = calculo(proveedor(EstadoProveedor.HABILITADO));

        assertTrue(c.proveedorPuedeOperar());
        assertTrue(c.puedeEmitirse());
        assertTrue(OfertaContratoResponse.of(c).proveedorHabilitado());
        assertTrue(OfertaContratoResponse.of(c).puedeEmitirse());
    }

    @Test
    void conProveedorSuspendidoNoSePuedeEmitirAunqueCubraTodo() {
        CalculoContrato c = calculo(proveedor(EstadoProveedor.SUSPENDIDO));

        assertTrue(c.cubreTodo() && c.dentroDelTope() && c.dentroDeLoAprobado());
        assertFalse(c.puedeEmitirse());
        OfertaContratoResponse oferta = OfertaContratoResponse.of(c);
        assertFalse(oferta.proveedorHabilitado());
        assertFalse(oferta.puedeEmitirse());
    }

    @Test
    void conProveedorEliminadoNoSePuedeEmitir() {
        Proveedor eliminado = proveedor(EstadoProveedor.HABILITADO);
        eliminado.setEliminadoEn(LocalDateTime.now());
        CalculoContrato c = calculo(eliminado);

        assertFalse(c.proveedorPuedeOperar());
        assertFalse(c.puedeEmitirse());
        assertEquals(false, OfertaContratoResponse.of(c).proveedorHabilitado());
    }
}
