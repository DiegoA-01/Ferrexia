package com.proyecto.supply_core.empresa.service;

import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.dto.EmpresaRequest;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/** Consulta y edición de los datos de la (única) empresa. */
@Service
public class EmpresaService {

    /** Líneas máximas del pie del tiquete. */
    static final int MAX_LINEAS_PIE = 6;

    private final EmpresaRepository empresaRepository;
    private final AuditoriaService auditoriaService;

    /**
     * @param empresaRepository acceso a la empresa
     * @param auditoriaService  registro de cambios
     */
    public EmpresaService(EmpresaRepository empresaRepository, AuditoriaService auditoriaService) {
        this.empresaRepository = empresaRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Datos de la empresa.
     *
     * @return empresa
     * @throws NoEncontradoException si falta la empresa sembrada en V2
     */
    @Transactional(readOnly = true)
    public EmpresaResponse obtener() {
        return EmpresaResponse.of(buscar());
    }

    /**
     * Actualiza los datos de la empresa. La razón social y el NIT los cambia la plataforma (D58), no este método.
     *
     * @param req datos validados
     * @return empresa actualizada
     * @throws ParametroInvalidoException {@code PIE_DEMASIADO_LARGO} si el pie pasa de 6 líneas
     */
    @Transactional
    public EmpresaResponse actualizar(EmpresaRequest req) {
        Empresa e = buscar();
        String pie = limpiar(req.pieFactura());
        if (pie != null && pie.split("\\R", -1).length > MAX_LINEAS_PIE) {
            throw new ParametroInvalidoException("PIE_DEMASIADO_LARGO",
                    "El pie de factura admite como máximo " + MAX_LINEAS_PIE + " líneas");
        }
        String antes = describir(e);
        // la razón social y el NIT los cambia solo la consola de la plataforma (D58)
        e.setNombreComercial(req.nombreComercial().trim());
        e.setTelefonoPrincipal(limpiar(req.telefonoPrincipal()));
        e.setTelefonoSecundario(limpiar(req.telefonoSecundario()));
        e.setHorarioAtencion(limpiar(req.horarioAtencion()));
        e.setPieFactura(pie);
        e.setDireccionPrincipal(req.direccionPrincipal() == null || req.direccionPrincipal().isBlank()
                ? null : req.direccionPrincipal().trim());
        e.setMonedaBase(req.monedaBase().trim().toUpperCase(Locale.ROOT));
        if (req.topeAnticipoPct() != null) {
            e.setTopeAnticipoPct(req.topeAnticipoPct());
        }
        if (req.toleranciaFacturaPct() != null) {
            e.setToleranciaFacturaPct(req.toleranciaFacturaPct());
        }
        if (req.toleranciaFacturaMonto() != null) {
            e.setToleranciaFacturaMonto(req.toleranciaFacturaMonto());
        }
        if (req.slaAprobacionHoras() != null) {
            e.setSlaAprobacionHoras(req.slaAprobacionHoras());
        }
        if (req.plazoEntregaDiasDefecto() != null) {
            e.setPlazoEntregaDiasDefecto(req.plazoEntregaDiasDefecto());
        }
        if (req.diasSeguridadDefecto() != null) {
            e.setDiasSeguridadDefecto(req.diasSeguridadDefecto());
        }
        if (req.diasCoberturaDefecto() != null) {
            e.setDiasCoberturaDefecto(req.diasCoberturaDefecto());
        }
        if (req.preciosDelegadosCompras() != null) {
            e.setPreciosDelegadosCompras(req.preciosDelegadosCompras());
        }
        if (req.metaVentasDia() != null) {
            // 0 quita la meta (la columna exige > 0 o NULL)
            e.setMetaVentasDia(req.metaVentasDia().signum() == 0 ? null : req.metaVentasDia());
        }
        auditoriaService.exito(AccionAuditoria.EMPRESA_EDITAR, EntidadAuditada.EMPRESA, e.getId(),
                "antes: " + antes + " | después: " + describir(e));
        return EmpresaResponse.of(e);
    }

    /**
     * Recorta un texto opcional y lo vuelve {@code null} si queda vacío.
     *
     * @param texto texto recibido
     * @return texto recortado o {@code null}
     */
    private static String limpiar(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    /**
     * Carga la empresa única.
     *
     * @return entidad
     * @throws NoEncontradoException si no existe (migración V2 no aplicada)
     */
    private Empresa buscar() {
        return empresaRepository.findById(EmpresaContexto.requerida())
                .orElseThrow(() -> new NoEncontradoException("Empresa", EmpresaContexto.requerida()));
    }

    /**
     * Resumen para la auditoría.
     *
     * @param e empresa
     * @return texto con perfil, moneda y reglas
     */
    private static String describir(Empresa e) {
        return "nombreComercial=" + e.getNombreComercial() + ", telefonos=" + e.getTelefonoPrincipal() + "/"
                + e.getTelefonoSecundario() + ", horario=" + e.getHorarioAtencion() + ", pie="
                + (e.getPieFactura() == null ? "no" : e.getPieFactura().length() + " caracteres")
                + ", direccion=" + e.getDireccionPrincipal() + ", moneda=" + e.getMonedaBase()
                + ", topeAnticipoPct=" + e.getTopeAnticipoPct() + ", toleranciaFacturaPct=" + e.getToleranciaFacturaPct()
                + ", toleranciaFacturaMonto=" + e.getToleranciaFacturaMonto() + ", slaAprobacionHoras="
                + e.getSlaAprobacionHoras() + ", plazoEntregaDiasDefecto=" + e.getPlazoEntregaDiasDefecto()
                + ", diasSeguridadDefecto=" + e.getDiasSeguridadDefecto() + ", diasCoberturaDefecto="
                + e.getDiasCoberturaDefecto() + ", preciosDelegadosCompras=" + e.isPreciosDelegadosCompras()
                + ", metaVentasDia=" + e.getMetaVentasDia();
    }
}
