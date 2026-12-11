package com.proyecto.supply_core.proveedor.calificacion.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.proveedor.calificacion.dto.ProcesoPeriodoResponse;

/**
 * Cada día (por defecto a las 3:15) procesa el mes anterior de cada empresa: puntaje de los proveedores, planes de
 * mejora y marca "en observación" (spec 059). Es idempotente: si el mes ya está procesado no hace nada. La hora se
 * cambia con {@code app.proveedores.periodo-cron}; {@code "-"} lo apaga.
 */
@Component
public class PeriodoProveedorJob {

    private static final Logger log = LoggerFactory.getLogger(PeriodoProveedorJob.class);

    private final PeriodoProveedorService service;
    private final EmpresaRepository empresaRepository;

    /**
     * @param service           procesamiento del mes de una empresa
     * @param empresaRepository empresas a recorrer
     */
    public PeriodoProveedorJob(PeriodoProveedorService service, EmpresaRepository empresaRepository) {
        this.service = service;
        this.empresaRepository = empresaRepository;
    }

    /** Procesa el mes anterior de cada empresa con su propio contexto; el error de una no frena a las demás. */
    @Scheduled(cron = "${app.proveedores.periodo-cron:0 15 3 * * *}")
    public void procesar() {
        List<Long> empresas;
        try {
            empresas = EmpresaContexto.sinEmpresa(empresaRepository::todosLosIds);
        } catch (RuntimeException e) {
            log.error("No se pudo listar las empresas para los periodos de proveedores: {}", e.getMessage(), e);
            return;
        }
        for (Long empresaId : empresas) {
            try {
                ProcesoPeriodoResponse r = EmpresaContexto.como(empresaId, () -> service.procesarMesAnterior());
                log.info("Periodos de proveedores (empresa {}): {}", empresaId, r);
            } catch (RuntimeException e) {
                log.error("Falló el periodo de proveedores de la empresa {}: {}", empresaId, e.getMessage(), e);
            }
        }
    }
}
