package com.proyecto.supply_core.proveedor.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.proveedor.dto.ActualizarProveedorRequest;
import com.proyecto.supply_core.proveedor.dto.EvaluacionResponse;
import com.proyecto.supply_core.proveedor.dto.MotivoRequest;
import com.proyecto.supply_core.proveedor.dto.ProveedorNuevoRequest;
import com.proyecto.supply_core.proveedor.dto.ProveedorResponse;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;
import com.proyecto.supply_core.proveedor.service.EvaluacionProveedorService;
import com.proyecto.supply_core.proveedor.service.ProveedorService;
import com.proyecto.supply_core.security.annotation.RequierePermiso;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/**
 * Administración de proveedores: ADMIN_COMPRAS aprueba, rechaza y suspende.
 * COMPRADOR y AUDITOR pueden consultar (el comprador elige a quién invitar a una RFQ).
 */
@RequiereModulo(Modulos.PROVEEDORES)
@RestController
@RequestMapping("/api/proveedores")
@RequierePermiso(Permisos.PROVEEDOR_GESTIONAR)
public class ProveedorController {

    private final ProveedorService proveedorService;
    private final EvaluacionProveedorService evaluacionService;

    /**
     * @param proveedorService  lógica de proveedores
     * @param evaluacionService evaluaciones (UC-14)
     */
    public ProveedorController(ProveedorService proveedorService, EvaluacionProveedorService evaluacionService) {
        this.proveedorService = proveedorService;
        this.evaluacionService = evaluacionService;
    }

    /**
     * Lista proveedores ({@code ?estado=PENDIENTE} para la bandeja de aprobación;
     * {@code ?estado=HABILITADO&categoriaId=3&sort=scoreActual,desc} para elegir a quién invitar).
     *
     * @param texto       coincidencia en razón social o NIT
     * @param estado      estado
     * @param categoriaId categoría que puede cotizar
     * @param pageable    página (máximo 100) y orden
     * @return página de proveedores
     */
    @GetMapping
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<ProveedorResponse> buscar(
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) EstadoProveedor estado,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long categoriaId,
            @PageableDefault(size = 20, sort = "creadoEn", direction = Sort.Direction.DESC) Pageable pageable) {
        return proveedorService.buscar(texto, estado, categoriaId, pageable);
    }

    /**
     * Lista solo los proveedores eliminados (spec 046), para el filtro "Eliminados" donde se restauran. Se activa con
     * {@code ?eliminados=true}; sin él, el listado normal no los trae.
     *
     * @param texto       coincidencia en razón social o NIT
     * @param estado      estado
     * @param categoriaId categoría que puede cotizar
     * @param pageable    página (máximo 100) y orden
     * @return página de proveedores eliminados
     */
    @GetMapping(params = "eliminados=true")
    public PageResponse<ProveedorResponse> buscarEliminados(
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) EstadoProveedor estado,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long categoriaId,
            @PageableDefault(size = 20, sort = "creadoEn", direction = Sort.Direction.DESC) Pageable pageable) {
        return proveedorService.buscar(texto, estado, categoriaId, true, pageable);
    }

    /**
     * Alta interna y corta de un proveedor (spec 026): solo el nombre es obligatorio y queda habilitado.
     *
     * @param request nombre y, si se tienen, NIT, correo y teléfono
     * @return proveedor creado (HTTP 201)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProveedorResponse crear(@Valid @RequestBody ProveedorNuevoRequest request) {
        return proveedorService.crearInterno(request);
    }

    /**
     * Edita contacto y categorías de un proveedor (razón social y NIT no cambian).
     *
     * @param id      id positivo
     * @param request datos nuevos
     * @return proveedor actualizado
     */
    @PutMapping("/{id}")
    public ProveedorResponse actualizar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody ActualizarProveedorRequest request) {
        return proveedorService.actualizar(id, request);
    }

    /**
     * Historial de evaluaciones del proveedor (UC-14), las más recientes primero.
     *
     * @param id       id positivo
     * @param pageable página (máximo 100) y orden
     * @return página de evaluaciones
     */
    @GetMapping("/{id}/evaluaciones")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<EvaluacionResponse> evaluaciones(
            @PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PageableDefault(size = 20, sort = "creadoEn", direction = Sort.Direction.DESC) Pageable pageable) {
        return evaluacionService.listar(id, pageable);
    }

    /**
     * Detalle de un proveedor.
     *
     * @param id id positivo
     * @return proveedor
     */
    @GetMapping("/{id}")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public ProveedorResponse obtener(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return proveedorService.obtener(id);
    }

    /**
     * Aprueba un proveedor PENDIENTE (o reactiva uno SUSPENDIDO).
     *
     * @param id id positivo
     * @return proveedor habilitado
     */
    @PatchMapping("/{id}/habilitar")
    public ProveedorResponse habilitar(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return proveedorService.habilitar(id);
    }

    /**
     * Rechaza un proveedor PENDIENTE.
     *
     * @param id      id positivo
     * @param request motivo obligatorio
     * @return proveedor rechazado
     */
    @PatchMapping("/{id}/rechazar")
    public ProveedorResponse rechazar(@PathVariable @Positive(message = "debe ser un id válido") Long id, @Valid @RequestBody MotivoRequest request) {
        return proveedorService.rechazar(id, request);
    }

    /**
     * Suspende un proveedor HABILITADO.
     *
     * @param id      id positivo
     * @param request motivo obligatorio
     * @return proveedor suspendido
     */
    @PatchMapping("/{id}/suspender")
    public ProveedorResponse suspender(@PathVariable @Positive(message = "debe ser un id válido") Long id, @Valid @RequestBody MotivoRequest request) {
        return proveedorService.suspender(id, request);
    }

    /**
     * Elimina un proveedor sin perder su historial (spec 046, borrado lógico). 409 si tiene documentos abiertos.
     *
     * @param id id positivo
     * @return proveedor eliminado
     */
    @DeleteMapping("/{id}")
    public ProveedorResponse eliminar(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return proveedorService.eliminar(id);
    }

    /**
     * Restaura un proveedor eliminado (spec 046).
     *
     * @param id id positivo
     * @return proveedor restaurado
     */
    @PostMapping("/{id}/restaurar")
    public ProveedorResponse restaurar(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return proveedorService.restaurar(id);
    }
}
