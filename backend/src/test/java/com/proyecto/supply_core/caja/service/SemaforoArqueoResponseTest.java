package com.proyecto.supply_core.caja.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse;

/**
 * El semáforo del prearqueo es a ciegas (spec 066): su respuesta no puede llevar dinero. Esta prueba recorre los campos
 * del DTO y falla si alguien agrega un monto, un número que no sea de la lista permitida, un mapa o un {@code Object}.
 */
class SemaforoArqueoResponseTest {

    /** Los únicos números permitidos: el turno, el número del intento y los recuentos que quedan. */
    private static final Set<String> NUMEROS_PERMITIDOS = Set.of("turnoId", "intento", "recuentosRestantes");

    /** Ningún campo del semáforo ni de sus medios es dinero, mapa u objeto genérico. */
    @Test
    void elSemaforoNoPuedeLlevarMontos() {
        List<String> prohibidos = new ArrayList<>();
        revisar(SemaforoArqueoResponse.class, prohibidos);
        revisar(SemaforoArqueoResponse.MedioSemaforo.class, prohibidos);

        assertThat(prohibidos).as("campos que podrían llevar dinero").isEmpty();
    }

    /** Los campos del DTO son exactamente los que documenta la spec. */
    @Test
    void losCamposSonLosDeLaSpec() {
        assertThat(SemaforoArqueoResponse.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("turnoId", "estadoTurno", "intento", "recuentosRestantes", "todoCuadra", "medios");
        assertThat(SemaforoArqueoResponse.MedioSemaforo.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("medio", "resultado", "tieneSoporte");
    }

    /**
     * @param tipo      record que se revisa
     * @param prohibidos se llena con los campos que podrían llevar dinero
     */
    private static void revisar(Class<? extends Record> tipo, List<String> prohibidos) {
        for (RecordComponent c : tipo.getRecordComponents()) {
            Class<?> t = c.getType();
            boolean numero = Number.class.isAssignableFrom(t) || t.isPrimitive() && t != boolean.class;
            boolean peligroso = java.math.BigDecimal.class.isAssignableFrom(t) || java.util.Map.class.isAssignableFrom(t)
                    || t == Object.class || numero && !NUMEROS_PERMITIDOS.contains(c.getName());
            if (peligroso) {
                prohibidos.add(tipo.getSimpleName() + "." + c.getName() + " (" + t.getSimpleName() + ")");
            }
        }
    }
}
