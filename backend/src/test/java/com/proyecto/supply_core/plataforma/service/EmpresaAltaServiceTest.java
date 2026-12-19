package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.caja.service.CategoriaMovimientoCajaService;
import com.proyecto.supply_core.compra.analisis.service.PesosService;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.entity.Plan;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Pasos del alta de una empresa (spec 060): datos nuevos, fechas de la suscripción y sede principal. */
class EmpresaAltaServiceTest {

    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PesosService pesos = mock(PesosService.class);
    private final CategoriaMovimientoCajaService categorias = mock(CategoriaMovimientoCajaService.class);
    private final SedeRepository sedes = mock(SedeRepository.class);
    private final com.proyecto.supply_core.proveedor.calificacion.service.PesosCalificacionService pesosCalificacion =
            mock(com.proyecto.supply_core.proveedor.calificacion.service.PesosCalificacionService.class);
    private final com.proyecto.supply_core.compra.rfq.service.ChecklistNegociacionService checklist =
            mock(com.proyecto.supply_core.compra.rfq.service.ChecklistNegociacionService.class);
    private final com.proyecto.supply_core.empresa.service.CentroCostoGeneral general =
            mock(com.proyecto.supply_core.empresa.service.CentroCostoGeneral.class);
    private final EmpresaAltaService alta = new EmpresaAltaService(empresas, suscripciones,
            pesos, categorias, sedes, pesosCalificacion, checklist, general);

    private static EmpresaCrearRequest solicitud() {
        return new EmpresaCrearRequest("Ferrecentro S.A.S.", "Ferrecentro", "901223114-5", "info@ferrecentro.co",
                " Calle 1 # 2-3 ", "ferrecentro", "  ", null, "BASICO", EstadoSuscripcion.PRUEBA, "Laura Gómez",
                "3001234567", "laura@ferrecentro.co", "laura@ferrecentro.co", "Clave12345", "Clave12345", null, null,
                null);
    }

    /** La empresa guarda los datos nuevos y la prueba termina inicio + días (calculado en Java). */
    @Test
    void crearEmpresaGuardaLosDatosNuevosYElFinDeLaPrueba() {
        when(empresas.saveAndFlush(any())).thenAnswer(i -> {
            Empresa e = i.getArgument(0);
            e.setId(9L);
            return e;
        });

        Empresa e = alta.crearEmpresa(solicitud(), "ferrecentro", new Plan(), EstadoSuscripcion.PRUEBA, "ferrecentro",
                LocalDate.of(2026, 12, 10), 15);

        assertEquals("Ferrecentro", e.getNombreComercial());
        assertEquals("info@ferrecentro.co", e.getCorreoEmpresa());
        assertEquals("3001234567", e.getTelefonoAdmin());
        assertNull(e.getCorreoEmergencia());
        assertEquals("ferrecentro", e.getSubdominio());
        assertEquals("Calle 1 # 2-3", e.getDireccionPrincipal());
        ArgumentCaptor<Suscripcion> s = ArgumentCaptor.forClass(Suscripcion.class);
        verify(suscripciones).save(s.capture());
        assertEquals(LocalDate.of(2026, 12, 10), s.getValue().getInicioPeriodo());
        assertEquals(15, s.getValue().getDiasPrueba());
        assertEquals(LocalDate.of(2026, 12, 25), s.getValue().getVenceEn());
    }

    /** Una empresa ACTIVA no lleva días de prueba ni vencimiento. */
    @Test
    void crearEmpresaActivaSinVencimiento() {
        when(empresas.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        alta.crearEmpresa(solicitud(), "ferrecentro", new Plan(), EstadoSuscripcion.ACTIVA, null,
                LocalDate.of(2026, 12, 10), null);

        ArgumentCaptor<Suscripcion> s = ArgumentCaptor.forClass(Suscripcion.class);
        verify(suscripciones).save(s.capture());
        assertNull(s.getValue().getDiasPrueba());
        assertNull(s.getValue().getVenceEn());
    }

    /** Sembrar la empresa crea la "Sede principal" activa con su dirección y no crea ningún usuario (spec 065). */
    @Test
    void sembrarEmpresaCreaLaSedePrincipalYNingunUsuario() {
        when(general.asegurar()).thenReturn(42L);

        alta.sembrarEmpresa(" Calle 1 # 2-3 ");

        ArgumentCaptor<Sede> sede = ArgumentCaptor.forClass(Sede.class);
        verify(sedes).save(sede.capture());
        assertEquals("Sede principal", sede.getValue().getNombre());
        assertEquals("Calle 1 # 2-3", sede.getValue().getDireccion());
        assertTrue(sede.getValue().isActivo());
        verify(pesos).cambiar(any());
        verify(categorias).sembrarPorDefecto();
        verify(pesosCalificacion).sembrarIniciales();
        verify(checklist).sembrarPorDefecto();
        verify(general).asegurar();
        verifyNoInteractions(usuarios);
    }

    /** El correo de la empresa es opcional: vacío o en blanco se guarda como nulo. */
    @Test
    void crearEmpresaConCorreoDeEmpresaVacioLoGuardaNulo() {
        when(empresas.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        EmpresaCrearRequest sin = new EmpresaCrearRequest("Ferrecentro S.A.S.", "Ferrecentro", "901223114-5", "  ",
                "Calle 1", null, null, null, "BASICO", EstadoSuscripcion.PRUEBA, "Laura Gómez", "3001234567",
                "laura@ferrecentro.co", "laura@ferrecentro.co", "Clave12345", "Clave12345", null, null, null);

        Empresa e = alta.crearEmpresa(sin, "ferrecentro", new Plan(), EstadoSuscripcion.PRUEBA, null,
                LocalDate.of(2026, 12, 10), 15);

        assertNull(e.getCorreoEmpresa());
    }
}
