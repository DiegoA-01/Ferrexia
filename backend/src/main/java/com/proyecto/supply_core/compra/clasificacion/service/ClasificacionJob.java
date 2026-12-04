package com.proyecto.supply_core.compra.clasificacion.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/**
 * El día 1 de cada mes (por defecto a las 2:30) recalcula la clasificación de productos de cada empresa (spec 058). La
 * hora se cambia con {@code app.compras.clasificacion-cron}; {@code "-"} lo apaga.
 */
@Component
public class ClasificacionJob {

    private static final Logger log = LoggerFactory.getLogger(ClasificacionJob.class);

    private final ClasificacionService service;
    private final EmpresaRepository empresaRepository;

    /**
     * @param service           recálculo de una empresa
     * @param empresaRepository empresas a recorrer
     */
    public ClasificacionJob(ClasificacionService service, EmpresaRepository empresaRepository) {
        this.service = service;
        this.empresaRepository = empresaRepository;
    }

    /** Recalcula cada empresa con su propio contexto; un error en una no impide recalcular las demás. */
    @Scheduled(cron = "${app.compras.clasificacion-cron:0 30 2 1 * *}")
    public void recalcular() {
        List<Long> empresas;
        try {
            empresas = EmpresaContexto.sinEmpresa(empresaRepository::todosLosIds);
        } catch (RuntimeException e) {
            log.error("No se pudo listar las empresas para la clasificación de productos: {}", e.getMessage(), e);
            return;
        }
        for (Long empresaId : empresas) {
            try {
                RecalculoResponse r = EmpresaContexto.como(empresaId, () -> service.recalcular(null));
                log.info("Clasificación de productos (empresa {}): {} unidades en {} ms", empresaId, r.unidades(),
                        r.duracionMs());
            } catch (RuntimeException e) {
                log.error("Falló la clasificación de productos de la empresa {}: {}", empresaId, e.getMessage(), e);
            }
        }
    }
}
