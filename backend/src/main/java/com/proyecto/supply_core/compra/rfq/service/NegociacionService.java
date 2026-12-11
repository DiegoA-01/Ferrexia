package com.proyecto.supply_core.compra.rfq.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.compra.cotizacion.entity.Cotizacion;
import com.proyecto.supply_core.compra.cotizacion.entity.CotizacionLinea;
import com.proyecto.supply_core.compra.cotizacion.enums.EstadoCotizacion;
import com.proyecto.supply_core.compra.cotizacion.repository.CotizacionRepository;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse.ItemChecklist;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse.LineaNegociacion;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse.OfertaSobreMaximo;
import com.proyecto.supply_core.compra.rfq.dto.PrecioLineaRequest;
import com.proyecto.supply_core.compra.rfq.entity.Rfq;
import com.proyecto.supply_core.compra.rfq.entity.RfqChecklist;
import com.proyecto.supply_core.compra.rfq.entity.RfqLinea;
import com.proyecto.supply_core.compra.rfq.enums.EstadoRfq;
import com.proyecto.supply_core.compra.rfq.repository.RfqChecklistRepository;
import com.proyecto.supply_core.compra.rfq.repository.RfqRepository;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * Preparación de la negociación de una RFQ (spec 059, parte D): precio objetivo y precio máximo por línea, el
 * checklist de negociación y las ofertas que pasan el máximo. Todo es interno (sobre cerrado): los precios no salen por
 * el enlace público ni por el portal. Los precios van por unidad del producto, sin impuesto y con descuento, la misma
 * base del precio normalizado de las cotizaciones; las comparaciones y los porcentajes los calcula Java.
 */
@Service
public class NegociacionService {

    private final RfqRepository rfqRepository;
    private final RfqChecklistRepository checklistRepository;
    private final CotizacionRepository cotizacionRepository;
    private final ClasificacionService clasificacionService;
    private final ChecklistNegociacionService plantillaService;
    private final AuditoriaService auditoriaService;

