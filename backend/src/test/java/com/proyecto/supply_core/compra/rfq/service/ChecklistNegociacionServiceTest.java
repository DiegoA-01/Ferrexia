package com.proyecto.supply_core.compra.rfq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.rfq.dto.PlantillaItemRequest;
import com.proyecto.supply_core.compra.rfq.entity.ChecklistNegociacion;
import com.proyecto.supply_core.compra.rfq.repository.ChecklistNegociacionRepository;

/** Plantilla del checklist de negociación (spec 059). */
class ChecklistNegociacionServiceTest {

    private final ChecklistNegociacionRepository repository = mock(ChecklistNegociacionRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final ChecklistNegociacionService service = new ChecklistNegociacionService(repository, auditoria);

    @Test
    void sembrarPorDefectoCreaLosDiezItemsSoloSiEstaVacia() {
        when(repository.count()).thenReturn(0L);
        service.sembrarPorDefecto();
        verify(repository, times(10)).save(any());

        org.mockito.Mockito.clearInvocations(repository);
        when(repository.count()).thenReturn(3L);
        service.sembrarPorDefecto();
        verify(repository, never()).save(any());
    }

    @Test
    void losItemsParaUnCuadranteSonLosGeneralesYLuegoLosSuyos() {
        when(repository.findAllByOrderByOrdenAscIdAsc()).thenReturn(List.of(
                new ChecklistNegociacion(null, "General", 1),
                new ChecklistNegociacion(Cuadrante.APALANCADO, "De apalancado", 2),
                new ChecklistNegociacion(Cuadrante.RUTINARIO, "De rutinario", 3),
                new ChecklistNegociacion(null, "Otro general", 4)));

        assertEquals(List.of("General", "Otro general", "De apalancado"),
                service.itemsPara(Optional.of(Cuadrante.APALANCADO)));
        assertEquals(List.of("General", "Otro general"), service.itemsPara(Optional.empty()));
    }

    @Test
    void reemplazarBorraEInsertaEnOrdenYAudita() {
        when(repository.findAll()).thenReturn(List.of(new ChecklistNegociacion(null, "Viejo", 1)));

        service.reemplazar(List.of(new PlantillaItemRequest(null, " Primero "),
                new PlantillaItemRequest(Cuadrante.ESTRATEGICO, "Segundo")));

        verify(repository).deleteAll(any(List.class));
        var capturado = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(capturado.capture());
        List<?> nuevos = capturado.getValue();
        assertEquals(2, nuevos.size());
        assertEquals("Primero", ((ChecklistNegociacion) nuevos.get(0)).getItem());
        assertEquals(2, ((ChecklistNegociacion) nuevos.get(1)).getOrden());
    }
}
