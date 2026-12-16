package com.proyecto.supply_core.empresa.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.empresa.entity.CentroCosto;
import com.proyecto.supply_core.empresa.repository.CentroCostoRepository;

/**
 * Centro de costo "General" (spec 063): cada empresa tiene uno, protegido, donde quedan por defecto quienes
 * pueden hacer solicitudes de compra. Trabaja sobre la empresa del contexto ({@code @TenantId}).
 */
@Service
public class CentroCostoGeneral {

    /** Código del centro General en todas las empresas. */
    public static final String CODIGO = "GEN";

    /** Nombre con el que nace el centro General (se puede editar). */
    public static final String NOMBRE = "General";

    private final CentroCostoRepository centroCostoRepository;

    /**
     * @param centroCostoRepository acceso a centros de costo
     */
    public CentroCostoGeneral(CentroCostoRepository centroCostoRepository) {
        this.centroCostoRepository = centroCostoRepository;
    }

    /**
     * Deja el centro General en la empresa del contexto: si ya hay un centro {@code GEN} lo adopta (lo marca del
     * sistema y lo reactiva, conserva su nombre); si no, lo crea. No audita (no hay sesión de empresa en el alta).
     *
     * @return id del centro General
     */
    @Transactional
    public Long asegurar() {
        CentroCosto c = centroCostoRepository.findByCodigoIgnoreCase(CODIGO).orElse(null);
        if (c == null) {
            c = new CentroCosto();
            c.setCodigo(CODIGO);
            c.setNombre(NOMBRE);
            c.setActivo(true);
            c.setSistema(true);
            return centroCostoRepository.saveAndFlush(c).getId();
        }
        c.setSistema(true);
        c.setActivo(true);
        return c.getId();
    }

    /**
     * Id del centro General de la empresa del contexto; lo crea si la empresa nació sin pasar por el alta.
     *
     * @return id del centro General
     */
    @Transactional
    public Long id() {
        return centroCostoRepository.findFirstBySistemaTrue().map(CentroCosto::getId).orElseGet(this::asegurar);
    }
}
