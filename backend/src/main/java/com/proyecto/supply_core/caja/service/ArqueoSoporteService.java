package com.proyecto.supply_core.caja.service;

import java.time.LocalDateTime;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.SoporteArqueo;
import com.proyecto.supply_core.caja.entity.TurnoArqueoSoporte;
import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.repository.TurnoArqueoSoporteRepository;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.documento.dto.DocumentoResponse;
import com.proyecto.supply_core.documento.enums.EntidadDocumento;
import com.proyecto.supply_core.documento.enums.TipoArchivo;
import com.proyecto.supply_core.documento.service.DocumentoService;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * Soportes opcionales del arqueo (spec 066, D76): el cierre del datáfono o el reporte del banco de un medio. El archivo
 * se guarda como documento del turno y la fila {@code turno_arqueo_soporte} lo ata a su medio. Solo PDF e imágenes y
 * hasta {@value #SOPORTES_MAXIMOS} por medio y turno.
 */
@Service
public class ArqueoSoporteService {

    /** Soportes que admite cada medio en un turno, para que nadie llene el disco. */
    public static final int SOPORTES_MAXIMOS = 5;

    /** Tipos de archivo que se aceptan como soporte. */
    static final Set<TipoArchivo> TIPOS_PERMITIDOS = Set.of(TipoArchivo.PDF, TipoArchivo.PNG, TipoArchivo.JPEG, TipoArchivo.WEBP);

    private final TurnoCajaRepository turnoRepository;
    private final TurnoAcceso turnoAcceso;
    private final TurnoArqueoSoporteRepository soporteRepository;
    private final DocumentoService documentoService;
    private final AuditoriaService auditoriaService;

    /**
     * @param turnoRepository   turnos
     * @param turnoAcceso       quién opera un turno
     * @param soporteRepository soportes
     * @param documentoService  guarda el archivo
     * @param auditoriaService  registro de cada soporte
     */
    public ArqueoSoporteService(TurnoCajaRepository turnoRepository, TurnoAcceso turnoAcceso,
            TurnoArqueoSoporteRepository soporteRepository, DocumentoService documentoService,
            AuditoriaService auditoriaService) {
        this.turnoRepository = turnoRepository;
        this.turnoAcceso = turnoAcceso;
        this.soporteRepository = soporteRepository;
        this.documentoService = documentoService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Adjunta un soporte a un medio del arqueo. Se acepta con el turno abierto o en arqueo (quien puede operarlo) y con
     * el turno cerrado "Por aprobar" (su cajero o quien supervisa).
     *
     * @param turnoId turno
     * @param medio   medio de pago que respalda el archivo
     * @param archivo PDF o imagen
     * @return el soporte guardado
     * @throws NoEncontradoException   si el turno no es de la empresa
     * @throws AccesoDenegadoException si la sesión no puede operar ni supervisar el turno
     * @throws NegocioException        {@code TURNO_SIN_SOPORTES} si el turno ya no recibe soportes, o
     *                                 {@code SOPORTES_MAXIMOS} si el medio ya tiene el máximo
     */
    @Transactional
    public SoporteArqueo subir(Long turnoId, MedioPago medio, MultipartFile archivo) {
        TurnoCaja t = turnoRepository.bloquear(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        if (t.getEstado().esVigente()) {
            turnoAcceso.controlarPermiso(t);
        } else if (t.getEstado() == EstadoTurno.CERRADO && t.isRequiereAprobacion()) {
            if (TurnoAcceso.esAjeno(t) && !SesionActual.usuario().tienePermiso(Permisos.TURNO_SUPERVISAR)) {
                throw new AccesoDenegadoException("Solo el cajero del turno o un supervisor adjuntan soportes");
            }
        } else {
            throw new NegocioException("TURNO_SIN_SOPORTES", "El turno ya no recibe soportes");
        }
        if (soporteRepository.countByTurnoIdAndMedio(t.getId(), medio) >= SOPORTES_MAXIMOS) {
            throw new NegocioException("SOPORTES_MAXIMOS", "Ese medio ya tiene el máximo de soportes del turno");
        }
        DocumentoResponse doc = documentoService.subirValidado(EntidadDocumento.TURNO_CAJA, t.getId(), archivo, TIPOS_PERMITIDOS);
        TurnoArqueoSoporte s = new TurnoArqueoSoporte();
        s.setTurnoId(t.getId());
        s.setMedio(medio);
        s.setDocumentoId(doc.id());
        s.setSubidoPorUsuarioId(SesionActual.usuario().id());
        s.setCreadoEn(LocalDateTime.now());
        soporteRepository.save(s);
        auditoriaService.exito(AccionAuditoria.TURNO_ARQUEO_SOPORTE, EntidadAuditada.TURNO_CAJA, t.getId(),
                "medio=" + medio + "; documento=" + doc.id() + TurnoAcceso.notaAjeno(t));
        return new SoporteArqueo(s.getId(), medio, doc.id(), doc.nombreArchivo(), SesionActual.usuario().nombre(),
                s.getCreadoEn());
    }
}
