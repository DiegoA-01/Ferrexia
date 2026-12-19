package com.proyecto.supply_core.plataforma.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.caja.service.CategoriaMovimientoCajaService;
import com.proyecto.supply_core.compra.analisis.service.PesosService;
import com.proyecto.supply_core.compra.rfq.service.ChecklistNegociacionService;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.entity.Sede;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.empresa.service.CentroCostoGeneral;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.entity.Plan;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.proveedor.calificacion.service.PesosCalificacionService;

/**
 * Los pasos transaccionales del alta de una empresa. Están en un bean aparte porque cada paso necesita su propia
 * transacción, y la de sembrar al administrador debe abrirse ya dentro de la empresa nueva (el contexto de empresa se
 * fija antes de abrir la sesión, no durante).
 */
@Service
public class EmpresaAltaService {

    /** Matriz de pesos con la que arranca cada empresa (suma 100), la misma de la empresa demo. */
    static final Map<String, BigDecimal> PESOS_INICIALES = Map.of("PRECIO", new BigDecimal("35"),
            "CALIDAD", new BigDecimal("20"), "ENTREGA", new BigDecimal("15"), "GARANTIA", new BigDecimal("10"),
            "HISTORIAL", new BigDecimal("15"), "RIESGO", new BigDecimal("5"));

    private final EmpresaRepository empresaRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PesosService pesosService;
    private final CategoriaMovimientoCajaService categoriaCajaService;
    private final SedeRepository sedeRepository;
    private final PesosCalificacionService pesosCalificacionService;
    private final ChecklistNegociacionService checklistNegociacionService;
    private final CentroCostoGeneral centroCostoGeneral;

    /**
     * @param empresaRepository     empresas
     * @param suscripcionRepository suscripciones
     * @param pesosService          matriz de pesos inicial
     * @param categoriaCajaService  categorías de ingresos y egresos de caja por defecto (spec 021)
     * @param sedeRepository        sede principal de la empresa nueva (spec 060)
     * @param pesosCalificacionService pesos para calificar proveedores y puntaje mínimo iniciales (spec 059)
     * @param checklistNegociacionService plantilla inicial del checklist de negociación (spec 059)
     * @param centroCostoGeneral  centro de costo General de la empresa nueva (spec 063)
     */
    public EmpresaAltaService(EmpresaRepository empresaRepository, SuscripcionRepository suscripcionRepository,
            PesosService pesosService, CategoriaMovimientoCajaService categoriaCajaService,
            SedeRepository sedeRepository, PesosCalificacionService pesosCalificacionService,
            ChecklistNegociacionService checklistNegociacionService, CentroCostoGeneral centroCostoGeneral) {
        this.centroCostoGeneral = centroCostoGeneral;
        this.empresaRepository = empresaRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.pesosService = pesosService;
        this.categoriaCajaService = categoriaCajaService;
        this.sedeRepository = sedeRepository;
        this.pesosCalificacionService = pesosCalificacionService;
        this.checklistNegociacionService = checklistNegociacionService;
    }

    /**
     * Deja el código tal como lo escribió la persona, sin espacios de más: se quitan los de los extremos y varios
     * seguidos pasan a uno solo, para que {@code "Don  Martín"} y {@code "Don Martín"} no sean dos empresas.
     * No se cambian mayúsculas ni acentos: así se muestra y así se escribe al ingresar (la búsqueda no las distingue).
     *
     * @param codigo código escrito en el alta
     * @return código normalizado
     */
    public static String normalizarCodigo(String codigo) {
        return codigo.trim().replaceAll("\\s+", " ");
    }