    /**
     * @param rfqRepository        RFQ
     * @param checklistRepository  checklist copiado a cada RFQ
     * @param cotizacionRepository cotizaciones (ofertas sobre el máximo)
     * @param clasificacionService cuadrante de cada producto (para elegir ítems del checklist)
     * @param plantillaService     plantilla del checklist de la empresa
     * @param auditoriaService     auditoría
     */
    public NegociacionService(RfqRepository rfqRepository, RfqChecklistRepository checklistRepository,
            CotizacionRepository cotizacionRepository, ClasificacionService clasificacionService,
            ChecklistNegociacionService plantillaService, AuditoriaService auditoriaService) {
        this.rfqRepository = rfqRepository;
        this.checklistRepository = checklistRepository;
        this.cotizacionRepository = cotizacionRepository;
        this.clasificacionService = clasificacionService;
        this.plantillaService = plantillaService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Precios internos, ofertas sobre el máximo y checklist de una RFQ.
     *
     * @param rfqId RFQ
     * @return preparación de la negociación
     * @throws NoEncontradoException si la RFQ no existe en la empresa
     */
    @Transactional(readOnly = true)
    public NegociacionResponse obtener(Long rfqId) {
        return respuesta(cargar(rfqId));
    }

    /**
     * Fija o borra los precios objetivo y máximo de las líneas indicadas. Solo con la RFQ en BORRADOR o ABIERTA.
     *
     * @param rfqId  RFQ
     * @param lineas precios por línea ({@code null} borra)
     * @return preparación de la negociación ya actualizada
     * @throws NoEncontradoException      si la RFQ o una línea no existen en la empresa o la RFQ
     * @throws NegocioException           ({@code RFQ_PRECIOS_CERRADOS}) si la RFQ ya cerró;
     *                                    ({@code PRECIO_OBJETIVO_SOBRE_MAXIMO}) si el objetivo pasa el máximo
     * @throws ParametroInvalidoException si un precio no es mayor que 0, tiene más de 4 decimales o una línea se repite
     */
    @Transactional
    public NegociacionResponse fijarPrecios(Long rfqId, List<PrecioLineaRequest> lineas) {
        rfqRepository.bloquear(rfqId).orElseThrow(() -> new NoEncontradoException("RFQ", rfqId));
        Rfq rfq = cargar(rfqId);
        if (rfq.getEstado() != EstadoRfq.BORRADOR && rfq.getEstado() != EstadoRfq.ABIERTA) {
            throw new NegocioException("RFQ_PRECIOS_CERRADOS", "La " + rfq.getConsecutivo() + " está "
                    + rfq.getEstado() + ": los precios internos solo se cambian en BORRADOR o ABIERTA");
        }
        Map<Long, RfqLinea> porId = rfq.getLineas().stream().collect(Collectors.toMap(RfqLinea::getId, l -> l));
        Set<Long> vistas = new HashSet<>();
        List<String> cambios = new ArrayList<>();
        for (PrecioLineaRequest p : lineas) {
            RfqLinea linea = porId.get(p.rfqLineaId());
            if (linea == null) {
                throw new NoEncontradoException("Línea de RFQ", p.rfqLineaId());
            }
            if (!vistas.add(p.rfqLineaId())) {
                throw new ParametroInvalidoException("LINEA_REPETIDA",
                        "La línea " + p.rfqLineaId() + " viene más de una vez");
            }
            exigirPrecioValido("precioObjetivo", p.precioObjetivo());
            exigirPrecioValido("precioMaximo", p.precioMaximo());
            if (p.precioObjetivo() != null && p.precioMaximo() != null
                    && p.precioObjetivo().compareTo(p.precioMaximo()) > 0) {
                throw new NegocioException("PRECIO_OBJETIVO_SOBRE_MAXIMO", "El precio objetivo de "
                        + linea.getProducto().getNombre() + " no puede ser mayor que el máximo");
            }
            linea.setPrecioObjetivo(p.precioObjetivo());
            linea.setPrecioMaximo(p.precioMaximo());
            cambios.add(linea.getId() + ": objetivo=" + p.precioObjetivo() + ", máximo=" + p.precioMaximo());
        }
        auditoriaService.exito(AccionAuditoria.RFQ_PRECIOS_INTERNOS, EntidadAuditada.RFQ, rfqId,
                rfq.getConsecutivo() + "; " + String.join("; ", cambios));
        return respuesta(rfq);
    }

    /**
     * Marca o desmarca un ítem del checklist de la RFQ, guardando quién y cuándo (al desmarcar se limpian).
     *
     * @param rfqId    RFQ
     * @param itemId   ítem del checklist de esa RFQ
     * @param cumplido {@code true} para marcarlo
     * @return el ítem actualizado
     * @throws NoEncontradoException si la RFQ no existe o el ítem no es de esa RFQ
     * @throws NegocioException      ({@code RFQ_CANCELADA}) si la RFQ está cancelada
     */
    @Transactional
    public ItemChecklist marcar(Long rfqId, Long itemId, boolean cumplido) {
        Rfq rfq = rfqRepository.findById(rfqId).orElseThrow(() -> new NoEncontradoException("RFQ", rfqId));
        if (rfq.getEstado() == EstadoRfq.CANCELADA) {
            throw new NegocioException("RFQ_CANCELADA", "La " + rfq.getConsecutivo() + " está cancelada");
        }
        RfqChecklist item = checklistRepository.findByIdAndRfqId(itemId, rfqId)
                .orElseThrow(() -> new NoEncontradoException("Ítem del checklist", itemId));
        item.setCumplido(cumplido);
        item.setUsuarioId(cumplido ? SesionActual.usuario().id() : null);
        item.setMarcadoEn(cumplido ? LocalDateTime.now() : null);
        return ItemChecklist.of(item);
    }

    /**
     * Copia el checklist a la RFQ al abrirla (en la misma transacción): los ítems generales y los del cuadrante más
     * crítico de los productos de sus líneas. Si ningún producto está clasificado, solo los generales. La RFQ no guarda
     * el cuadrante. Si ya tiene checklist no hace nada.
     *
     * @param rfq RFQ con líneas, bloqueada y guardada
     */
    @Transactional
    public void crearChecklist(Rfq rfq) {
        if (checklistRepository.existsByRfqId(rfq.getId())) {
            return;
        }
        Set<Long> productos = rfq.getLineas().stream().map(l -> l.getProducto().getId()).collect(Collectors.toSet());
        Optional<Cuadrante> cuadrante = Cuadrante.masCritico(clasificacionService.cuadrantesDe(productos).values());
        int orden = 1;
        for (String texto : plantillaService.itemsPara(cuadrante)) {
            checklistRepository.save(new RfqChecklist(rfq.getId(), texto, orden++));
        }
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * @param rfqId RFQ
     * @return la RFQ con sus líneas, o 404
     */
    private Rfq cargar(Long rfqId) {
        return rfqRepository.findWithDetalleById(rfqId).orElseThrow(() -> new NoEncontradoException("RFQ", rfqId));
    }

    /**
     * @param campo  nombre del campo, para el mensaje
     * @param precio precio o {@code null}
     * @throws ParametroInvalidoException si no es mayor que 0 o tiene más de 4 decimales
     */
    private static void exigirPrecioValido(String campo, BigDecimal precio) {
        if (precio != null && (precio.signum() <= 0 || precio.stripTrailingZeros().scale() > 4)) {
            throw new ParametroInvalidoException("PRECIO_INVALIDO",
                    campo + " debe ser mayor que 0 y tener hasta 4 decimales");
        }
    }

    /**
     * Arma la respuesta: precios por línea, ofertas sobre el máximo (solo con la RFQ cerrada o adjudicada) y checklist.
     *
     * @param rfq RFQ con líneas
     * @return respuesta
     */
    private NegociacionResponse respuesta(Rfq rfq) {
        boolean sobreCerrado = rfq.getEstado() == EstadoRfq.CERRADA || rfq.getEstado() == EstadoRfq.ADJUDICADA;
        Map<Long, List<OfertaSobreMaximo>> ofertas = sobreCerrado ? ofertasSobreMaximo(rfq) : Map.of();
        List<LineaNegociacion> lineas = rfq.getLineas().stream()
                .map(l -> new LineaNegociacion(l.getId(), l.getProducto().getId(), l.getProducto().getCodigo(),
                        l.getProducto().getNombre(), l.getUnidadMedida().getCodigo(), l.getCantidad(),
                        l.getPrecioObjetivo(), l.getPrecioMaximo(), ofertas.getOrDefault(l.getId(), List.of())))
                .toList();
        List<ItemChecklist> checklist = checklistRepository.findByRfqIdOrderByOrdenAsc(rfq.getId()).stream()
                .map(ItemChecklist::of).toList();
        boolean editable = rfq.getEstado() == EstadoRfq.BORRADOR || rfq.getEstado() == EstadoRfq.ABIERTA;
        return new NegociacionResponse(rfq.getId(), rfq.getEstado(), editable, lineas, checklist);
    }

    /**
     * Ofertas por encima del precio máximo de cada línea, de las cotizaciones que ya no son borrador. La diferencia es
     * {@code (normalizado − máximo) / máximo × 100} con 2 decimales, calculada aquí.
     *
     * @param rfq RFQ cerrada o adjudicada
     * @return ofertas por id de línea de la RFQ, de la más cara a la más barata
     */
    private Map<Long, List<OfertaSobreMaximo>> ofertasSobreMaximo(Rfq rfq) {
        Map<Long, List<OfertaSobreMaximo>> porLinea = new java.util.HashMap<>();
        List<Cotizacion> cotizaciones = cotizacionRepository
                .findByRfq_IdAndEstadoNotOrderByEnviadoEnAsc(rfq.getId(), EstadoCotizacion.BORRADOR);
        for (Cotizacion c : cotizaciones) {
            for (CotizacionLinea cl : c.getLineas()) {
                BigDecimal maximo = cl.getRfqLinea().getPrecioMaximo();
                BigDecimal normalizado = cl.getPrecioUnitarioNormalizado();
                if (maximo == null || normalizado == null || normalizado.compareTo(maximo) <= 0) {
                    continue;
                }
                BigDecimal diferencia = normalizado.subtract(maximo).multiply(BigDecimal.valueOf(100))
                        .divide(maximo, 2, RoundingMode.HALF_UP);
                porLinea.computeIfAbsent(cl.getRfqLinea().getId(), k -> new ArrayList<>()).add(new OfertaSobreMaximo(
                        c.getProveedor().getId(), c.getProveedor().getRazonSocial(), normalizado, diferencia));
            }
        }
        porLinea.values().forEach(l -> l.sort(Comparator.comparing(OfertaSobreMaximo::diferenciaPct).reversed()));
        return porLinea;
    }
}
