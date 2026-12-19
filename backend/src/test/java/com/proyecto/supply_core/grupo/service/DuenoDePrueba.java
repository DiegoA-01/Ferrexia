package com.proyecto.supply_core.grupo.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;

/** Ayuda de las pruebas unitarias de los servicios que tienen la excepción del dueño (spec 065, D72). */
public final class DuenoDePrueba {

    /** Clase de utilidades: no se instancia. */
    private DuenoDePrueba() {
    }

    /**
     * {@link DuenoVinculos} de mentira que dice "es dueño" cuando la sesión de la prueba tiene el rol
     * {@code ADMIN_SISTEMA}, como si ese administrador estuviera vinculado a una cuenta de dueño. Una prueba que quiera
     * un administrador <b>sin</b> vínculo lo reemplaza con {@code when(duenoVinculos.sesionEsDueno()).thenReturn(false)}.
     *
     * @return doble de {@code DuenoVinculos}
     */
    public static DuenoVinculos conVinculoSiEsAdministrador() {
        DuenoVinculos d = mock(DuenoVinculos.class);
        when(d.sesionEsDueno()).thenAnswer(
                i -> SesionActual.opcional().map(u -> u.roles().contains(Roles.ADMIN_SISTEMA)).orElse(false));
        return d;
    }
}