    /**
     * Paso 1: crea la empresa y su suscripción. Se ejecuta sin empresa en el contexto.
     *
     * @param req    datos del alta
     * @param codigo código de ingreso ya resuelto (el escrito, normalizado, o el generado; spec 020)
     * @param plan   plan asignado
     * @param estado estado inicial de la suscripción
     * @param subdominio subdominio ya normalizado ({@code null} = sin subdominio)
     * @param inicio inicio del periodo de la suscripción (ya validado)
     * @param diasPrueba días de prueba si el estado es PRUEBA; {@code null} si es ACTIVA (sin vencimiento hasta el
     *                   primer pago, spec 061)
     * @return empresa creada, con su id
     */
    @Transactional
    public Empresa crearEmpresa(EmpresaCrearRequest req, String codigo, Plan plan, EstadoSuscripcion estado,
            String subdominio, LocalDate inicio, Integer diasPrueba) {
        Empresa e = new Empresa();
        e.setRazonSocial(req.razonSocial().trim());
        e.setNombreComercial(req.nombreComercial().trim());
        e.setNit(req.nit().trim());
        e.setCorreoEmpresa(req.correoEmpresa() == null || req.correoEmpresa().isBlank() ? null : req.correoEmpresa().trim());
        e.setTelefonoAdmin(req.adminTelefono() == null || req.adminTelefono().isBlank() ? null : req.adminTelefono().trim());
        e.setCorreoEmergencia(req.correoEmergencia() == null || req.correoEmergencia().isBlank() ? null
                : req.correoEmergencia().trim());
        e.setSubdominio(subdominio);
        e.setDireccionPrincipal(req.direccionPrincipal().trim());
        e.setCodigoPublico(codigo);
        e.setMonedaBase("COP");
        Empresa guardada = empresaRepository.saveAndFlush(e);
        Suscripcion s = new Suscripcion();
        s.setEmpresaId(guardada.getId());
        s.setPlan(plan);
        s.setEstado(estado);
        s.setInicioPeriodo(inicio);
        s.setDiasPrueba(diasPrueba);
        s.setVenceEn(diasPrueba == null ? null : DatosEmpresa.finPrueba(inicio, diasPrueba));
        suscripcionRepository.save(s);
        return guardada;
    }

    /**
     * Paso 2: crea el centro de costo General (spec 063), la matriz de pesos inicial, los pesos de calificación, el
     * checklist de negociación, las categorías de caja por defecto y la "Sede principal" (spec 060) con la dirección de la
     * empresa. <b>No crea ningún usuario</b> (spec 065): el dueño es una cuenta de grupo que se crea aparte y se vincula a
     * la empresa. Todo en la misma transacción: si algo falla, no queda nada (ni la sede). Debe llamarse con el contexto de
     * la empresa nueva ya fijado ({@code EmpresaContexto.como}), para que la transacción se abra dentro de ella.
     *
     * @param direccion dirección de la empresa, que también es la de su sede principal
     */
    @Transactional
    public void sembrarEmpresa(String direccion) {
        centroCostoGeneral.asegurar();
        pesosService.cambiar(PESOS_INICIALES);
        pesosCalificacionService.sembrarIniciales();
        checklistNegociacionService.sembrarPorDefecto();
        categoriaCajaService.sembrarPorDefecto();
        Sede principal = new Sede();
        principal.setNombre(SEDE_PRINCIPAL);
        principal.setDireccion(direccion == null ? null : direccion.trim());
        principal.setActivo(true);
        sedeRepository.save(principal);
    }

    /** Nombre de la sede física que crea el alta de cada empresa. */
    static final String SEDE_PRINCIPAL = "Sede principal";

    /**
     * Deshace el paso 1 cuando el paso 2 falló, para no dejar una empresa a medias ocupando su NIT y su
     * código. Solo borra la empresa y su suscripción: el paso 2 (pesos, categorías y sede principal) es todo
     * o nada, así que si falló no dejó ninguna sede que borrar.
     *
     * @param empresaId empresa recién creada
     */
    @Transactional
    public void deshacer(Long empresaId) {
        suscripcionRepository.findByEmpresaId(empresaId).ifPresent(suscripcionRepository::delete);
        empresaRepository.deleteById(empresaId);
    }
}
