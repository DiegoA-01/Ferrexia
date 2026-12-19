package com.proyecto.supply_core.plataforma.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.security.context.PlataformaActual;

/**
 * "Agregar sede" a un cliente desde la consola (spec 060, D54; spec 065): una sede es una empresa más del grupo del
 * cliente y <b>no trae administrador</b>: el dueño ya existe (se creó al dar de alta la primera empresa) y la sede queda
 * vinculada a todos los dueños activos del grupo, que entran a ella con el mismo ingreso.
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
    private final PlataformaAuditoriaService auditoria;

    /**
     * @param empresaService         alta de empresas de la plataforma
     * @param grupoService           grupos y dueños (specs 035 y 065)
     * @param empresaRepository      empresas
     * @param grupoRepository        grupos
     * @param usuarioGrupoRepository dueños
     * @param auditoria              auditoría global
     */
    public SedeClientePlataformaService(EmpresaPlataformaService empresaService, GrupoPlataformaService grupoService,
            EmpresaRepository empresaRepository, GrupoEmpresaRepository grupoRepository,
            UsuarioGrupoRepository usuarioGrupoRepository, PlataformaAuditoriaService auditoria) {
        this.empresaService = empresaService;
        this.grupoService = grupoService;
        this.empresaRepository = empresaRepository;
        this.grupoRepository = grupoRepository;
        this.usuarioGrupoRepository = usuarioGrupoRepository;
        this.auditoria = auditoria;
    }

    /**
     * Agrega una sede (empresa nueva) al grupo del cliente dueño de la empresa de origen y la vincula a todos los dueños
     * activos del grupo. Todo se valida antes de escribir: la empresa de origen existe, tiene grupo, el grupo está activo
     * y tiene al menos un dueño activo.
     *
     * @param origenId empresa del cliente a la que se le agrega la sede
     * @param req      datos de la sede (sin administrador)
     * @return la sede creada, el grupo y los correos de los dueños a los que quedó vinculada
     * @throws NoEncontradoException si la empresa de origen no existe
     * @throws NegocioException      409 {@code SIN_DUENO} si el cliente no tiene grupo o su grupo no tiene un dueño activo
     *                               (primero se agrega el dueño en Grupos); {@code GRUPO_INACTIVO}; {@code NIT_DUPLICADO};
     *                               y las del alta (subdominio, código, plan, estado)
     */
    public EmpresaCambiosRequests.SedeAgregadaResponse agregar(Long origenId, EmpresaCambiosRequests.SedeNueva req) {
        Empresa origen = empresaRepository.findById(origenId)
                .orElseThrow(() -> new NoEncontradoException("Empresa", origenId));
        Long grupoId = origen.getGrupoId();
        if (grupoId == null) {
            throw sinDueno();
        }
        GrupoEmpresa grupo = grupoRepository.findById(grupoId)
                .orElseThrow(() -> new NoEncontradoException("Grupo", grupoId));
        if (!grupo.isActivo()) {
            throw new NegocioException("GRUPO_INACTIVO", "El grupo " + grupo.getNombre() + " está inactivo");
        }
        List<UsuarioGrupo> duenos = usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(grupoId).stream()
                .filter(UsuarioGrupo::isActivo).toList();
        if (duenos.isEmpty()) {
            throw sinDueno();
        }

        Long sedeId = empresaService.crearSede(req.aAlta(origen.getTelefonoAdmin()),
                new EmpresaPlataformaService.NitCompartido(grupoId, origenId)).empresa().id();
        try {
            // vincula a todos los dueños activos del grupo (idempotente: repetirlo repara lo que falte)
            grupoService.asignarEmpresa(sedeId, grupoId);
        } catch (RuntimeException e) {
            log.error("Agregar sede: la empresa {} quedó creada pero falló el paso 'asignar la sede al grupo' (origen {}, "
                    + "grupo {}): {}", sedeId, origenId, grupoId, e.getMessage(), e);
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_SEDE_AGREGAR, sedeId, false,
                    "origen=" + origenId + "; sede=" + sedeId + " creada; falló: asignar la sede al grupo; reparar en Grupos");
            throw e;
        }
        List<String> correos = duenos.stream().map(UsuarioGrupo::getCorreo).toList();
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_SEDE_AGREGAR, sedeId, true,
                "origen=" + origenId + "; sede=" + sedeId + "; grupo=" + grupoId + "; duenos=" + correos);
        return new EmpresaCambiosRequests.SedeAgregadaResponse(empresaService.obtener(sedeId), grupoId, correos);
    }

    /**
     * @return error 409 {@code SIN_DUENO}: no se agrega una sede a un cliente sin dueño activo
     */
    private static NegocioException sinDueno() {
        return new NegocioException("SIN_DUENO", "Primero agrega el dueño en Grupos");
    }
}
