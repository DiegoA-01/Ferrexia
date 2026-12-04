package com.proyecto.supply_core.reporte.service;

import java.time.YearMonth;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;

/**
 * El primer día de cada mes (por defecto a las 8:00) revisa los indicadores de compras del mes que cerró y avisa los
 * que quedaron en rojo (spec 057). La hora se cambia con {@code app.compras.indicadores-cron}; {@code "-"} lo apaga.
 */
@Component
public class IndicadoresEnRojoJob {

    private static final Logger log = LoggerFactory.getLogger(IndicadoresEnRojoJob.class);

    private final IndicadoresEnRojoService service;
    private final EmpresaRepository empresaRepository;

    /**
     * @param service           revisión de una empresa
     * @param empresaRepository empresas a recorrer
     */
    public IndicadoresEnRojoJob(IndicadoresEnRojoService service, EmpresaRepository empresaRepository) {
        this.service = service;
        this.empresaRepository = empresaRepository;
    }

    /** Revisa cada empresa con su propio contexto; un error en una no impide revisar las demás. */
    @Scheduled(cron = "${app.compras.indicadores-cron:0 0 8 1 * *}")
    public void revisar() {
        List<Long> empresas;
        try {
            empresas = EmpresaContexto.sinEmpresa(empresaRepository::todosLosIds);
        } catch (RuntimeException e) {
            log.error("No se pudo listar las empresas para los indicadores de compras: {}", e.getMessage(), e);
            return;
        }
        YearMonth cerrado = YearMonth.now().minusMonths(1);
        for (Long empresaId : empresas) {
            try {
                List<IndicadorCompras> rojos = EmpresaContexto.como(empresaId, () -> service.avisar(cerrado));
                if (!rojos.isEmpty()) {
                    log.info("Indicadores en rojo (empresa {}, {}): {}", empresaId, cerrado, rojos);
                }
            } catch (RuntimeException e) {
                log.error("Falló la revisión de indicadores de la empresa {}: {}", empresaId, e.getMessage(), e);
            }
        }
    }
}
