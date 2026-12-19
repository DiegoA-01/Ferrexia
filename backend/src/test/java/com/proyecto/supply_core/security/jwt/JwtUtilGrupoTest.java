package com.proyecto.supply_core.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Los desafíos del dueño, el comprobante de elección de sede, los tokens de una empresa y los de la plataforma no se
 * pueden confundir (specs 035 y 065). El token de grupo ya no existe (D73).
 */
class JwtUtilGrupoTest {

    private final JwtUtil jwt = new JwtUtil(new JwtProperties("clave-de-prueba-de-al-menos-32-caracteres!!", 15));

    @Test
    void elDesafioDeMfaDelDuenoNoEsUnaSesionNiSirveEnOtroLado() {
        String desafio = jwt.generarDesafioMfaGrupo(7L);

        assertEquals(7L, jwt.validarDesafioMfaGrupo(desafio));
        assertThrows(NoAutenticadoException.class, () -> jwt.validar(desafio));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarPlataforma(desafio));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfa(desafio));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaEmpresa(desafio));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(desafio));
    }

    @Test
    void elDesafioDeLaPlataformaYElDeUnaEmpresaNoSirvenComoDesafioDelDueno() {
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo(jwt.generarDesafioMfa(3L)));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo(jwt.generarDesafioMfaEmpresa(3L, 1L)));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo(jwt.generarEleccionSede(3L, 0)));
    }

    @Test
    void unTokenAlteradoOBasuraSeRechaza() {
        String token = jwt.generarDesafioMfaGrupo(7L);

        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo(token + "x"));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo("basura"));
    }

    @Test
    void unTokenViejoDeGrupoConGrpYSinEmpresaYaNoPasaPorNingunValidador() {
        // el JwtUtil ya no emite el token de grupo; uno viejo (sin emp) no sirve en ninguna zona
        String sinEmpresa = jwt.generarEleccionSede(7L, 0);

        assertThrows(NoAutenticadoException.class, () -> jwt.validar(sinEmpresa));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarPlataforma(sinEmpresa));
    }

    // ------------------------------------------------------------------ comprobante de elección de sede (spec 065)

    @Test
    void elComprobanteDeEleccionDeSedeLlevaLaCuentaYSuVersionDeSesion() {
        String comprobante = jwt.generarEleccionSede(7L, 3);

        EleccionSede e = jwt.validarEleccionSede(comprobante);

        assertEquals(7L, e.usuarioGrupoId());
        assertEquals(3, e.versionSesion());
    }

    @Test
    void elComprobanteNoSirveComoSesionDePlataformaNiComoDesafio() {
        String comprobante = jwt.generarEleccionSede(7L, 0);

        assertThrows(NoAutenticadoException.class, () -> jwt.validar(comprobante));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarPlataforma(comprobante));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfa(comprobante));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaEmpresa(comprobante));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarDesafioMfaGrupo(comprobante));
        assertFalse(jwt.esDesafioDueno(comprobante));
    }

    @Test
    void unaSesionUnTokenDePlataformaOUnDesafioNoPasanComoComprobante() {
        String deEmpresa = jwt.generar(new UsuarioAutenticado(5L, "ana@demo.com", "Ana", Set.of("ADMIN_SISTEMA"), null, 1L), 2);
        String dePlataforma = jwt.generarPlataforma(new PlataformaAutenticada(3L, "dueno@supplycore.local", "Dueño"));

        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(deEmpresa));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(dePlataforma));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(jwt.generarDesafioMfaGrupo(7L)));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(jwt.generarDesafioMfaEmpresa(7L, 1L)));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(jwt.generarDesafioMfa(7L)));
    }

    @Test
    void elComprobanteAlteradoOVencidoSeRechaza() {
        String comprobante = jwt.generarEleccionSede(7L, 0);
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede(comprobante + "x"));
        assertThrows(NoAutenticadoException.class, () -> jwt.validarEleccionSede("basura"));

        // con el reloj seis minutos después (dura cinco) ya no sirve
        Instant ahora = Instant.now();
        JwtProperties props = new JwtProperties("clave-de-prueba-de-al-menos-32-caracteres!!", 15);
        JwtUtil emisor = new JwtUtil(props, Clock.fixed(ahora, ZoneOffset.UTC));
        JwtUtil despues = new JwtUtil(props, Clock.fixed(ahora.plusSeconds(360), ZoneOffset.UTC));
        String viejo = emisor.generarEleccionSede(7L, 0);
        assertEquals(7L, emisor.validarEleccionSede(viejo).usuarioGrupoId());
        assertThrows(NoAutenticadoException.class, () -> despues.validarEleccionSede(viejo));
    }

    @Test
    void esDesafioDuenoSoloDiceQueSiParaElDesafioVigenteDelDueno() {
        assertTrue(jwt.esDesafioDueno(jwt.generarDesafioMfaGrupo(7L)));
        assertFalse(jwt.esDesafioDueno(jwt.generarDesafioMfaEmpresa(7L, 1L)));
        assertFalse(jwt.esDesafioDueno(jwt.generarDesafioMfa(7L)));
        assertFalse(jwt.esDesafioDueno("basura"));
        assertFalse(jwt.esDesafioDueno(jwt.generarDesafioMfaGrupo(7L) + "x"));

        Instant ahora = Instant.now();
        JwtProperties props = new JwtProperties("clave-de-prueba-de-al-menos-32-caracteres!!", 15);
        String viejo = new JwtUtil(props, Clock.fixed(ahora, ZoneOffset.UTC)).generarDesafioMfaGrupo(7L);
        assertFalse(new JwtUtil(props, Clock.fixed(ahora.plusSeconds(360), ZoneOffset.UTC)).esDesafioDueno(viejo));
    }
}
