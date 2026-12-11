package com.proyecto.supply_core.proveedor.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import com.proyecto.supply_core.catalogo.dto.CategoriaResponse;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;

/**
 * Proveedor tal como lo ve la API.
 *
 * @param id             id
 * @param razonSocial    nombre legal
 * @param nit            NIT
 * @param correoContacto correo de contacto
 * @param telefono       teléfono
 * @param direccion      dirección
 * @param scoreActual    puntaje acumulado o {@code null}
 * @param estado         estado actual
 * @param motivoEstado   motivo del rechazo o la suspensión
 * @param categorias     categorías que puede cotizar
 * @param creadoEn       fecha de registro
 * @param revisadoEn     fecha de la última revisión
 * @param eliminadoEn    cuándo se eliminó (spec 046) o {@code null} si está vigente
 * @param eliminadoPor   nombre de quien lo eliminó o {@code null}
 * @param enObservacionDesde  desde cuándo está en observación (spec 059) o {@code null}; interno, nunca llega al proveedor
 * @param enObservacionMotivo por qué quedó en observación o {@code null}; interno
 * @param percepcion          percepción de la empresa sobre el proveedor (spec 059) o {@code null}; interna
 */
public record ProveedorResponse(
        Long id,
        String razonSocial,
        String nit,
        String correoContacto,
        String telefono,
        String direccion,
        BigDecimal scoreActual,
        EstadoProveedor estado,
        String motivoEstado,
        List<CategoriaResponse> categorias,
        LocalDateTime creadoEn,
        LocalDateTime revisadoEn,
        LocalDateTime eliminadoEn,
        String eliminadoPor,
        LocalDateTime enObservacionDesde,
        String enObservacionMotivo,
        PercepcionProveedor percepcion) {

    /**
     * Crea la respuesta sin los datos internos de la spec 059 (observación y percepción).
     *
     * @param id             id
     * @param razonSocial    nombre legal
     * @param nit            NIT
     * @param correoContacto correo de contacto
     * @param telefono       teléfono
     * @param direccion      dirección
     * @param scoreActual    puntaje acumulado o {@code null}
     * @param estado         estado actual
     * @param motivoEstado   motivo del rechazo o la suspensión
     * @param categorias     categorías que puede cotizar
     * @param creadoEn       fecha de registro
     * @param revisadoEn     fecha de la última revisión
     * @param eliminadoEn    cuándo se eliminó o {@code null}
     * @param eliminadoPor   nombre de quien lo eliminó o {@code null}
     */
    public ProveedorResponse(Long id, String razonSocial, String nit, String correoContacto, String telefono,
            String direccion, BigDecimal scoreActual, EstadoProveedor estado, String motivoEstado,
            List<CategoriaResponse> categorias, LocalDateTime creadoEn, LocalDateTime revisadoEn,
            LocalDateTime eliminadoEn, String eliminadoPor) {
        this(id, razonSocial, nit, correoContacto, telefono, direccion, scoreActual, estado, motivoEstado, categorias,
                creadoEn, revisadoEn, eliminadoEn, eliminadoPor, null, null, null);
    }

    /**
     * La misma respuesta sin la observación ni la percepción: es lo que ve el propio proveedor en su portal.
     *
     * @return copia sin datos internos
     */
    public ProveedorResponse sinDatosInternos() {
        return new ProveedorResponse(id, razonSocial, nit, correoContacto, telefono, direccion, scoreActual, estado,
                motivoEstado, categorias, creadoEn, revisadoEn, eliminadoEn, eliminadoPor);
    }

    /**
     * Convierte la entidad en DTO (categorías ordenadas por nombre).
     *
     * @param p proveedor con categorías cargadas
     * @return DTO
     */
    public static ProveedorResponse of(Proveedor p) {
        List<CategoriaResponse> categorias = p.getCategorias().stream().map(CategoriaResponse::of)
                .sorted(Comparator.comparing(CategoriaResponse::nombre)).toList();
        return new ProveedorResponse(p.getId(), p.getRazonSocial(), p.getNit(), p.getCorreoContacto(),
                p.getTelefono(), p.getDireccion(), p.getScoreActual(), p.getEstado(), p.getMotivoEstado(),
                categorias, p.getCreadoEn(), p.getRevisadoEn(), p.getEliminadoEn(),
                p.getEliminadoPor() == null ? null : p.getEliminadoPor().getNombreCompleto(),
                p.getEnObservacionDesde(), p.getEnObservacionMotivo(), p.getPercepcion());
    }
}
