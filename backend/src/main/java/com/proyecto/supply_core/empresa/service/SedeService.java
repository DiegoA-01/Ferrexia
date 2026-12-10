package com.proyecto.supply_core.empresa.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.dto.SedeRequest;
import com.proyecto.supply_core.empresa.dto.SedeResponse;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.SedeRepository;

/**
 * Administración de la sede física de la empresa. Nombre único por empresa. Desde la spec 060 (D54 = c) el administrador
 * no crea, activa ni desactiva sedes: cada sede se contrata aparte y la abre la plataforma (alta de la empresa, que crea
 * la "Sede principal"); aquí solo se consultan y se editan nombre, dirección y enlace de mapa.
 */
@Service
public class SedeService {

    private final SedeRepository sedeRepository;
    private final AuditoriaService auditoriaService;

    /**
     * @param sedeRepository   acceso a sedes
     * @param auditoriaService registro de cambios
     */
    public SedeService(SedeRepository sedeRepository, AuditoriaService auditoriaService) {
        this.sedeRepository = sedeRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Lista las sedes.
     *
     * @param activo filtro por estado ({@code null} = todas)
     * @return sedes ordenadas por nombre
     */
    @Transactional(readOnly = true)
    public List<SedeResponse> listar(Boolean activo) {
        List<Sede> sedes = activo == null
                ? sedeRepository.findByEmpresaIdOrderByNombreAsc(EmpresaContexto.requerida())
                : sedeRepository.findByEmpresaIdAndActivoOrderByNombreAsc(EmpresaContexto.requerida(), activo);
        return sedes.stream().map(SedeResponse::of).toList();
    }

    /**
     * Detalle de una sede.
     *
     * @param id id de la sede
     * @return sede
     * @throws NoEncontradoException si no existe
     */
    @Transactional(readOnly = true)
    public SedeResponse obtener(Long id) {
        return SedeResponse.of(buscar(id));
    }

    /**
     * Edita una sede.
     *
     * @param id  sede a editar
     * @param req datos validados
     * @return sede actualizada
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si otra sede ya usa el nombre
     */
    @Transactional
    public SedeResponse actualizar(Long id, SedeRequest req) {
        Sede s = buscar(id);
        String nombre = req.nombre().trim();
        if (sedeRepository.existsByEmpresaIdAndNombreIgnoreCaseAndIdNot(EmpresaContexto.requerida(), nombre, id)) {
            throw new NegocioException("NOMBRE_DUPLICADO", "Ya existe una sede llamada " + nombre);
        }
        String antes = s.getNombre();
        aplicar(s, req);
        auditoriaService.exito(AccionAuditoria.SEDE_EDITAR, EntidadAuditada.SEDE, id,
                "nombre: " + antes + " -> " + s.getNombre());
        return SedeResponse.of(s);
    }

    /**
     * Copia los datos del request a la entidad.
     *
     * @param s   sede destino
     * @param req datos validados
     */
    private static void aplicar(Sede s, SedeRequest req) {
        s.setNombre(req.nombre().trim());
        s.setDireccion(req.direccion() == null || req.direccion().isBlank() ? null : req.direccion().trim());
        // Spec 020: latitud y longitud ya no llegan; las que tuviera la sede se conservan tal cual en la base.
        s.setEnlaceMapa(req.enlaceMapa() == null || req.enlaceMapa().isBlank() ? null : req.enlaceMapa().trim());
    }

    /**
     * Busca la sede.
     *
     * @param id id
     * @return entidad
     * @throws NoEncontradoException si no existe
     */
    private Sede buscar(Long id) {
        return sedeRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Sede", id));
    }
}
