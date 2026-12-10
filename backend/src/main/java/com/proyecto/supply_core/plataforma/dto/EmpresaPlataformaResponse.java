package com.proyecto.supply_core.plataforma.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento;

/**
 * Empresa cliente tal como la ve la consola de la plataforma: sus datos de contrato y su suscripción, nunca datos de
 * negocio.
 *
 * @param id                 id
 * @param razonSocial        nombre legal
 * @param nit                NIT
 * @param plan               código del plan
 * @param planNombre         nombre del plan
 * @param estado             estado de la suscripción
 * @param motivoEstado       motivo del último cambio de estado
 * @param creadoEn           fecha de alta de la empresa
 * @param nombreComercial    marca que ve el cliente (spec 060)
 * @param correoEmpresa      correo de contacto de la empresa
 * @param telefonoAdmin      teléfono del administrador
 * @param correoEmergencia   correo de emergencia ({@code null} si no tiene)
 * @param subdominio         subdominio del POS ({@code null} si no tiene)
 * @param direccionPrincipal dirección de la empresa
 * @param grupoId            grupo al que pertenece ({@code null} si no tiene)
 * @param inicioPeriodo      inicio del periodo de la suscripción ({@code null} en las anteriores a la V75)
 * @param diasPrueba         días de prueba ({@code null} si no empezó en prueba)
 * @param venceEn            primer día sin servicio pagado; en prueba es el día en que termina ({@code null} si no
 *                           tiene vencimiento)
 * @param situacion          situación frente al vencimiento (AL_DIA, POR_VENCER, EN_GRACIA...; spec 061)
 */
public record EmpresaPlataformaResponse(Long id, String razonSocial, String nit, String plan,
        String planNombre, EstadoSuscripcion estado, String motivoEstado, LocalDateTime creadoEn,
        String nombreComercial, String correoEmpresa, String telefonoAdmin, String correoEmergencia,
        String subdominio, String direccionPrincipal, Long grupoId, LocalDate inicioPeriodo, Integer diasPrueba,
        LocalDate venceEn, Situacion situacion) {

    /**
     * Convierte la empresa y su suscripción con la fecha de hoy del sistema.
     *
     * @param e empresa
     * @param s suscripción (con plan cargado)
     * @return DTO
     */
    public static EmpresaPlataformaResponse of(Empresa e, Suscripcion s) {
        return of(e, s, LocalDate.now());
    }

    /**
     * Convierte la empresa y su suscripción; la situación frente al vencimiento se calcula con {@code hoy}.
     *
     * @param e   empresa
     * @param s   suscripción (con plan cargado)
     * @param hoy día de hoy (el reloj del servicio)
     * @return DTO
     */
    public static EmpresaPlataformaResponse of(Empresa e, Suscripcion s, LocalDate hoy) {
        return new EmpresaPlataformaResponse(e.getId(), e.getRazonSocial(), e.getNit(),
                s.getPlan().getCodigo(), s.getPlan().getNombre(), s.getEstado(), s.getMotivoEstado(), e.getCreadoEn(),
                e.getNombreComercial(), e.getCorreoEmpresa(), e.getTelefonoAdmin(), e.getCorreoEmergencia(),
                e.getSubdominio(), e.getDireccionPrincipal(), e.getGrupoId(), s.getInicioPeriodo(), s.getDiasPrueba(),
                s.getVenceEn(), ReglaVencimiento.situacion(s.getEstado(), s.getVenceEn(), hoy));
    }
}
