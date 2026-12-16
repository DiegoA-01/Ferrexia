package com.proyecto.supply_core.empresa.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.empresa.entity.CentroCosto;
import com.proyecto.supply_core.empresa.repository.CentroCostoRepository;

/** Pruebas del centro General por defecto (spec 063). */
class CentroCostoGeneralTest {

    private final CentroCostoRepository centros = mock(CentroCostoRepository.class);
    private final CentroCostoGeneral general = new CentroCostoGeneral(centros);

    /** Crea un centro de prueba. */
    private static CentroCosto centro(Long id, String codigo, String nombre, boolean activo, boolean sistema) {
        CentroCosto c = new CentroCosto();
        c.setId(id);
        c.setCodigo(codigo);
        c.setNombre(nombre);
        c.setActivo(activo);
        c.setSistema(sistema);
        return c;
    }

    @Test
    void aseguraCreaGeneralSiNoExiste() {
        when(centros.findByCodigoIgnoreCase("GEN")).thenReturn(Optional.empty());
        when(centros.saveAndFlush(any())).thenAnswer(inv -> {
            CentroCosto c = inv.getArgument(0);
            c.setId(7L);
            return c;
        });
        assertEquals(7L, general.asegurar());
        ArgumentCaptor<CentroCosto> cap = ArgumentCaptor.forClass(CentroCosto.class);
        verify(centros).saveAndFlush(cap.capture());
        assertEquals("GEN", cap.getValue().getCodigo());
        assertEquals("General", cap.getValue().getNombre());
        assertTrue(cap.getValue().isActivo());
        assertTrue(cap.getValue().isSistema());
    }

    @Test
    void aseguraAdoptaElGenExistenteYConservaElNombre() {
        CentroCosto existente = centro(3L, "GEN", "Gerencia", false, false);
        when(centros.findByCodigoIgnoreCase("GEN")).thenReturn(Optional.of(existente));
        assertEquals(3L, general.asegurar());
        assertTrue(existente.isSistema());
        assertTrue(existente.isActivo());
        assertEquals("Gerencia", existente.getNombre());
        verify(centros, never()).saveAndFlush(any());
    }

    @Test
    void idDevuelveElMarcadoSinCrear() {
        when(centros.findFirstBySistemaTrue()).thenReturn(Optional.of(centro(5L, "GEN", "General", true, true)));
        assertEquals(5L, general.id());
        verify(centros, never()).saveAndFlush(any());
    }

    @Test
    void idCreaSiFalta() {
        when(centros.findFirstBySistemaTrue()).thenReturn(Optional.empty());
        when(centros.findByCodigoIgnoreCase("GEN")).thenReturn(Optional.empty());
        when(centros.saveAndFlush(any())).thenAnswer(inv -> {
            CentroCosto c = inv.getArgument(0);
            c.setId(9L);
            return c;
        });
        assertEquals(9L, general.id());
    }
}
