package com.proyecto.supply_core.proveedor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.service.DocumentosAbiertosService;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.dto.MotivoRequest;
import com.proyecto.supply_core.proveedor.dto.ProveedorResponse;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Spec 046: eliminar y restaurar proveedores (borrado lógico) y que un eliminado no opere. */
class ProveedorEliminarTest {

    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final DocumentosAbiertosService documentos = mock(DocumentosAbiertosService.class);
    private final com.proyecto.supply_core.security.service.SesionUsuarioService sesiones =
            mock(com.proyecto.supply_core.security.service.SesionUsuarioService.class);
    private final ProveedorService service = new ProveedorService(proveedores, mock(CategoriaProductoRepository.class),
            usuarios, mock(RolRepository.class), new BCryptPasswordEncoder(4), auditoria,
            mock(NotificacionService.class), documentos, sesiones);

    private Usuario yo;
    private Usuario portal;
    private Proveedor p;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "compras@x.com", "Compras", Set.of("ADMIN_COMPRAS"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        yo = new Usuario();
        yo.setId(3L);
        yo.setNombreCompleto("Compras");
        when(usuarios.getReferenceById(3L)).thenReturn(yo);
        portal = new Usuario();
        portal.setActivo(true);
        when(usuarios.findByProveedorId(40L)).thenReturn(List.of(portal));
        p = new Proveedor();
        p.setId(40L);
        p.setRazonSocial("Tech SAS");
        p.setNit("900123456-7");
        p.setEstado(EstadoProveedor.HABILITADO);
        when(proveedores.findWithCategoriasById(40L)).thenReturn(Optional.of(p));
        when(documentos.deProveedor(40L)).thenReturn(List.of());
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void eliminaMarcaDesactivaSusUsuariosYNoCambiaElEstado() {
        ProveedorResponse r = service.eliminar(40L);

        assertNotNull(p.getEliminadoEn());
        assertEquals(yo, p.getEliminadoPor());
        assertEquals(EstadoProveedor.HABILITADO, p.getEstado());
        assertFalse(portal.isActivo());
        verify(sesiones).revocarSesiones(portal);
        assertNotNull(r.eliminadoEn());
        assertEquals("Compras", r.eliminadoPor());
        verify(auditoria).exito(eq(AccionAuditoria.PROVEEDOR_ELIMINAR), eq(EntidadAuditada.PROVEEDOR), eq(40L),
                org.mockito.ArgumentMatchers.contains("900123456-7"));
    }

    @Test
    void conDocumentosAbiertosNoSeEliminaYSeDiceCuales() {
        when(documentos.deProveedor(40L)).thenReturn(List.of("Orden OC-0001", "RFQ RFQ-0002", "Factura F-9"));

        NegocioException ex = assertThrows(NegocioException.class, () -> service.eliminar(40L));

        assertEquals("PROVEEDOR_CON_DOCUMENTOS_ABIERTOS", ex.getCodigo());
        assertTrue(ex.getMessage().contains("Orden OC-0001") && ex.getMessage().contains("Factura F-9"));
        assertNull(p.getEliminadoEn());
        assertTrue(portal.isActivo());
        verify(sesiones, never()).revocarSesiones(any());
        verify(auditoria, never()).exito(any(), any(), any(), anyString());
    }

    @Test
    void yaEliminadoDaConflicto() {
        p.setEliminadoEn(LocalDateTime.now());

        assertEquals("PROVEEDOR_YA_ELIMINADO",
                assertThrows(NegocioException.class, () -> service.eliminar(40L)).getCodigo());
    }

    @Test
    void unProveedorDeOtraEmpresaNoSeEncuentra() {
        when(proveedores.findWithCategoriasById(99L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, () -> service.eliminar(99L));
        assertThrows(NoEncontradoException.class, () -> service.restaurar(99L));
    }

    @Test
    void restaurarHabilitadoReactivaSusUsuarios() {
        p.setEliminadoEn(LocalDateTime.now());
        p.setEliminadoPor(yo);
        portal.setActivo(false);

        service.restaurar(40L);

        assertNull(p.getEliminadoEn());
        assertNull(p.getEliminadoPor());
        assertTrue(portal.isActivo());
        verify(auditoria).exito(eq(AccionAuditoria.PROVEEDOR_RESTAURAR), eq(EntidadAuditada.PROVEEDOR), eq(40L),
                anyString());
    }

    @Test
    void restaurarUnoSuspendidoNoReactivaSusUsuarios() {
        p.setEstado(EstadoProveedor.SUSPENDIDO);
        p.setEliminadoEn(LocalDateTime.now());
        portal.setActivo(false);

        service.restaurar(40L);

        assertNull(p.getEliminadoEn());
        assertFalse(portal.isActivo());
    }

    @Test
    void restaurarUnoQueNoEstaEliminadoDaConflicto() {
        assertEquals("PROVEEDOR_NO_ELIMINADO",
                assertThrows(NegocioException.class, () -> service.restaurar(40L)).getCodigo());
    }

    @Test
    void siOtroProveedorVigenteTomoElNitNoSeRestaura() {
        p.setEliminadoEn(LocalDateTime.now());
        when(proveedores.existsByNitIgnoreCaseAndIdNot("900123456-7", 40L)).thenReturn(true);

        assertEquals("NIT_EN_USO", assertThrows(NegocioException.class, () -> service.restaurar(40L)).getCodigo());
        assertNotNull(p.getEliminadoEn());
    }

    @Test
    void unEliminadoNoSeEditaNiCambiaDeEstado() {
        p.setEliminadoEn(LocalDateTime.now());

        assertEquals("PROVEEDOR_ELIMINADO",
                assertThrows(NegocioException.class, () -> service.habilitar(40L)).getCodigo());
        assertEquals("PROVEEDOR_ELIMINADO", assertThrows(NegocioException.class,
                () -> service.suspender(40L, new MotivoRequest("x"))).getCodigo());
    }

    @Test
    void soloOperaUnHabilitadoYVigente() {
        assertTrue(p.puedeOperar());
        p.setEliminadoEn(LocalDateTime.now());
        assertFalse(p.puedeOperar());
        p.setEliminadoEn(null);
        p.setEstado(EstadoProveedor.SUSPENDIDO);
        assertFalse(p.puedeOperar());
    }

    @Test
    void elListadoNormalNoPideEliminadosYElFiltroSi() {
        when(proveedores.buscar(any(), any(), any(), eq(false), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(proveedores.buscar(any(), any(), any(), eq(true), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        var pagina = org.springframework.data.domain.PageRequest.of(0, 20);

        service.buscar(null, null, null, pagina);
        service.buscar(null, null, null, true, pagina);

        verify(proveedores).buscar(any(), any(), any(), eq(false), any());
        verify(proveedores).buscar(any(), any(), any(), eq(true), any());
    }
}
