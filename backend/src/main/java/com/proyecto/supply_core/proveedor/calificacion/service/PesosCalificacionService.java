package com.proyecto.supply_core.proveedor.calificacion.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosCalificacionResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosVigentesResponse;
import com.proyecto.supply_core.proveedor.calificacion.entity.PesosCalificacion;
import com.proyecto.supply_core.proveedor.calificacion.repository.PesosCalificacionRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Pesos para calificar proveedores por cuadrante y puntaje mínimo (spec 059, parte B; D60 y D61). Es independiente de
 * los pesos para comparar cotizaciones ({@code PesosService}), que no se tocan. Cambiar los pesos de un cuadrante no
 * recalcula el pasado (D42): cada evaluación guarda la versión que usó.
 */
@Service
public class PesosCalificacionService {

    /** Los seis pesos deben sumar esto. */
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** Pesos con que arranca cada empresa (D60): puntualidad, cantidad, calidad, precio, respuesta e incidencias. */
    static final Map<Cuadrante, PesosIndicadores> PESOS_INICIALES = pesosIniciales();

    private final PesosCalificacionRepository repository;
    private final EmpresaRepository empresaRepository;
    private final AuditoriaService auditoriaService;

    /**
     * @param repository        versiones de pesos
     * @param empresaRepository empresa (puntaje mínimo)
     * @param auditoriaService  auditoría de los cambios
     */
    public PesosCalificacionService(PesosCalificacionRepository repository, EmpresaRepository empresaRepository,
            AuditoriaService auditoriaService) {
        this.repository = repository;
        this.empresaRepository = empresaRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Los pesos vigentes de los cuatro cuadrantes y el puntaje mínimo de la empresa.
     *
     * @return pesos vigentes ordenados de más a menos crítico, y mínimo
     */
    @Transactional(readOnly = true)
    public PesosVigentesResponse vigentes() {
        List<PesosCalificacionResponse> pesos = repository.findByActivoTrue().stream()
                .sorted(Comparator.comparingInt((PesosCalificacion p) -> p.getCuadrante().criticidad()).reversed())
                .map(PesosCalificacionResponse::of).toList();
        return new PesosVigentesResponse(pesos, empresaActual().getPuntajeMinimoProveedor());
    }

    /**
     * Pesos vigentes de un cuadrante.
     *
     * @param cuadrante cuadrante
     * @return pesos activos, o vacío solo si alguien borró la siembra
     */
    @Transactional(readOnly = true)
    public Optional<PesosCalificacion> vigenteDe(Cuadrante cuadrante) {
        return repository.findByCuadranteAndActivoTrue(cuadrante);
    }

    /**
     * Cambia los pesos de un cuadrante: cierra la versión activa y crea una nueva (la anterior queda de histórico).
     *
     * @param cuadrante cuadrante
     * @param pesos     los seis pesos nuevos
     * @return versión nueva
     * @throws ParametroInvalidoException ({@code PESO_INVALIDO}) si un peso sale de 0–100 o tiene más de 2 decimales
     * @throws NegocioException           ({@code PESOS_NO_SUMAN_100}) si no suman exactamente 100
     */
    @Transactional
    public PesosCalificacionResponse cambiar(Cuadrante cuadrante, PesosIndicadores pesos) {
        validar(pesos);
        LocalDateTime ahora = LocalDateTime.now();
        Optional<PesosCalificacion> anterior = repository.bloquearVigente(cuadrante);
        anterior.ifPresent(a -> {
            a.cerrar(ahora);
            repository.saveAndFlush(a);
        });
        PesosCalificacion nueva = repository.save(new PesosCalificacion(cuadrante, pesos, usuarioActual(), ahora));
        auditoriaService.exito(AccionAuditoria.PESOS_CALIFICACION_CAMBIAR, EntidadAuditada.PESOS_CALIFICACION,
                nueva.getId(), cuadrante + ": antes=[" + anterior.map(a -> describir(a.pesos())).orElse("ninguno")
                        + "], ahora=[" + describir(pesos) + "]");
        return PesosCalificacionResponse.of(nueva);
    }

    /**
     * Historial de versiones, de la más nueva a la más vieja.
     *
     * @param cuadrante cuadrante o {@code null} para todos
     * @param pageable  página (el orden es siempre por fecha)
     * @return página de versiones
     */
    @Transactional(readOnly = true)
    public PageResponse<PesosCalificacionResponse> historial(Cuadrante cuadrante, Pageable pageable) {
        Pageable pagina = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        var pagina2 = cuadrante == null ? repository.findAllByOrderByVigenteDesdeDescIdDesc(pagina)
                : repository.findByCuadranteOrderByVigenteDesdeDescIdDesc(cuadrante, pagina);
        return PageResponse.of(pagina2, PesosCalificacionResponse::of);
    }

    /**
     * Siembra los pesos de la tabla de D60 en la empresa de la sesión, para los cuadrantes que no tengan versión
     * activa. Los usa el alta de una empresa y "Agregar sede".
     */
    @Transactional
    public void sembrarIniciales() {
        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Cuadrante, PesosIndicadores> e : PESOS_INICIALES.entrySet()) {
            if (repository.findByCuadranteAndActivoTrue(e.getKey()).isEmpty()) {
                repository.save(new PesosCalificacion(e.getKey(), e.getValue(), null, ahora));
            }
        }
    }

