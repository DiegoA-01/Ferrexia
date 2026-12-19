package com.proyecto.supply_core.usuario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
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
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.service.PermisosService;
import com.proyecto.supply_core.usuario.dto.AjustePermisosRequest;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.PermisoRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Los permisos sueltos del usuario interno de un dueño no se tocan desde la empresa (spec 065, punto 22). */
class UsuarioPermisoServiceDuenoTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PermisoRepository permisos = mock(PermisoRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final UsuarioPermisoService service = new UsuarioPermisoService(usuarios, permisos, mock(PermisosService.class),
            auditoria, mock(JdbcTemplate.class), mock(CentroCostoUsuario.class));

    @BeforeEach
    void setUp() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(1L, "admin@x.com", "Admin", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void cambiarLosPermisosDelUsuarioDeUnDuenoDa409YNoEscribeNada() {
        Usuario interno = new Usuario();
        interno.setId(6L);
        when(usuarios.findWithRolesById(6L)).thenReturn(Optional.of(interno));
        when(usuarios.contarVinculosDeGrupo(6L)).thenReturn(1L);

        var e = assertThrows(NegocioException.class, () -> service.cambiar(6L,
                new AjustePermisosRequest(List.of(new AjustePermisosRequest.Ajuste("COMPRAS_VER", true)))));

        assertEquals("USUARIO_DE_GRUPO", e.getCodigo());
        verify(usuarios, never()).save(any());
        verifyNoInteractions(auditoria);
    }

    @Test
    void elUsuarioDeOtraEmpresaDa404AntesQueElConflicto() {
        when(usuarios.findWithRolesById(7L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, () -> service.cambiar(7L,
                new AjustePermisosRequest(List.of(new AjustePermisosRequest.Ajuste("COMPRAS_VER", true)))));
        verify(usuarios, never()).contarVinculosDeGrupo(7L);
    }
}
