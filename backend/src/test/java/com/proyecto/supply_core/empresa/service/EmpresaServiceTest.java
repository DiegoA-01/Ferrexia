package com.proyecto.supply_core.empresa.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.dto.EmpresaRequest;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/** Edición de los datos de la empresa y su perfil comercial (spec 062, D58). */
class EmpresaServiceTest {

    private final EmpresaRepository repo = mock(EmpresaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final EmpresaService service = new EmpresaService(repo, auditoria);
    private Empresa empresa;

    @BeforeEach
    void preparar() {
        empresa = new Empresa();
        empresa.setId(1L);
        empresa.setRazonSocial("Ferretería El Tornillo S.A.S.");
        empresa.setNombreComercial("El Tornillo");
        empresa.setNit("900123456-7");
        empresa.setMonedaBase("COP");
        when(repo.findById(1L)).thenReturn(Optional.of(empresa));
        EmpresaContexto.fijar(1L);
    }

    @AfterEach
    void limpiar() {
        EmpresaContexto.limpiar();
    }

    private static EmpresaRequest pedido(String pie) {
        return new EmpresaRequest("  Tornillos del Norte ", "300 123 4567", "", " Lun a Sáb 8-6 ", pie, "Calle 1", "cop",
                null, null, null, null, null, null, null, null, null);
    }

    @Test
    void actualizaElPerfilYNoTocaRazonSocialNiNit() {
        EmpresaResponse r = service.actualizar(pedido("Gracias por su compra"));

        assertEquals("Tornillos del Norte", r.nombreComercial());
        assertEquals("300 123 4567", r.telefonoPrincipal());
        assertNull(r.telefonoSecundario());
        assertEquals("Lun a Sáb 8-6", r.horarioAtencion());
        assertEquals("Gracias por su compra", r.pieFactura());
        assertEquals("Ferretería El Tornillo S.A.S.", r.razonSocial());
        assertEquals("900123456-7", r.nit());
        assertEquals(false, r.tieneLogo());
        verify(auditoria).exito(eq(AccionAuditoria.EMPRESA_EDITAR), eq(EntidadAuditada.EMPRESA), eq(1L),
                contains("nombreComercial=Tornillos del Norte"));
    }

    @Test
    void unPieDeSieteLineasSeRechaza() {
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class,
                () -> service.actualizar(pedido("1\n2\n3\n4\n5\n6\n7")));
        assertEquals("PIE_DEMASIADO_LARGO", e.getCodigo());
    }

    @Test
    void unPieDeSeisLineasSePermiteYSeConservanLosSaltos() {
        EmpresaResponse r = service.actualizar(pedido("1\n2\n3\n4\n5\n6"));
        assertEquals("1\n2\n3\n4\n5\n6", r.pieFactura());
    }

    @Test
    void laRespuestaMarcaTieneLogoSinExponerLaClave() {
        empresa.setLogoClave("2026/abc.png");
        EmpresaResponse r = service.actualizar(pedido(null));
        assertEquals(true, r.tieneLogo());
        assertEquals(false, r.toString().contains("abc.png"));
        verify(auditoria).exito(eq(AccionAuditoria.EMPRESA_EDITAR), eq(EntidadAuditada.EMPRESA), eq(1L), anyString());
    }
}
