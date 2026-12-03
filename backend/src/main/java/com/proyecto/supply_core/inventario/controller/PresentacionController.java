package com.proyecto.supply_core.inventario.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.inventario.dto.PresentacionRequest;
import com.proyecto.supply_core.inventario.dto.PresentacionResponse;
import com.proyecto.supply_core.inventario.service.PresentacionService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/** Presentaciones de un producto (spec 045): las ve cualquier usuario interno; las administra quien gestiona productos. */
@RequiereModulo(Modulos.INVENTARIO)
@RestController
@RequestMapping("/api/productos/{productoId}/presentaciones")
@UsuarioInterno
public class PresentacionController {

    private final PresentacionService presentacionService;

    /**
     * @param presentacionService presentaciones
     */
    public PresentacionController(PresentacionService presentacionService) {
        this.presentacionService = presentacionService;
    }

    /**
     * @param productoId producto
     * @return presentaciones con su valor por unidad
     */
    @GetMapping
    public List<PresentacionResponse> listar(@PathVariable @Positive(message = "debe ser un id válido") Long productoId) {
        return presentacionService.listar(productoId);
    }

    /**
     * @param productoId producto
     * @param request    datos
     * @return presentación creada (HTTP 201)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequierePermiso(Permisos.PRODUCTO_GESTIONAR)
    public PresentacionResponse crear(@PathVariable @Positive(message = "debe ser un id válido") Long productoId,
            @Valid @RequestBody PresentacionRequest request) {
        return presentacionService.crear(productoId, request);
    }

    /**
     * @param productoId producto
     * @param id         presentación
     * @param request    datos
     * @return presentación actualizada
     */
    @PutMapping("/{id}")
    @RequierePermiso(Permisos.PRODUCTO_GESTIONAR)
    public PresentacionResponse actualizar(@PathVariable @Positive(message = "debe ser un id válido") Long productoId,
            @PathVariable @Positive(message = "debe ser un id válido") Long id, @Valid @RequestBody PresentacionRequest request) {
        return presentacionService.actualizar(productoId, id, request);
    }

    /**
     * @param productoId producto
     * @param id         presentación
     * @return presentación activa
     */
    @PatchMapping("/{id}/activar")
    @RequierePermiso(Permisos.PRODUCTO_GESTIONAR)
    public PresentacionResponse activar(@PathVariable @Positive(message = "debe ser un id válido") Long productoId,
            @PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return presentacionService.cambiarEstado(productoId, id, true);
    }

    /**
     * @param productoId producto
     * @param id         presentación
     * @return presentación inactiva
     */
    @PatchMapping("/{id}/desactivar")
    @RequierePermiso(Permisos.PRODUCTO_GESTIONAR)
    public PresentacionResponse desactivar(@PathVariable @Positive(message = "debe ser un id válido") Long productoId,
            @PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return presentacionService.cambiarEstado(productoId, id, false);
    }
}
