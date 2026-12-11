package com.proyecto.supply_core.compra.rfq.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.compra.rfq.dto.ChecklistMarcaRequest;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse;
import com.proyecto.supply_core.compra.rfq.dto.NegociacionResponse.ItemChecklist;
import com.proyecto.supply_core.compra.rfq.dto.PlantillaItemResponse;
import com.proyecto.supply_core.compra.rfq.dto.PlantillaRequest;
import com.proyecto.supply_core.compra.rfq.dto.PreciosRequest;
import com.proyecto.supply_core.compra.rfq.service.ChecklistNegociacionService;
import com.proyecto.supply_core.compra.rfq.service.NegociacionService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Preparación de la negociación de una RFQ (spec 059, parte D): precios objetivo y máximo internos, checklist y su
 * plantilla. Es de uso interno (sobre cerrado): estos datos no salen por el enlace del proveedor ni por el portal.
 */
@RequiereModulo(Modulos.RFQ_COTIZACIONES)
@RestController
@RequestMapping("/api/rfqs")
@UsuarioInterno
@Validated
public class NegociacionRfqController {

    private final NegociacionService negociacionService;
    private final ChecklistNegociacionService plantillaService;

    /**
     * @param negociacionService precios y checklist de una RFQ
     * @param plantillaService   plantilla del checklist de la empresa
     */
    public NegociacionRfqController(NegociacionService negociacionService,
            ChecklistNegociacionService plantillaService) {
        this.negociacionService = negociacionService;
        this.plantillaService = plantillaService;
    }

    /**
     * Precios internos, ofertas sobre el máximo (con la RFQ cerrada) y checklist.
     *
     * @param id RFQ
     * @return preparación de la negociación
     */
    @GetMapping("/{id}/negociacion")
    @RequierePermiso(Permisos.RFQ_VER)
    public NegociacionResponse negociacion(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return negociacionService.obtener(id);
    }

    /**
     * Fija o borra los precios objetivo y máximo de las líneas (RFQ en BORRADOR o ABIERTA).
     *
     * @param id      RFQ
     * @param request precios por línea
     * @return preparación de la negociación actualizada
     */
    @PutMapping("/{id}/negociacion/precios")
    @RequierePermiso(Permisos.RFQ_GESTIONAR)
    public NegociacionResponse fijarPrecios(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody PreciosRequest request) {
        return negociacionService.fijarPrecios(id, request.lineas());
    }

    /**
     * Marca o desmarca un ítem del checklist de la RFQ.
     *
     * @param id      RFQ
     * @param itemId  ítem del checklist
     * @param request si queda cumplido
     * @return el ítem actualizado
     */
    @PutMapping("/{id}/negociacion/checklist/{itemId}")
    @RequierePermiso(Permisos.RFQ_GESTIONAR)
    public ItemChecklist marcar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PathVariable @NotNull @Positive(message = "debe ser un id válido") Long itemId,
            @Valid @RequestBody ChecklistMarcaRequest request) {
        return negociacionService.marcar(id, itemId, request.cumplido());
    }

    /** @return la plantilla del checklist de negociación de la empresa */
    @GetMapping("/checklist-plantilla")
    @RequierePermiso(Permisos.RFQ_VER)
    public List<PlantillaItemResponse> plantilla() {
        return plantillaService.plantilla();
    }

    /**
     * Reemplaza toda la plantilla del checklist.
     *
     * @param request ítems nuevos (hasta 50)
     * @return la plantilla guardada
     */
    @PutMapping("/checklist-plantilla")
    @RequierePermiso(Permisos.PESOS_PROVEEDOR_GESTIONAR)
    public List<PlantillaItemResponse> reemplazarPlantilla(@Valid @RequestBody PlantillaRequest request) {
        return plantillaService.reemplazar(request.items());
    }
}
