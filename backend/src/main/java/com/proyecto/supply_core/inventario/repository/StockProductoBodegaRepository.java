package com.proyecto.supply_core.inventario.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.inventario.entity.StockProductoBodega;

import jakarta.persistence.LockModeType;

/**
 * Acceso a la tabla {@code stock_producto_bodega}. Para modificar el stock se usa SIEMPRE
 * {@link #crearSiNoExiste} + {@link #bloquear} dentro de la transacción del movimiento.
 */
public interface StockProductoBodegaRepository extends JpaRepository<StockProductoBodega, Long> {

    /**
     * Proyección: stock total de un producto (para calcular varios productos en una sola consulta).
     */
    interface TotalPorProducto {
        /**
         * @return id del producto
         */
        Long getProductoId();

        /**
         * @return suma de la cantidad en todas las bodegas
         */
        BigDecimal getTotal();
    }

    /**
     * Crea la fila con cantidad 0 si no existe; si ya existe no hace nada.
     * Es atómico en MySQL, así dos movimientos simultáneos sobre un par nuevo no chocan.
     *
     * La fila queda en la empresa del contexto (el SQL nativo no pasa por el filtro de Hibernate, por eso
     * la empresa se escribe aquí de forma explícita).
     *
     * @param productoId producto
     * @param bodegaId   bodega
     */
    default void crearSiNoExiste(Long productoId, Long bodegaId) {
        insertarSiNoExiste(EmpresaContexto.requerida(), productoId, bodegaId);
    }

    /**
     * Inserción nativa de {@link #crearSiNoExiste}.
     *
     * @param empresaId  empresa dueña de la fila
     * @param productoId producto
     * @param bodegaId   bodega
     */
    @Modifying
    @Query(value = """
            INSERT INTO stock_producto_bodega (empresa_id, producto_id, bodega_id, cantidad)
            VALUES (:empresaId, :productoId, :bodegaId, 0)
            ON DUPLICATE KEY UPDATE cantidad = cantidad
            """, nativeQuery = true)
    void insertarSiNoExiste(@Param("empresaId") Long empresaId, @Param("productoId") Long productoId,
            @Param("bodegaId") Long bodegaId);

    /**
     * Lee la fila bloqueándola ({@code SELECT ... FOR UPDATE}) hasta el fin de la transacción:
     * un segundo movimiento sobre el mismo producto y bodega espera, así el stock nunca queda negativo.
     *
     * @param productoId producto
     * @param bodegaId   bodega
     * @return fila bloqueada
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockProductoBodega s where s.producto.id = :productoId and s.bodega.id = :bodegaId")
    Optional<StockProductoBodega> bloquear(@Param("productoId") Long productoId, @Param("bodegaId") Long bodegaId);

    /**
     * Stock total de un producto en todas las bodegas.
     *
     * @param productoId producto
     * @return total (0 si no tiene filas)
     */
    @Query("select coalesce(sum(s.cantidad), 0) from StockProductoBodega s where s.producto.id = :productoId")
    BigDecimal totalDeProducto(@Param("productoId") Long productoId);

    /**
     * Existencia total leída con bloqueo ({@code FOR UPDATE}): siempre ve lo último confirmado, aunque la transacción
     * ya haya leído antes. La usa el costo promedio para que dos recepciones a la vez no se pisen.
     *
     * @param empresaId  empresa (SQL nativo: va a mano)
     * @param productoId      producto
     * @param excluirBodegaId bodega que no cuenta (la de averías; {@code null} = ninguna)
     * @return total en las bodegas que cuentan
     */
    @Query(value = "SELECT COALESCE(SUM(cantidad), 0) FROM stock_producto_bodega WHERE empresa_id = :empresaId "
            + "AND producto_id = :productoId AND (:excluir IS NULL OR bodega_id <> :excluir) FOR UPDATE",
            nativeQuery = true)
    BigDecimal existenciaBloqueada(@Param("empresaId") Long empresaId, @Param("productoId") Long productoId,
            @Param("excluir") Long excluirBodegaId);

