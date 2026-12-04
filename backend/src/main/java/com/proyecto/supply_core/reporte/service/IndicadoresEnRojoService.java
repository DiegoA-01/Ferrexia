package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras.Semaforo;
import com.proyecto.supply_core.security.context.Roles;

/**
 * Aviso mensual (spec 057): al cerrar un mes, si algún indicador de compras quedó en rojo, avisa al dueño y al jefe
 * de compras en un solo mensaje.
 */
@Service
public class IndicadoresEnRojoService {

    private final IndicadoresComprasService indicadoresService;
    private final MetaComprasService metaService;
    private final NotificacionService notificacionService;

    /**
     * @param indicadoresService  cálculo de los indicadores
     * @param metaService         metas vigentes
     * @param notificacionService avisos internos
     */
    public IndicadoresEnRojoService(IndicadoresComprasService indicadoresService, MetaComprasService metaService,
            NotificacionService notificacionService) {
        this.indicadoresService = indicadoresService;
        this.metaService = metaService;
        this.notificacionService = notificacionService;
    }

    /**
     * @param mes mes cerrado
     * @return indicadores en rojo (vacío si no se avisó nada)
     */
    @Transactional(readOnly = true)
    public List<IndicadorCompras> avisar(YearMonth mes) {
        List<IndicadorCompras> enRojo = new ArrayList<>();
        StringBuilder texto = new StringBuilder("Indicadores de compras de ").append(mes).append(" por debajo de la meta:");
        for (IndicadorCompras i : IndicadorCompras.values()) {
            BigDecimal meta = metaService.valorVigente(i);
            BigDecimal valor = indicadoresService.calcular(i, mes).valor();
            if (i.semaforo(valor, meta) == Semaforo.ROJO) {
                enRojo.add(i);
                texto.append("\n- ").append(i.nombre()).append(": ").append(valor.toPlainString()).append(' ')
                        .append(i.unidad()).append(" (meta ").append(meta.toPlainString()).append(' ')
                        .append(i.unidad()).append(')');
            }
        }
        if (!enRojo.isEmpty()) {
            notificacionService.notificarRoles(List.of(Roles.ADMIN_SISTEMA, Roles.ADMIN_COMPRAS),
                    EventoNotificacion.INDICADOR_EN_ROJO, texto.toString());
        }
        return enRojo;
    }
}
