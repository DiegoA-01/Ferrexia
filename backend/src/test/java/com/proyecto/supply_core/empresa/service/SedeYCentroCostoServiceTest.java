package com.proyecto.supply_core.empresa.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.proyecto.supply_core.common.tenant.EmpresaDePrueba;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.empresa.dto.CentroCostoRequest;
import com.proyecto.supply_core.empresa.dto.CentroCostoUpdateRequest;
import com.proyecto.supply_core.empresa.dto.SedeRequest;
import com.proyecto.supply_core.empresa.entity.CentroCosto;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.CentroCostoRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;

@ExtendWith(EmpresaDePrueba.class)
class SedeYCentroCostoServiceTest {

    private final SedeRepository sedes = mock(SedeRepository.class);
    private final CentroCostoRepository centros = mock(CentroCostoRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final SedeService sedeService = new SedeService(sedes, auditoria);
    private final CentroCostoService centroService = new CentroCostoService(centros, auditoria);

    /** Editar una sede con el nombre de otra se rechaza (crear y cambiar estado ya no existen, spec 060). */
    @Test
    void sedeConNombreRepetidoSeRechazaEnLaEdicion() {
        Sede s = new Sede();
        s.setId(2L);
        s.setNombre("Norte");
        when(sedes.findById(2L)).thenReturn(Optional.of(s));
        when(sedes.existsByEmpresaIdAndNombreIgnoreCaseAndIdNot(1L, "Principal", 2L)).thenReturn(true);
        assertThrows(NegocioException.class,
                () -> sedeService.actualizar(2L, new SedeRequest("Principal", null, null)));
        verifyNoInteractions(auditoria);
    }

    /** La edición limpia los espacios y vacía la dirección o el enlace en blanco. */
    @Test
    void sedeSeEditaYLimpiaLosDatos() {
        Sede s = new Sede();
        s.setId(1L);
        s.setNombre("Principal");
        when(sedes.findById(1L)).thenReturn(Optional.of(s));

        var r = sedeService.actualizar(1L, new SedeRequest(" Bodega Norte ", "  ", "  https://maps.app.goo.gl/AbC123 "));
        assertEquals("Bodega Norte", r.nombre());
        assertEquals(null, r.direccion());
        assertEquals("https://maps.app.goo.gl/AbC123", r.enlaceMapa());   // spec 020: el enlace se guarda sin espacios

        var sinEnlace = sedeService.actualizar(1L, new SedeRequest("Sur", null, "   "));
        assertEquals(null, sinEnlace.enlaceMapa());
        assertTrue(sinEnlace.activo());
    }

    @Test
    void centroCostoGuardaElCodigoEnMayusculas() {
        when(centros.save(any())).thenAnswer(inv -> {
            CentroCosto c = inv.getArgument(0);
            c.setId(1L);
            return c;
        });
        assertEquals("ADM-01", centroService.crear(new CentroCostoRequest(" adm-01 ", "Administración")).codigo());
    }

    @Test
    void editarCentroConCodigoDeOtroSeRechaza() {
        CentroCosto c = new CentroCosto();
        c.setId(1L);
        c.setCodigo("ADM-01");
        when(centros.findById(1L)).thenReturn(Optional.of(c));
        when(centros.existsByCodigoIgnoreCaseAndIdNot("VEN-01", 1L)).thenReturn(true);

        assertEquals("CODIGO_DUPLICADO", assertThrows(NegocioException.class,
                () -> centroService.actualizar(1L, new CentroCostoUpdateRequest("ven-01", "Ventas"))).getCodigo());
    }
}
