package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

/**
 * Matriz de Kraljic de la empresa (spec 058): cuatro cuadrantes con sus productos y el texto de cada estrategia.
 *
 * @param calculadoEn   fecha del último recálculo; {@code null} si nunca se calculó
 * @param unidades      productos clasificados (simples y generales)
 * @param provisionales de ellos, los que aún no tienen 3 compras en 12 meses
 * @param faltanCompras no hay clasificación o todo es provisional: faltan compras para clasificar
 * @param cuadrantes    los cuatro cuadrantes
 */
public record MatrizResponse(LocalDateTime calculadoEn, int unidades, int provisionales, boolean faltanCompras,
        List<CuadranteResumen> cuadrantes) {

    /**
     * Un cuadrante de la matriz.
     *
     * @param cuadrante         cuadrante
     * @param nombre            nombre para la pantalla
     * @param objetivo          qué se busca
     * @param estrategia        cómo se compran
     * @param accion            qué hacer primero
     * @param productos         productos en el cuadrante (cuenta las correcciones manuales)
     * @param gasto             gasto de 12 meses de esos productos
     * @param fuentesUnicas     de ellos, los críticos con un solo proveedor activo
     * @param bajoMeta          de ellos, los que tienen menos proveedores que el mínimo del cuadrante
     * @param minimoProveedores proveedores mínimos que pide la empresa en este cuadrante
     */
    public record CuadranteResumen(Cuadrante cuadrante, String nombre, String objetivo, String estrategia,
            String accion, int productos, BigDecimal gasto, int fuentesUnicas, int bajoMeta, int minimoProveedores) {
    }
}
