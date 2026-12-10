package com.proyecto.supply_core.plataforma.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.grupo.service.GrupoVinculoService;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.security.context.PlataformaActual;

/**
 * "Agregar sede" a un cliente desde la consola (spec 060, D54 = c): una sede es una empresa más del grupo del cliente.
 * Une en un solo paso lo que antes eran cuatro: alta de la empresa nueva (con su sede principal y su administrador),
 * crear el grupo si el cliente no tiene, asignar la empresa de origen y la nueva al grupo y crear al super
 * administrador cuando hace falta.
 * <p>No es transaccional (como el alta y los grupos de la 035: cada paso abre su transacción en la empresa que le
 * toca). Por eso <b>todo se valida antes de crear nada</b>; si algo falla después del alta, la sede queda creada, se
 * audita el fallo con lo que faltó y se relanza el error: la pantalla de grupos lo repara (asignar la empresa a un
 * grupo es idempotente). Nunca se borra la sede a medias.</p>
 */
@Service
public class SedeClientePlataformaService {

    private static final Logger log = LoggerFactory.getLogger(SedeClientePlataformaService.class);

    private final EmpresaPlataformaService empresaService;
    private final GrupoPlataformaService grupoService;
    private final EmpresaRepository empresaRepository;
    private final GrupoEmpresaRepository grupoRepository;
    private final UsuarioGrupoRepository usuarioGrupoRepository;
    private final GrupoVinculoService vinculoService;
    private final PlataformaAuditoriaService auditoria;

    /**
     * @param empresaService         alta de empresas de la plataforma
     * @param grupoService           grupos y super administradores (spec 035)
     * @param empresaRepository      empresas
     * @param grupoRepository        grupos
     * @param usuarioGrupoRepository super administradores
     * @param vinculoService         comprueba que el correo del super administrador esté libre en cada empresa
     * @param auditoria              auditoría global
     */
    public SedeClientePlataformaService(EmpresaPlataformaService empresaService, GrupoPlataformaService grupoService,
            EmpresaRepository empresaRepository, GrupoEmpresaRepository grupoRepository,
            UsuarioGrupoRepository usuarioGrupoRepository, GrupoVinculoService vinculoService,
            PlataformaAuditoriaService auditoria) {
        this.empresaService = empresaService;
        this.grupoService = grupoService;
        this.empresaRepository = empresaRepository;
        this.grupoRepository = grupoRepository;
        this.usuarioGrupoRepository = usuarioGrupoRepository;
        this.vinculoService = vinculoService;
        this.auditoria = auditoria;
    }

