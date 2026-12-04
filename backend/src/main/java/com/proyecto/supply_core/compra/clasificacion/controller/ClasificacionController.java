package com.proyecto.supply_core.compra.clasificacion.controller;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionFila;
import com.proyecto.supply_core.compra.clasificacion.dto.CorreccionRequest;
import com.proyecto.supply_core.compra.clasificacion.dto.EtiquetaResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.MatrizResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.ProveedorRiesgoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesRequest;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesResponse;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/**
 * Clasificación de productos (spec 058): matriz de Kraljic, ABC-XYZ, corrección manual, umbrales y proveedores en
 * riesgo. Lo ven el dueño, el jefe de compras, el comprador, el aprobador y auditoría; recalcular, corregir y cambiar
 * los umbrales lo hacen el dueño y el jefe de compras.
 */
@RequiereModulo(Modulos.COMPRAS)
@RestController
@RequestMapping("/api/compras/clasificacion")
@UsuarioInterno
@Validated
public class ClasificacionController {

    private final ClasificacionService service;

    /**
     * @param service clasificación de productos
     */
    public ClasificacionController(ClasificacionService service) {
        this.service = service;
    }

    /** @return los cuatro cuadrantes con sus productos, su gasto y su estrategia */
    @GetMapping("/matriz")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public MatrizResponse matriz() {
        return service.matriz();
    }

    /**
     * Productos clasificados, de más a menos gasto.
     *
     * @param cuadrante   cuadrante efectivo, opcional
     * @param abc         clase ABC, opcional
     * @param xyz         clase XYZ, opcional
     * @param fuenteUnica solo los críticos con un proveedor activo o menos
     * @param q           texto del código o el nombre, opcional
     * @param page        página (desde 0)
     * @param size        tamaño de página (20 por defecto, máximo 100)
     * @return página de clasificaciones
     */
    @GetMapping("/productos")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public PageResponse<ClasificacionFila> productos(@RequestParam(required = false) Cuadrante cuadrante,
            @RequestParam(required = false) String abc, @RequestParam(required = false) String xyz,
            @RequestParam(defaultValue = "false") boolean fuenteUnica, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "debe ser 0 o más") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "debe ser 1 o más")
            @Max(value = 100, message = "el máximo es 100") int size) {
        return service.lista(new ClasificacionService.Filtro(cuadrante, abc, xyz, fuenteUnica, q),
                PageRequest.of(page, size));
    }

    /**
     * Detalle de un producto: factores con sus puntos, historia y proveedores activos de su categoría.
     *
     * @param productoId producto
     * @return detalle
     */
    @GetMapping("/productos/{productoId}")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public ClasificacionDetalle detalle(@PathVariable @Positive(message = "debe ser un id válido") Long productoId) {
        return service.detalle(productoId);
    }

    /**
     * Etiquetas de cuadrante para las pantallas de solicitud, aprobación y adjudicación.
     *
     * @param productoIds productos separados por coma (máximo 200); los ajenos o sin clasificar se omiten
     * @return una etiqueta por producto clasificado
     */
    @GetMapping("/etiquetas")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public List<EtiquetaResponse> etiquetas(@RequestParam List<Long> productoIds) {
        return service.etiquetas(productoIds);
    }

    /** @return resumen del recálculo (la clasificación vigente queda reemplazada y la anterior en la historia) */
    @PostMapping("/recalcular")
    @RequierePermiso(Permisos.KRALJIC_GESTIONAR)
    public RecalculoResponse recalcular() {
        return service.recalcular(SesionActual.usuario().id());
    }

    /**
     * Corrige a mano el cuadrante de un producto simple o general.
     *
     * @param productoId producto
     * @param request    cuadrante y justificación
     * @return clasificación vigente
     */
    @PutMapping("/productos/{productoId}/correccion")
    @RequierePermiso(Permisos.KRALJIC_GESTIONAR)
    public ClasificacionFila corregir(@PathVariable @Positive(message = "debe ser un id válido") Long productoId,
            @Valid @RequestBody CorreccionRequest request) {
        return service.corregir(productoId, request.cuadrante(), request.justificacion());
    }

    /**
     * Quita la corrección manual de un producto.
     *
     * @param productoId producto
     * @return clasificación vigente
     */
    @DeleteMapping("/productos/{productoId}/correccion")
    @RequierePermiso(Permisos.KRALJIC_GESTIONAR)
    @ResponseStatus(HttpStatus.OK)
    public ClasificacionFila quitarCorreccion(
            @PathVariable @Positive(message = "debe ser un id válido") Long productoId) {
        return service.quitarCorreccion(productoId);
    }

    /** @return umbrales de la clasificación de la empresa */
    @GetMapping("/umbrales")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public UmbralesResponse umbrales() {
        return service.umbrales();
    }

    /**
     * Cambia los umbrales; no recalcula, se aplican en el próximo recálculo.
     *
     * @param request umbrales nuevos
     * @return umbrales guardados
     */
    @PutMapping("/umbrales")
    @RequierePermiso(Permisos.KRALJIC_GESTIONAR)
    public UmbralesResponse cambiarUmbrales(@Valid @RequestBody UmbralesRequest request) {
        return service.cambiarUmbrales(request);
    }

    /** @return proveedores con compras en 12 meses, de mayor a menor riesgo */
    @GetMapping("/proveedores-riesgo")
    @RequierePermiso(Permisos.KRALJIC_VER)
    public List<ProveedorRiesgoResponse> proveedoresEnRiesgo() {
        return service.proveedoresEnRiesgo();
    }
}
