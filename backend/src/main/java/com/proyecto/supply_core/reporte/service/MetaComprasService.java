package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.reporte.dto.MetaComprasResponse;
import com.proyecto.supply_core.reporte.entity.MetaCompras;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;
import com.proyecto.supply_core.reporte.repository.MetaComprasRepository;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * Metas de los indicadores de compras (spec 057). Sin meta propia vale la inicial del sistema; cambiarla cierra la
 * vigente y deja el cambio en la auditoría.
 */
@Service
public class MetaComprasService {

    private final MetaComprasRepository repository;
    private final AuditoriaService auditoriaService;

    /**
     * @param repository       metas
     * @param auditoriaService registro de cambios
     */
    public MetaComprasService(MetaComprasRepository repository, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.auditoriaService = auditoriaService;
    }

    /** @return la meta vigente de cada indicador, en el orden del enum */
    @Transactional(readOnly = true)
    public List<MetaComprasResponse> vigentes() {
        Map<IndicadorCompras, MetaCompras> propias = new EnumMap<>(IndicadorCompras.class);
        repository.findByVigenteHastaIsNull().forEach(m -> propias.putIfAbsent(m.getIndicador(), m));
        return Arrays.stream(IndicadorCompras.values()).map(i -> respuesta(i, propias.get(i))).toList();
    }

    /**
     * @param indicador indicador
     * @return valor de la meta vigente (la propia o la inicial)
     */
    @Transactional(readOnly = true)
    public BigDecimal valorVigente(IndicadorCompras indicador) {
        return repository.findFirstByIndicadorAndVigenteHastaIsNullOrderByVigenteDesdeDesc(indicador)
                .map(MetaCompras::getValorMeta).orElse(indicador.metaInicial());
    }

    /**
     * Pone una meta nueva y cierra la vigente.
     *
     * @param indicador indicador
     * @param valor     nueva meta
     * @return meta vigente después del cambio
     */
    @Transactional
    public MetaComprasResponse cambiar(IndicadorCompras indicador, BigDecimal valor) {
        LocalDateTime ahora = LocalDateTime.now();
        BigDecimal anterior = valorVigente(indicador);
        repository.findByVigenteHastaIsNull().stream().filter(m -> m.getIndicador() == indicador)
                .forEach(m -> m.setVigenteHasta(ahora));
        MetaCompras nueva = new MetaCompras();
        nueva.setIndicador(indicador);
        nueva.setValorMeta(valor);
        nueva.setVigenteDesde(ahora);
        nueva.setUsuarioId(SesionActual.usuario().id());
        MetaCompras guardada = repository.save(nueva);
        auditoriaService.exito(AccionAuditoria.META_COMPRAS_CAMBIAR, EntidadAuditada.META_COMPRAS, guardada.getId(),
                "indicador=" + indicador + ", antes=" + anterior.toPlainString() + ", ahora=" + valor.toPlainString());
        return respuesta(indicador, guardada);
    }

    private static MetaComprasResponse respuesta(IndicadorCompras i, MetaCompras m) {
        return new MetaComprasResponse(i.name(), i.nombre(), i.unidad(), i.mayorEsMejor(),
                m == null ? i.metaInicial() : m.getValorMeta(), m != null, m == null ? null : m.getVigenteDesde());
    }
}