    /**
     * Agrega una sede (empresa nueva) al cliente dueño de la empresa de origen. Si el cliente no tiene grupo, lo crea
     * y mete en él a la empresa de origen y a la nueva; si ya tiene, mete la nueva. Cuando hace falta, crea al super
     * administrador del grupo; si ya tiene uno activo, queda vinculado como Dueño en la sede nueva.
     *
     * @param origenId empresa del cliente a la que se le agrega la sede
     * @param req      datos de la sede, nombre del grupo (opcional) y super administrador (si hace falta)
     * @return la sede creada, el grupo y qué se creó en este paso
     * @throws NoEncontradoException      si la empresa de origen no existe
     * @throws ParametroInvalidoException 400 {@code FALTA_SUPER_ADMIN} o {@code CONFIRMACION_NO_COINCIDE}, y las
     *                                    validaciones del alta
     * @throws NegocioException           409 {@code GRUPO_INACTIVO}, {@code GRUPO_DUPLICADO},
     *                                    {@code GRUPO_CON_SUPER_ADMIN}, {@code CORREO_DUPLICADO},
     *                                    {@code CORREO_EN_USO_EMPRESA}, {@code NIT_DUPLICADO} y las del alta
     */
    public EmpresaCambiosRequests.SedeAgregadaResponse agregar(Long origenId, EmpresaCambiosRequests.AgregarSede req) {
        Empresa origen = empresaRepository.findById(origenId)
                .orElseThrow(() -> new NoEncontradoException("Empresa", origenId));
        Long grupoActual = origen.getGrupoId();
        List<UsuarioGrupo> superActivos = List.of();
        List<Empresa> delGrupo = List.of(origen);
        if (grupoActual != null) {
            GrupoEmpresa grupo = grupoRepository.findById(grupoActual)
                    .orElseThrow(() -> new NoEncontradoException("Grupo", grupoActual));
            if (!grupo.isActivo()) {
                throw new NegocioException("GRUPO_INACTIVO", "El grupo " + grupo.getNombre() + " está inactivo");
            }
            superActivos = usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(grupoActual).stream()
                    .filter(UsuarioGrupo::isActivo).toList();
            delGrupo = empresaRepository.findByGrupoIdOrderByIdAsc(grupoActual);
        }
        String nombreGrupo = validar(origen, req, grupoActual, superActivos, delGrupo);

        Long sedeId = empresaService.crear(req.sede(),
                new EmpresaPlataformaService.NitCompartido(grupoActual, origenId)).empresa().id();

        Long grupoId = grupoActual;
        boolean grupoCreado = false;
        Long superAdminId = null;
        String paso = "grupo";
        try {
            if (grupoId == null) {
                grupoId = grupoService.crear(nombreGrupo).id();
                grupoCreado = true;
                paso = "asignar la empresa de origen al grupo";
                grupoService.asignarEmpresa(origenId, grupoId);
            }
            paso = "asignar la sede al grupo";
            grupoService.asignarEmpresa(sedeId, grupoId);
            if (req.superAdmin() != null) {
                paso = "crear al super administrador";
                superAdminId = grupoService.crearSuperAdmin(grupoId, req.superAdmin().aCrear()).id();
            }
        } catch (RuntimeException e) {
            log.error("Agregar sede: la empresa {} quedó creada pero falló el paso '{}' (origen {}, grupo {}): {}", sedeId,
                    paso, origenId, grupoId, e.getMessage(), e);
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_SEDE_AGREGAR, sedeId, false,
                    "origen=" + origenId + "; sede=" + sedeId + " creada; falló: " + paso + "; reparar en Grupos");
            throw e;
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_SEDE_AGREGAR, sedeId, true,
                "origen=" + origenId + "; sede=" + sedeId + "; grupo=" + grupoId + "; grupoCreado=" + grupoCreado
                        + "; superAdmin=" + (req.superAdmin() == null ? "ninguno"
                                : req.superAdmin().correo().trim().toLowerCase(Locale.ROOT)));
        return new EmpresaCambiosRequests.SedeAgregadaResponse(empresaService.obtener(sedeId), grupoId, grupoCreado,
                superAdminId);
    }

    /**
     * Valida todo lo que depende del grupo y del super administrador antes de crear nada. NIT, plan, módulos,
     * subdominio y correo del administrador los valida el propio alta, también antes de escribir.
     *
     * @param origen       empresa de origen
     * @param req          solicitud
     * @param grupoActual  grupo de la empresa de origen ({@code null} si no tiene)
     * @param superActivos super administradores activos del grupo
     * @param delGrupo     empresas del grupo (solo la de origen si no tiene)
     * @return nombre con el que se creará el grupo ({@code null} si el cliente ya tiene uno)
     */
    private String validar(Empresa origen, EmpresaCambiosRequests.AgregarSede req, Long grupoActual,
            List<UsuarioGrupo> superActivos, List<Empresa> delGrupo) {
        EmpresaCambiosRequests.SuperAdminNuevo nuevo = req.superAdmin();
        String nombreGrupo = null;
        if (grupoActual == null) {
            if (nuevo == null) {
                throw faltaSuperAdmin("Para la segunda sede hay que crear al super administrador del grupo");
            }
            String pedido = req.grupoNombre();
            nombreGrupo = (pedido == null || pedido.isBlank() ? origen.getNombreComercial() : pedido).trim()
                    .replaceAll("\\s+", " ");
            if (grupoRepository.existsByNombreIgnoreCase(nombreGrupo)) {
                throw new NegocioException("GRUPO_DUPLICADO", "Ya existe un grupo llamado " + nombreGrupo);
            }
        } else if (superActivos.isEmpty()) {
            if (nuevo == null) {
                throw faltaSuperAdmin("El grupo no tiene un super administrador activo: hay que crearlo");
            }
        } else if (nuevo != null) {
            throw new NegocioException("GRUPO_CON_SUPER_ADMIN", "El grupo ya tiene un super administrador activo; "
                    + "otros se crean desde la pantalla de grupos");
        }
        Set<String> correosSuper = new java.util.HashSet<>();
        superActivos.forEach(u -> correosSuper.add(u.getCorreo().toLowerCase(Locale.ROOT)));
        if (nuevo != null) {
            DatosEmpresa.exigirConfirmacion(nuevo.correo(), nuevo.correoConfirmacion(), "superAdmin.correo", true);
            DatosEmpresa.exigirConfirmacion(nuevo.password(), nuevo.passwordConfirmacion(), "superAdmin.password", false);
            String correo = nuevo.correo().trim().toLowerCase(Locale.ROOT);
            if (usuarioGrupoRepository.existsByCorreoIgnoreCase(correo)) {
                throw new NegocioException("CORREO_DUPLICADO", "Ya existe un super administrador con el correo " + correo);
            }
            List<Empresa> empresas = new ArrayList<>(delGrupo);
            if (empresas.stream().noneMatch(e -> e.getId().equals(origen.getId()))) {
                empresas.add(origen);
            }
            empresas.forEach(e -> EmpresaContexto.como(e.getId(),
                    () -> vinculoService.exigirCorreoLibre(null, e.getId(), correo)));
            correosSuper.add(correo);
        }
        String correoAdminSede = req.sede().adminCorreo().trim().toLowerCase(Locale.ROOT);
        if (correosSuper.contains(correoAdminSede)) {
            throw new NegocioException("CORREO_EN_USO_EMPRESA", "Ese correo es del super administrador del grupo; "
                    + "el administrador de la sede necesita otro");
        }
        return nombreGrupo;
    }

    /**
     * @param mensaje texto del error
     * @return error 400 {@code FALTA_SUPER_ADMIN}
     */
    private static ParametroInvalidoException faltaSuperAdmin(String mensaje) {
        return new ParametroInvalidoException("FALTA_SUPER_ADMIN", mensaje);
    }

}
