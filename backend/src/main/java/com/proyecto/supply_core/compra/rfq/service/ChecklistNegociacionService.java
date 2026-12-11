package com.proyecto.supply_core.compra.rfq.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.rfq.dto.PlantillaItemRequest;
import com.proyecto.supply_core.compra.rfq.dto.PlantillaItemResponse;
import com.proyecto.supply_core.compra.rfq.entity.ChecklistNegociacion;
import com.proyecto.supply_core.compra.rfq.repository.ChecklistNegociacionRepository;

/**
 * Plantilla del checklist de negociación de la empresa (spec 059, parte D): ítems generales y por cuadrante que se
 * copian a cada RFQ al abrirla. Cada empresa (y cada sede) tiene la suya.
 */
@Service
public class ChecklistNegociacionService {

    /** Ítem de la plantilla inicial: cuadrante ({@code null} = general) y texto. */
    record ItemInicial(Cuadrante cuadrante, String item) {
    }

    /** Plantilla con que arranca cada empresa; es la misma lista que siembra la V78. */
    static final List<ItemInicial> ITEMS_INICIALES = List.of(
            new ItemInicial(null, "Revisar el último precio pagado y el precio pactado vigente"),
            new ItemInicial(null, "Fijar el precio objetivo y el máximo antes de abrir"),
            new ItemInicial(Cuadrante.ESTRATEGICO, "Revisar el contrato vigente y su vencimiento"),
            new ItemInicial(Cuadrante.ESTRATEGICO, "Proponer un acuerdo de largo plazo"),
            new ItemInicial(Cuadrante.CUELLO_BOTELLA, "Confirmar por escrito el plazo de entrega"),
            new ItemInicial(Cuadrante.CUELLO_BOTELLA, "Tener identificado un proveedor alterno"),
            new ItemInicial(Cuadrante.APALANCADO, "Invitar al menos tres proveedores"),
            new ItemInicial(Cuadrante.APALANCADO, "Pedir descuento por volumen"),
            new ItemInicial(Cuadrante.RUTINARIO, "Agrupar con otras compras"),
            new ItemInicial(Cuadrante.RUTINARIO, "Considerar la reorden automática"));

    private final ChecklistNegociacionRepository repository;
    private final AuditoriaService auditoriaService;

    /**
     * @param repository       plantilla
     * @param auditoriaService auditoría de los cambios
     */
    public ChecklistNegociacionService(ChecklistNegociacionRepository repository, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * La plantilla de la empresa en su orden.
     *
     * @return ítems de la plantilla
     */
    @Transactional(readOnly = true)
    public List<PlantillaItemResponse> plantilla() {
        return repository.findAllByOrderByOrdenAscIdAsc().stream().map(PlantillaItemResponse::of).toList();
    }

    /**
     * Reemplaza toda la plantilla (borra e inserta en una sola transacción).
     *
     * @param items ítems nuevos, en el orden en que quedan (ya validados: hasta 50, texto de 3 a 200)
     * @return la plantilla guardada
     */
    @Transactional
    public List<PlantillaItemResponse> reemplazar(List<PlantillaItemRequest> items) {
        List<ChecklistNegociacion> anteriores = repository.findAll();
        repository.deleteAll(anteriores);
        repository.flush();
        List<ChecklistNegociacion> nuevos = new ArrayList<>();
        int orden = 1;
        for (PlantillaItemRequest i : items) {
            nuevos.add(new ChecklistNegociacion(i.cuadrante(), i.item().trim(), orden++));
        }
        repository.saveAll(nuevos);
        auditoriaService.exito(AccionAuditoria.CHECKLIST_PLANTILLA_CAMBIAR, EntidadAuditada.CHECKLIST_NEGOCIACION, null,
                "antes=" + anteriores.size() + " ítems, ahora=" + nuevos.size() + " ítems");
        return plantilla();
    }

    /**
     * Ítems que se copian a una RFQ: los generales y luego los del cuadrante dado (si hay).
     *
     * @param cuadrante cuadrante más crítico de la RFQ o vacío si no hay productos clasificados
     * @return textos en el orden de la plantilla, generales primero
     */
    @Transactional(readOnly = true)
    public List<String> itemsPara(Optional<Cuadrante> cuadrante) {
        List<ChecklistNegociacion> todos = repository.findAllByOrderByOrdenAscIdAsc();
        List<String> textos = new ArrayList<>();
        todos.stream().filter(c -> c.getCuadrante() == null).forEach(c -> textos.add(c.getItem()));
        cuadrante.ifPresent(q -> todos.stream().filter(c -> c.getCuadrante() == q).forEach(c -> textos.add(c.getItem())));
        return textos;
    }

    /**
     * Siembra la plantilla inicial en la empresa de la sesión si no tiene ninguna (alta de empresa y sede nueva).
     */
    @Transactional
    public void sembrarPorDefecto() {
        if (repository.count() > 0) {
            return;
        }
        int orden = 1;
        for (ItemInicial i : ITEMS_INICIALES) {
            repository.save(new ChecklistNegociacion(i.cuadrante(), i.item(), orden++));
        }
    }
}
