package com.proyecto.supply_core.inventario.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.inventario.entity.ProductoPresentacion;

/** Presentaciones de productos ({@code @TenantId}), spec 045. */
public interface ProductoPresentacionRepository extends JpaRepository<ProductoPresentacion, Long> {

    /**
     * @param productoId producto
     * @return sus presentaciones, de la más chica a la más grande
     */
    List<ProductoPresentacion> findByProductoIdOrderByCantidadAscIdAsc(Long productoId);

    /**
     * @param productoIds productos
     * @return presentaciones activas de esos productos, de la más chica a la más grande
     */
    List<ProductoPresentacion> findByProductoIdInAndActivoTrueOrderByCantidadAscIdAsc(Collection<Long> productoIds);

    /**
     * @param codigoBarras código leído
     * @return la presentación activa con ese código, si existe
     */
    Optional<ProductoPresentacion> findFirstByCodigoBarrasAndActivoTrue(String codigoBarras);

    /**
     * @param codigoBarras código
     * @param id           presentación que se edita ({@code null} al crear, se usa -1)
     * @return {@code true} si otra presentación de la empresa ya lo usa
     */
    boolean existsByCodigoBarrasAndIdNot(String codigoBarras, Long id);

    /**
     * @param productoId producto
     * @param nombre     nombre
     * @param id         presentación que se edita (-1 al crear)
     * @return {@code true} si el producto ya tiene otra presentación con ese nombre
     */
    boolean existsByProductoIdAndNombreIgnoreCaseAndIdNot(Long productoId, String nombre, Long id);

    /**
     * Indica si alguna presentación (activa o inactiva) de un producto no eliminado de la empresa usa el código de barras.
     * Hibernate filtra las dos entidades por empresa con {@code @TenantId}.
     *
     * @param codigoBarras código de barras
     * @return {@code true} si ya está en uso por una presentación
     */
    @Query("select count(x) > 0 from ProductoPresentacion x, Producto p where p.id = x.productoId "
            + "and x.codigoBarras = :codigoBarras and p.eliminadoEn is null")
    boolean codigoBarrasEnUsoPorPresentacion(@Param("codigoBarras") String codigoBarras);
}
