package com.proyecto.supply_core.recepcion.service;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/**
 * Revisa cada mañana (por defecto a las 7:30) las entregas atrasadas de cada empresa y las avisa (spec 057).
 * La hora se cambia con {@code app.compras.atrasos-cron}; {@code "-"} lo apaga.
 */
@Component
public class EntregasAtrasadasJob {

    private static final Logger log = LoggerFactory.getLogger(EntregasAtrasadasJob.class);

    private final EntregasAtrasadasService service;
    private final EmpresaRepository empresaRepository;

    /**
     * @param service           revisión y aviso de una empresa
     * @param empresaRepository empresas a recorrer
     */
    public EntregasAtrasadasJob(EntregasAtrasadasService service, EmpresaRepository empresaRepository) {
        this.service = service;
        this.empresaRepository = empresaRepository;
    }

    /** Revisa cada empresa con su propio contexto; un error en una no impide revisar las demás. */
    @Scheduled(cron = "${app.compras.atrasos-cron:0 30 7 * * *}")
    public void revisar() {
        List<Long> empresas;
        try {
            empresas = EmpresaContexto.sinEmpresa(empresaRepository::todosLosIds);
        } catch (RuntimeException e) {
            log.error("No se pudo listar las empresas para las entregas atrasadas: {}", e.getMessage(), e);
            return;
        }
        LocalDate hoy = LocalDate.now();
        for (Long empresaId : empresas) {
            try {
                int avisadas = EmpresaContexto.como(empresaId, () -> service.avisar(hoy));
                if (avisadas > 0) {
                    log.info("Entregas atrasadas (empresa {}): {} orden(es) avisada(s)", empresaId, avisadas);
                }
            } catch (RuntimeException e) {
                log.error("Falló la revisión de entregas atrasadas de la empresa {}: {}", empresaId, e.getMessage(), e);
            }
        }
    }
}
