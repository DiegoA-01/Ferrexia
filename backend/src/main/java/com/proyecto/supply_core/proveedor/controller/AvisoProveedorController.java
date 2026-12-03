package com.proyecto.supply_core.proveedor.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.proveedor.dto.AvisoProveedorResponse;
import com.proyecto.supply_core.proveedor.service.AvisoProveedorService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.constraints.Positive;

/**
 * Registro de avisos al proveedor de una RFQ (spec 051): invitación, cancelación, cotización seleccionada o no, y los de
 * las órdenes que salieron de ella. Lo ve quien puede ver la RFQ.
 */
@RequiereModulo(Modulos.RFQ_COTIZACIONES)
@RestController
@RequestMapping("/api/rfqs/{rfqId}/avisos")
@RequierePermiso(Permisos.RFQ_VER)
@UsuarioInterno
public class AvisoProveedorController {

    private final AvisoProveedorService avisoService;

    /**
     * @param avisoService avisos al proveedor
     */
    public AvisoProveedorController(AvisoProveedorService avisoService) {
        this.avisoService = avisoService;
    }

    /**
     * @param rfqId id positivo de la RFQ
     * @return avisos de la RFQ y de sus órdenes, del más viejo al más nuevo
     */
    @GetMapping
    public List<AvisoProveedorResponse> listar(@PathVariable @Positive(message = "debe ser un id válido") Long rfqId) {
        return avisoService.deRfq(rfqId);
    }
}
