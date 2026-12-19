package com.proyecto.supply_core.grupo.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.DuenoVinculos.SedeDeDueno;
import com.proyecto.supply_core.plataforma.service.AccesoEmpresaService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.dto.ElegirSedeRequest;
import com.proyecto.supply_core.security.dto.LoginResponse;
import com.proyecto.supply_core.security.dto.SedeDuenoResponse;
import com.proyecto.supply_core.security.jwt.EleccionSede;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.security.service.AuthService;

/**
 * Las sedes de un dueño (spec 065): entrar a una después de autenticarse, escoger entre varias y cambiar de sede sin
 * volver a escribir la clave. Cada sesión sigue siendo de <b>una</b> empresa; este servicio solo abre la sesión normal de
 * la sede (JWT de 15 minutos y refresh rotativo) para el usuario interno del dueño en ella.
 * <p>No es transaccional a propósito: recorre sedes con {@code EmpresaContexto.como} y, con
 * {@code open-in-view: false}, una transacción abierta se queda en la empresa con la que nació. Las sedes salen siempre
 * de la cuenta ya autenticada (comprobante o sesión), nunca de un id del request sin comprobar el vínculo.</p>
 */
@Service
public class DuenoSedesService {

    /** Mismo mensaje para una sede que no existe, que es de otro dueño o a la que no hay vínculo activo. */
    static final String SEDE_NO_EXISTE = "La empresa indicada no existe";
    /** Mensaje de un comprobante vencido, alterado o de una cuenta que ya no sirve. */
    static final String COMPROBANTE_INVALIDO = "Token inválido";

    private final DuenoVinculos vinculos;
    private final UsuarioGrupoRepository cuentaRepository;
    private final GrupoEmpresaRepository grupoRepository;
    private final JwtUtil jwtUtil;
    private final AuthService authService;

    /**
     * @param vinculos         sedes y vínculos del dueño
     * @param cuentaRepository cuentas de dueño
     * @param grupoRepository  grupos
     * @param jwtUtil          comprobante de elección de sede
     * @param authService      abre la sesión normal de una sede y cierra la anterior
     */
    public DuenoSedesService(DuenoVinculos vinculos, UsuarioGrupoRepository cuentaRepository,
            GrupoEmpresaRepository grupoRepository, JwtUtil jwtUtil, AuthService authService) {
        this.vinculos = vinculos;
        this.cuentaRepository = cuentaRepository;
        this.grupoRepository = grupoRepository;
        this.jwtUtil = jwtUtil;
        this.authService = authService;
    }

    /**
     * Abre la sesión de una cuenta de dueño que ya acertó su clave (y su segundo factor): con una sola sede entra directo;
     * con varias entrega el comprobante y la lista para que escoja.
     *
     * @param usuarioGrupoId cuenta de dueño autenticada (nunca un id del request)
     * @return sesión de la sede, o comprobante y sedes si hay varias
     * @throws AccesoDenegadoException si ninguna sede deja entrar (suscripción suspendida o cancelada)
     */
    public LoginResponse abrir(Long usuarioGrupoId) {
        List<SedeDeDueno> sedes = vinculos.sedes(usuarioGrupoId).stream().filter(SedeDeDueno::permiteEntrar).toList();
        if (sedes.isEmpty()) {
            throw new AccesoDenegadoException(AccesoEmpresaService.CODIGO_SUSPENDIDA,
                    AccesoEmpresaService.MENSAJE_SUSPENDIDA);
        }
        if (sedes.size() == 1) {
            return entrar(usuarioGrupoId, sedes.get(0));
        }
        UsuarioGrupo cuenta = cuentaRepository.findById(usuarioGrupoId)
                .orElseThrow(() -> new NoAutenticadoException(COMPROBANTE_INVALIDO));
        return LoginResponse.conEleccion(jwtUtil.generarEleccionSede(usuarioGrupoId, cuenta.getVersionSesion()),
                aRespuesta(sedes));
    }

    /**
     * Canjea el comprobante por la sesión de la sede escogida.
     *
     * @param req comprobante y sede
     * @return sesión de la sede, igual que un login normal
     * @throws NoAutenticadoException si el comprobante venció, está alterado o la cuenta ya no sirve (clave cambiada,
     *                                desactivada o grupo inactivo)
     * @throws NoEncontradoException  si la sede no es de la cuenta, no tiene vínculo activo o su suscripción no deja entrar
     */
    public LoginResponse elegir(ElegirSedeRequest req) {
        EleccionSede e = jwtUtil.validarEleccionSede(req.comprobante());
        UsuarioGrupo cuenta = cuentaRepository.findById(e.usuarioGrupoId()).orElse(null);
        if (cuenta == null || !cuentaVigente(cuenta) || cuenta.getVersionSesion() != e.versionSesion()) {
            throw new NoAutenticadoException(COMPROBANTE_INVALIDO);
        }
        SedeDeDueno sede = vinculos.sedes(cuenta.getId()).stream()
                .filter(s -> s.empresaId().equals(req.empresaId()) && s.permiteEntrar()).findFirst()
                .orElseThrow(() -> new NoEncontradoException(SEDE_NO_EXISTE));
        return entrar(cuenta.getId(), sede);
    }

