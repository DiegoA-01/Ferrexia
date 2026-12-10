package com.proyecto.supply_core.plataforma.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.plataforma.entity.PagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;

/** Acceso a la tabla {@code pago_suscripcion} (de la plataforma, sin filtro de empresa automático). */
public interface PagoSuscripcionRepository extends JpaRepository<PagoSuscripcion, Long> {

    /**
     * Total de un estado en el resumen de pagos.
     *
     * @param estado estado del pago
     * @param cantidad cuántos pagos hay en ese estado
     * @param total suma de sus valores
     */
    record TotalPorEstado(EstadoPagoSuscripcion estado, long cantidad, BigDecimal total) {
    }

    /**
     * Pagos con filtros opcionales, el más reciente primero.
     *
     * @param empresaId empresa ({@code null} = todas)
     * @param estado    estado ({@code null} = todos)
     * @param desde     fecha de pago mínima ({@code null} = sin límite)
     * @param hasta     fecha de pago máxima ({@code null} = sin límite)
     * @param pageable  página
     * @return página de pagos
     */
    @Query("""
            select p from PagoSuscripcion p
            where (:empresaId is null or p.empresaId = :empresaId)
              and (:estado is null or p.estado = :estado)
              and (cast(:desde as localdate) is null or p.fechaPago >= :desde)
              and (cast(:hasta as localdate) is null or p.fechaPago <= :hasta)
            order by p.creadoEn desc, p.id desc
            """)
    Page<PagoSuscripcion> buscar(@Param("empresaId") Long empresaId, @Param("estado") EstadoPagoSuscripcion estado,
            @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta, Pageable pageable);

    /**
     * Cantidad y suma de valores por estado, con los mismos filtros que {@link #buscar}. La suma la hace la base sobre
     * {@code DECIMAL}; el total general lo suma Java.
     *
     * @param empresaId empresa ({@code null} = todas)
     * @param estado    estado ({@code null} = todos)
     * @param desde     fecha de pago mínima
     * @param hasta     fecha de pago máxima
     * @return una fila por estado que tenga pagos
     */
    @Query("""
            select new com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository$TotalPorEstado(
                       p.estado, count(p), sum(p.valor))
            from PagoSuscripcion p
            where (:empresaId is null or p.empresaId = :empresaId)
              and (:estado is null or p.estado = :estado)
              and (cast(:desde as localdate) is null or p.fechaPago >= :desde)
              and (cast(:hasta as localdate) is null or p.fechaPago <= :hasta)
            group by p.estado
            """)
    List<TotalPorEstado> sumarPorEstado(@Param("empresaId") Long empresaId,
            @Param("estado") EstadoPagoSuscripcion estado, @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    /**
     * Último pago recibido de una empresa.
     *
     * @param empresaId empresa
     * @param estado    estado buscado (RECIBIDO)
     * @return el pago, si existe
     */
    Optional<PagoSuscripcion> findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(Long empresaId,
            EstadoPagoSuscripcion estado);

    /**
     * Empresa de un pago sin cargar la entidad (así no queda en el contexto de persistencia antes de bloquear la
     * suscripción y el pago se lee fresco después del bloqueo).
     *
     * @param id pago
     * @return id de la empresa, si el pago existe
     */
    @Query("select p.empresaId from PagoSuscripcion p where p.id = :id")
    Optional<Long> empresaDe(@Param("id") Long id);

    /**
     * Historial completo de una empresa, el más reciente primero.
     *
     * @param empresaId empresa
     * @return pagos
     */
    List<PagoSuscripcion> findByEmpresaIdOrderByCreadoEnDescIdDesc(Long empresaId);
}