    /**
     * Cambia el puntaje mínimo de un proveedor en un periodo.
     *
     * @param minimo nuevo mínimo, de 0 a 100 con hasta 2 decimales
     * @return pesos vigentes y el mínimo ya guardado
     * @throws ParametroInvalidoException ({@code MINIMO_INVALIDO}) si sale de 0–100 o tiene más de 2 decimales
     */
    @Transactional
    public PesosVigentesResponse cambiarMinimo(BigDecimal minimo) {
        if (minimo == null || minimo.signum() < 0 || minimo.compareTo(CIEN) > 0 || minimo.stripTrailingZeros().scale() > 2) {
            throw new ParametroInvalidoException("MINIMO_INVALIDO",
                    "El puntaje mínimo debe estar entre 0 y 100 y tener hasta 2 decimales");
        }
        Empresa e = empresaActual();
        BigDecimal antes = e.getPuntajeMinimoProveedor();
        e.setPuntajeMinimoProveedor(minimo.setScale(2, java.math.RoundingMode.UNNECESSARY));
        empresaRepository.save(e);
        auditoriaService.exito(AccionAuditoria.PUNTAJE_MINIMO_CAMBIAR, EntidadAuditada.EMPRESA, e.getId(),
                "antes=" + antes.toPlainString() + ", ahora=" + e.getPuntajeMinimoProveedor().toPlainString());
        return vigentes();
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Valida el rango, los decimales y la suma de los seis pesos.
     *
     * @param pesos pesos a validar
     */
    private static void validar(PesosIndicadores pesos) {
        for (BigDecimal v : List.of(pesos.puntualidad(), pesos.cantidad(), pesos.calidad(), pesos.precio(),
                pesos.respuesta(), pesos.incidencias())) {
            if (v == null || v.signum() < 0 || v.compareTo(CIEN) > 0 || v.stripTrailingZeros().scale() > 2) {
                throw new ParametroInvalidoException("PESO_INVALIDO",
                        "Cada peso debe estar entre 0 y 100 y tener hasta 2 decimales");
            }
        }
        BigDecimal suma = pesos.suma();
        if (suma.compareTo(CIEN) != 0) {
            throw new NegocioException("PESOS_NO_SUMAN_100",
                    "Los pesos suman " + suma.stripTrailingZeros().toPlainString() + "; deben sumar 100");
        }
    }

    /**
     * @param p pesos
     * @return los pesos en una línea, para la auditoría
     */
    private static String describir(PesosIndicadores p) {
        return "puntualidad=" + p.puntualidad().toPlainString() + ", cantidad=" + p.cantidad().toPlainString()
                + ", calidad=" + p.calidad().toPlainString() + ", precio=" + p.precio().toPlainString()
                + ", respuesta=" + p.respuesta().toPlainString() + ", incidencias=" + p.incidencias().toPlainString();
    }

    /** @return quien hace el cambio, o {@code null} fuera de una sesión */
    private static Long usuarioActual() {
        return SesionActual.opcional().map(UsuarioAutenticado::id).orElse(null);
    }

    /** @return la empresa de la sesión */
    private Empresa empresaActual() {
        Long id = EmpresaContexto.requerida();
        return empresaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Empresa", id));
    }

    /** @return la tabla de pesos iniciales de D60 */
    private static Map<Cuadrante, PesosIndicadores> pesosIniciales() {
        Map<Cuadrante, PesosIndicadores> m = new EnumMap<>(Cuadrante.class);
        m.put(Cuadrante.ESTRATEGICO, p(25, 15, 25, 10, 15, 10));
        m.put(Cuadrante.CUELLO_BOTELLA, p(30, 25, 20, 5, 10, 10));
        m.put(Cuadrante.APALANCADO, p(15, 15, 15, 35, 10, 10));
        m.put(Cuadrante.RUTINARIO, p(20, 20, 10, 20, 15, 15));
        return m;
    }

    /**
     * @param pu puntualidad
     * @param ca cantidad
     * @param cl calidad
     * @param pr precio
     * @param re respuesta
     * @param in incidencias
     * @return pesos con escala 2
     */
    private static PesosIndicadores p(int pu, int ca, int cl, int pr, int re, int in) {
        return new PesosIndicadores(d(pu), d(ca), d(cl), d(pr), d(re), d(in));
    }

    /**
     * @param v valor entero
     * @return el valor con escala 2
     */
    private static BigDecimal d(int v) {
        return BigDecimal.valueOf(v).setScale(2);
    }
}