    /**
     * Sedes de la cuenta de dueño de la sesión a las que puede entrar hoy (para la barra y el tablero).
     *
     * @return sedes con vínculo activo y suscripción que deja entrar, la más antigua primero
     * @throws NoEncontradoException si el usuario de la sesión no es un dueño vigente
     */
    public List<SedeDuenoResponse> misSedes() {
        return aRespuesta(sedesDeLaSesion());
    }

    /**
     * Cambia de sede: abre la sesión de otra sede del mismo dueño sin pedir la clave y cierra la sesión actual (su
     * refresh token). Si algo falla la sesión actual queda como estaba.
     *
     * @param empresaId          sede a la que cambia (distinta de la actual)
     * @param refreshTokenActual refresh token de la sesión que se deja
     * @return sesión de la sede nueva
     * @throws NoEncontradoException si el usuario no es dueño vigente o la sede no está en su lista
     */
    public LoginResponse cambiar(Long empresaId, String refreshTokenActual) {
        UsuarioAutenticado sesion = SesionActual.usuario();
        Long actual = EmpresaContexto.requerida();
        Long cuenta = cuentaVigenteDeLaSesion();
        SedeDeDueno sede = sedesDeLaSesion().stream()
                .filter(s -> s.empresaId().equals(empresaId) && !s.empresaId().equals(actual)).findFirst()
                .orElseThrow(() -> new NoEncontradoException(SEDE_NO_EXISTE));
        LoginResponse nueva = entrar(cuenta, sede);
        authService.cerrarSesion(refreshTokenActual, sesion.id());
        return nueva;
    }

    /**
     * Abre la sesión de una sede dentro de su empresa (audita {@code GRUPO_ENTRAR} y revisa usuario activo, rol y
     * suscripción).
     *
     * @param cuenta cuenta de dueño
     * @param sede   sede a la que entra
     * @return sesión de la sede
     */
    private LoginResponse entrar(Long cuenta, SedeDeDueno sede) {
        return EmpresaContexto.como(sede.empresaId(), () -> authService.iniciarSesionDeGrupo(sede.usuarioId(), cuenta));
    }

    /**
     * Sedes entrables de la cuenta del usuario de la sesión.
     *
     * @return sedes con vínculo activo y suscripción que deja entrar
     */
    private List<SedeDeDueno> sedesDeLaSesion() {
        Long cuenta = cuentaVigenteDeLaSesion();
        return vinculos.sedes(cuenta).stream().filter(SedeDeDueno::permiteEntrar).toList();
    }

    /**
     * Cuenta de dueño del usuario de la sesión, exigiendo que ella y su grupo estén activos.
     *
     * @return id de la cuenta
     * @throws NoEncontradoException si no hay vínculo o la cuenta o su grupo no están activos
     */
    private Long cuentaVigenteDeLaSesion() {
        UsuarioAutenticado sesion = SesionActual.usuario();
        Long cuentaId = vinculos.cuentaDe(sesion.id(), EmpresaContexto.requerida())
                .orElseThrow(() -> new NoEncontradoException(SEDE_NO_EXISTE));
        UsuarioGrupo cuenta = cuentaRepository.findById(cuentaId).filter(this::cuentaVigente)
                .orElseThrow(() -> new NoEncontradoException(SEDE_NO_EXISTE));
        return cuenta.getId();
    }

    /**
     * Indica si la cuenta y su grupo están activos.
     *
     * @param cuenta cuenta de dueño
     * @return {@code true} si ambos están activos
     */
    private boolean cuentaVigente(UsuarioGrupo cuenta) {
        return cuenta.isActivo() && grupoRepository.findById(cuenta.getGrupoId()).map(GrupoEmpresa::isActivo).orElse(false);
    }

    /**
     * Convierte las sedes a su forma de respuesta.
     *
     * @param sedes sedes del dueño
     * @return id, nombre y estado de cada una
     */
    private static List<SedeDuenoResponse> aRespuesta(List<SedeDeDueno> sedes) {
        return sedes.stream().map(s -> new SedeDuenoResponse(s.empresaId(), s.nombreComercial(),
                s.estado() == null ? null : s.estado().name())).toList();
    }
}
