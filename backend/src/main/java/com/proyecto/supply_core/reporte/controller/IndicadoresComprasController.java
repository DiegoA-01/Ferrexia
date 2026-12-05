package com.proyecto.supply_core.reporte.controller;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.reporte.dto.IndicadorDetalleFila;
import com.proyecto.supply_core.reporte.dto.IndicadoresComprasResponse;
import com.proyecto.supply_core.reporte.dto.MetaComprasRequest;
import com.proyecto.supply_core.reporte.dto.MetaComprasResponse;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;
import com.proyecto.supply_core.reporte.service.IndicadoresComprasService;
import com.proyecto.supply_core.reporte.service.MetaComprasService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/**
 * Indicadores de compras con meta y semáforo (spec 057): OTIF, días de la solicitud a la orden, ahorro, compras con
 * contrato y días para pagar. Los ven el dueño, el jefe de compras y auditoría; las metas las cambian los dos primeros.
 */
@RequiereModulo(Modulos.REPORTES)
@RestController
@RequestMapping("/api/reportes/indicadores-compras")
@UsuarioInterno
@Validated
public class IndicadoresComprasController {

    private final IndicadoresComprasService indicadoresService;
    private final MetaComprasService metaService;

    /**
     * @param indicadoresService cálculo de los indicadores
     * @param metaService        metas
     */
    public IndicadoresComprasController(IndicadoresComprasService indicadoresService, MetaComprasService metaService) {
        this.indicadoresService = indicadoresService;
        this.metaService = metaService;
    }

    /**
     * Los cinco indicadores de un mes.
     *
     * @param mes         aaaa-mm; si falta, el mes en curso
     * @param sedeId      solo órdenes con destino en esta sede, opcional
     * @param proveedorId solo este proveedor, opcional
     * @return indicadores con el mes anterior, la meta y el semáforo
     */
    @GetMapping
    @RequierePermiso(Permisos.INDICADOR_COMPRAS_VER)
    public IndicadoresComprasResponse indicadores(@RequestParam(required = false) String mes,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long sedeId,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long proveedorId) {
        return indicadoresService.indicadores(mes(mes), sedeId, proveedorId);
    }

    /**
     * Las órdenes, líneas o facturas que explican un indicador.
     *
     * @param indicador   código del indicador
     * @param mes         aaaa-mm; si falta, el mes en curso
     * @param sedeId      sede, opcional
     * @param proveedorId proveedor, opcional
     * @return detalle; primero lo que no ayuda a la meta
     */
    @GetMapping("/{indicador}/detalle")
    @RequierePermiso(Permisos.INDICADOR_COMPRAS_VER)
    public List<IndicadorDetalleFila> detalle(@PathVariable String indicador,
            @RequestParam(required = false) String mes,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long sedeId,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long proveedorId) {
        return indicadoresService.detalle(indicador(indicador), mes(mes), sedeId, proveedorId);
    }

    /** @return la meta vigente de cada indicador */
    @GetMapping("/metas")
    @RequierePermiso(Permisos.INDICADOR_COMPRAS_VER)
    public List<MetaComprasResponse> metas() {
        return metaService.vigentes();
    }

    /**
     * Pone una meta nueva a un indicador; la anterior queda cerrada.
     *
     * @param indicador código del indicador
     * @param request   valor de la meta
     * @return meta vigente
     */
    @PutMapping("/metas/{indicador}")
    @RequierePermiso(Permisos.META_COMPRAS_GESTIONAR)
    public MetaComprasResponse cambiarMeta(@PathVariable String indicador,
            @Valid @RequestBody MetaComprasRequest request) {
        IndicadorCompras i = indicador(indicador);
        if ("%".equals(i.unidad()) && request.valorMeta().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new NegocioException("META_INVALIDA", "Una meta en porcentaje no puede pasar de 100");
        }
        return metaService.cambiar(i, request.valorMeta());
    }

    /**
     * @param codigo código del indicador
     * @return indicador
     * @throws NegocioException si no existe
     */
    public static IndicadorCompras indicador(String codigo) {
        try {
            return IndicadorCompras.valueOf(codigo.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new NegocioException("INDICADOR_DESCONOCIDO", "No existe el indicador " + codigo);
        }
    }

    /**
     * @param mes aaaa-mm; vacío = mes en curso
     * @return mes
     * @throws NegocioException si no tiene el formato
     */
    public static YearMonth mes(String mes) {
        if (mes == null || mes.isBlank()) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(mes.trim());
        } catch (DateTimeParseException e) {
            throw new NegocioException("MES_INVALIDO", "El mes debe venir como aaaa-mm");
        }
    }
}
