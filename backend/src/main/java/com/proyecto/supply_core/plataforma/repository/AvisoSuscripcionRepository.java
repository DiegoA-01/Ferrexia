package com.proyecto.supply_core.plataforma.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.plataforma.entity.AvisoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.TipoAvisoSuscripcion;

/** Acceso a la tabla {@code aviso_suscripcion} (de la plataforma). */
public interface AvisoSuscripcionRepository extends JpaRepository<AvisoSuscripcion, Long> {

    /**
     * Indica si ya se envió un aviso de ese tipo para ese vencimiento.
     *
     * @param empresaId empresa
     * @param venceEn   vencimiento al que corresponde el aviso
     * @param tipo      tipo de aviso
     * @return {@code true} si existe alguno
     */
    boolean existsByEmpresaIdAndVenceEnAndTipo(Long empresaId, LocalDate venceEn, TipoAvisoSuscripcion tipo);

    /**
     * Indica si ya se envió un aviso de ese tipo ese día.
     *
     * @param empresaId empresa
     * @param venceEn   vencimiento
     * @param tipo      tipo de aviso
     * @param dia       día del aviso
     * @return {@code true} si existe
     */
    boolean existsByEmpresaIdAndVenceEnAndTipoAndDia(Long empresaId, LocalDate venceEn, TipoAvisoSuscripcion tipo,
            LocalDate dia);

    /**
     * Primer día en que se envió un aviso de ese tipo para ese vencimiento.
     *
     * @param empresaId empresa
     * @param venceEn   vencimiento
     * @param tipo      tipo de aviso
     * @return el día más antiguo, si hay alguno
     */
    @Query("select min(a.dia) from AvisoSuscripcion a where a.empresaId = :empresaId and a.venceEn = :venceEn "
            + "and a.tipo = :tipo")
    Optional<LocalDate> primerDia(@Param("empresaId") Long empresaId, @Param("venceEn") LocalDate venceEn,
            @Param("tipo") TipoAvisoSuscripcion tipo);

    /**
     * Cuántos avisos tiene una empresa (para las pruebas de idempotencia).
     *
     * @param empresaId empresa
     * @return cantidad
     */
    long countByEmpresaId(Long empresaId);

    /**
     * Anota un aviso si no existía (único por empresa, vencimiento, tipo y día). Es un {@code INSERT IGNORE}: si otra
     * instancia ya lo anotó no falla ni deja la transacción marcada para deshacer. Tabla de la plataforma: el
     * {@code empresa_id} va a mano.
     *
     * @param empresaId empresa
     * @param venceEn   vencimiento al que corresponde
     * @param tipo      tipo de aviso ({@code POR_VENCER}, {@code GRACIA} o {@code SUSPENSION})
     * @param dia       día del aviso
     * @return 1 si lo anotó; 0 si ya existía
     */
    @Modifying
    @Query(value = "INSERT IGNORE INTO aviso_suscripcion (empresa_id, vence_en, tipo, dia, destinatarios) "
            + "VALUES (:empresaId, :venceEn, :tipo, :dia, 0)", nativeQuery = true)
    int anotarSiNoExiste(@Param("empresaId") Long empresaId, @Param("venceEn") LocalDate venceEn,
            @Param("tipo") String tipo, @Param("dia") LocalDate dia);

    /**
     * Guarda cuántos administradores recibieron un aviso ya anotado.
     *
     * @param empresaId     empresa
     * @param venceEn       vencimiento
     * @param tipo          tipo de aviso
     * @param dia           día del aviso
     * @param destinatarios cantidad de destinatarios
     * @return filas modificadas
     */
    @Modifying
    @Query(value = "UPDATE aviso_suscripcion SET destinatarios = :destinatarios WHERE empresa_id = :empresaId "
            + "AND vence_en = :venceEn AND tipo = :tipo AND dia = :dia", nativeQuery = true)
    int fijarDestinatarios(@Param("empresaId") Long empresaId, @Param("venceEn") LocalDate venceEn,
            @Param("tipo") String tipo, @Param("dia") LocalDate dia, @Param("destinatarios") int destinatarios);
}
