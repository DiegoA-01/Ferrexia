package com.proyecto.supply_core.venta.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.repository.CajaRepository;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.empresa.service.LogoEmpresaService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.venta.dto.TiqueteResponse;
import com.proyecto.supply_core.venta.entity.Venta;
import com.proyecto.supply_core.venta.repository.VentaRepository;

/** Perfil comercial y logo en el tiquete (spec 062). */
class VentaTiqueteTest {

    private final VentaRepository ventas = mock(VentaRepository.class);
    private final CajaRepository cajas = mock(CajaRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final LogoEmpresaService logo = mock(LogoEmpresaService.class);
    private VentaService service;
    private Empresa empresa;

    @BeforeEach
    void preparar() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "dueno@x.com", "Dueño", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        EmpresaContexto.fijar(1L);

        service = spy(new VentaService(ventas, null, null, cajas, null, null, null, null, null, null, null, null, null,
                null, null, null, null, mock(AuditoriaService.class), mock(JdbcTemplate.class), empresas, null, null,
                null, null, null, null, logo));
        doReturn(null).when(service).respuesta(any());

        Venta v = new Venta();
        v.setId(10L);
        v.setCajaId(5L);
        when(ventas.findById(10L)).thenReturn(Optional.of(v));
        when(cajas.conDetalle(5L)).thenReturn(Optional.empty());

        empresa = new Empresa();
        empresa.setId(1L);
        empresa.setRazonSocial("Ferretería SAS");
        empresa.setNombreComercial("Ferrexia");
        empresa.setHorarioAtencion("Lun a Sáb 8 a 6");
        empresa.setPieFactura("Gracias");
        when(empresas.findById(1L)).thenReturn(Optional.of(empresa));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        EmpresaContexto.limpiar();
    }

    @Test
    void mapeaElPerfilComercialYUneLosDosTelefonos() {
        empresa.setTelefonoPrincipal("601 555 0101");
        empresa.setTelefonoSecundario("300 555 0102");
        when(logo.logoDataUrl()).thenReturn("data:image/png;base64,AAAA");

        TiqueteResponse t = service.tiquete(10L);

        assertEquals("Ferrexia", t.nombreComercial());
        assertEquals("601 555 0101 · 300 555 0102", t.telefonos());
        assertEquals("Lun a Sáb 8 a 6", t.horario());
        assertEquals("Gracias", t.pieFactura());
        assertEquals("data:image/png;base64,AAAA", t.logo());
    }

    @Test
    void conUnSoloTelefonoNoPoneSeparadorNiVacios() {
        empresa.setTelefonoSecundario("300 555 0102");
        empresa.setTelefonoPrincipal("  ");

        TiqueteResponse t = service.tiquete(10L);

        assertEquals("300 555 0102", t.telefonos());
        assertNull(t.logo());
    }

    @Test
    void sinTelefonosVaNull() {
        assertNull(service.tiquete(10L).telefonos());
    }
}
