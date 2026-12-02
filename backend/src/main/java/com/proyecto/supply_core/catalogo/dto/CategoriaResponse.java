package com.proyecto.supply_core.catalogo.dto;

import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;

/**
 * Categoría de producto tal como la ve la API (catálogo, registro de proveedores y detalle del proveedor).
 *
 * @param id               id de la categoría
 * @param nombre           nombre visible
 * @param activo           si se puede usar en nuevas operaciones
 * @param productosActivos productos activos de la categoría; solo lo calcula Inventario › Categorías
 *                         (spec 044), en los demás usos vale 0
 */
public record CategoriaResponse(Long id, String nombre, boolean activo, long productosActivos) {

    /**
     * Categoría sin conteo de productos (selectores, proveedores y productos).
     *
     * @param id     id de la categoría
     * @param nombre nombre visible
     * @param activo si se puede usar en nuevas operaciones
     */
    public CategoriaResponse(Long id, String nombre, boolean activo) {
        this(id, nombre, activo, 0);
    }

    /**
     * Convierte la entidad en DTO.
     *
     * @param c categoría
     * @return DTO
     */
    public static CategoriaResponse of(CategoriaProducto c) {
        return new CategoriaResponse(c.getId(), c.getNombre(), c.isActivo());
    }

    /**
     * Convierte la entidad en DTO con su conteo de productos activos.
     *
     * @param c                categoría
     * @param productosActivos productos activos que tiene
     * @return DTO
     */
    public static CategoriaResponse of(CategoriaProducto c, long productosActivos) {
        return new CategoriaResponse(c.getId(), c.getNombre(), c.isActivo(), productosActivos);
    }
}