    /**
     * Stock del producto en las bodegas de una sede.
     *
     * @param productoId producto
     * @param sedeId     sede
     * @return total en la sede (0 si no tiene filas)
     */
    @Query("""
            select coalesce(sum(s.cantidad), 0) from StockProductoBodega s
            where s.producto.id = :productoId and s.bodega.sede.id = :sedeId
            """)
    BigDecimal totalDeProductoEnSede(@Param("productoId") Long productoId, @Param("sedeId") Long sedeId);

    /**
     * Stock del producto en cada sede (las bodegas sin sede no cuentan).
     *
     * @param productoId producto
     * @return una fila por sede con stock registrado
     */
    @Query("""
            select new com.proyecto.supply_core.inventario.dto.StockSede(se.id, se.nombre, sum(s.cantidad))
            from StockProductoBodega s join s.bodega b join b.sede se
            where s.producto.id = :productoId
            group by se.id, se.nombre
            order by se.nombre
            """)
    List<com.proyecto.supply_core.inventario.dto.StockSede> stockPorSede(@Param("productoId") Long productoId);

    /**
     * Totales de varios productos en una sola consulta.
     *
     * @param ids productos
     * @return total por producto (los que no tienen filas no aparecen)
     */
    @Query("""
            select s.producto.id as productoId, sum(s.cantidad) as total
            from StockProductoBodega s where s.producto.id in :ids group by s.producto.id
            """)
    List<TotalPorProducto> totalesDe(@Param("ids") Collection<Long> ids);

    /**
     * Stock total de las variantes de varios productos generales (spec 028), sumado por producto general. Es solo
     * informativo: el producto general no tiene stock propio.
     *
     * @param ids productos generales
     * @return total por producto general (los que no tienen filas no aparecen)
     */
    @Query("""
            select s.producto.agrupador.id as productoId, sum(s.cantidad) as total
            from StockProductoBodega s where s.producto.agrupador.id in :ids group by s.producto.agrupador.id
            """)
    List<TotalPorProducto> totalesDeAgrupadores(@Param("ids") Collection<Long> ids);

    /**
     * Existencias con filtros opcionales.
     *
     * @param productoId producto ({@code null} = todos)
     * @param bodegaId   bodega ({@code null} = todas)
     * @return filas con producto y bodega cargados
     */
    @EntityGraph(attributePaths = { "producto", "producto.unidadMedida", "bodega" })
    @Query("""
            select s from StockProductoBodega s
            where (:productoId is null or s.producto.id = :productoId)
              and (:bodegaId is null or s.bodega.id = :bodegaId)
            order by s.producto.codigo, s.bodega.nombre
            """)
    List<StockProductoBodega> buscar(@Param("productoId") Long productoId, @Param("bodegaId") Long bodegaId);

    /**
     * Indica si una bodega tiene stock (para no desactivarla).
     *
     * @param bodegaId bodega
     * @param minimo   cantidad de referencia (0)
     * @return {@code true} si alguna fila supera el mínimo
     */
    boolean existsByBodegaIdAndCantidadGreaterThan(Long bodegaId, BigDecimal minimo);

    /**
     * Cuenta, por bodega, los productos con existencia mayor que cero (una sola consulta; Hibernate agrega la
     * empresa por {@code @TenantId}).
     *
     * @return filas {@code [bodegaId, cantidad de productos]}; las bodegas sin existencia no aparecen
     */
    @Query("select s.bodega.id, count(s) from StockProductoBodega s where s.cantidad > 0 group by s.bodega.id")
    List<Object[]> productosConExistenciaPorBodega();

    /**
     * Cuenta los productos con existencia mayor que cero en una bodega.
     *
     * @param bodegaId bodega
     * @return cantidad de productos
     */
    @Query("select count(s) from StockProductoBodega s where s.bodega.id = :bodegaId and s.cantidad > 0")
    long productosConExistencia(@Param("bodegaId") Long bodegaId);
}
