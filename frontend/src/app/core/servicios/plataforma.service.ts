import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AdminRestablecer, AuditoriaPlataforma, EmpresaCrear, EmpresaEditar, PruebaAjuste, RestablecerDueno, SedeAgregada, SedeNueva, EmpresaDetalle, GrupoPlataforma, SuperAdmin, SuperAdminNuevo,
  EmpresaPlataforma, EstadoSuscripcion, ModuloPlataforma, Pagina, Plan,
  PlanCambios, PlanNuevo, PagoSuscripcion, PagoSuscripcionNuevo, EstadoPagoSuscripcion, VistaPreviaPago, ResumenPagosSuscripcion,
  SuscripcionEmpresa, VencimientoFijar,
} from '../api/modelos';
import { api, parametros } from '../http/api';

/** Filtros de la lista y del resumen de pagos de suscripción (todos opcionales). */
export interface FiltroPagos {
  empresaId?: number | null;
  estado?: EstadoPagoSuscripcion | null;
  desde?: string | null;
  hasta?: string | null;
}

/** Consola del dueño: empresas, planes, módulos, estado de la suscripción y sus pagos. No toca datos de negocio. */
@Injectable({ providedIn: 'root' })
export class PlataformaService {
  private readonly http = inject(HttpClient);

  empresas(): Observable<EmpresaPlataforma[]> {
    return this.http.get<EmpresaPlataforma[]>(api('/api/plataforma/empresas'));
  }

  /** @param id empresa */
  empresa(id: number): Observable<EmpresaDetalle> {
    return this.http.get<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}`));
  }

  /** Alta de una empresa con su administrador inicial. */
  crear(datos: EmpresaCrear): Observable<EmpresaDetalle> {
    return this.http.post<EmpresaDetalle>(api('/api/plataforma/empresas'), datos);
  }

  /**
   * Edita los datos de la empresa (spec 060).
   *
   * @param id      empresa
   * @param cambios nombre comercial, razón social, NIT, correos, teléfono, subdominio y dirección
   */
  editar(id: number, cambios: EmpresaEditar): Observable<EmpresaDetalle> {
    return this.http.put<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}`), cambios);
  }

  /**
   * Cambia el inicio y los días de la prueba; el fin lo calcula el servidor (409 si la empresa no está en prueba).
   *
   * @param id     empresa
   * @param prueba inicio y días
   */
  ajustarPrueba(id: number, prueba: PruebaAjuste): Observable<EmpresaDetalle> {
    return this.http.put<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}/prueba`), prueba);
  }

  /**
   * Restablece la clave de un administrador de la empresa (204; la clave nunca vuelve).
   *
   * @param id    empresa
   * @param datos correo del administrador, clave nueva con su confirmación y si se reinicia el segundo factor
   */
  restablecerAdmin(id: number, datos: AdminRestablecer): Observable<void> {
    return this.http.post<void>(api(`/api/plataforma/empresas/${id}/administrador/clave`), datos);
  }

  /**
   * Agrega una sede al cliente (spec 065): crea otra empresa en su grupo, vinculada a todos los dueños activos del grupo.
   * Responde 409 {@code SIN_DUENO} si el grupo no tiene dueño activo.
   *
   * @param origenId empresa a la que se le agrega la sede
   * @param datos    solo los datos de la sede (no lleva dueño ni grupo)
   */
  agregarSede(origenId: number, datos: SedeNueva): Observable<SedeAgregada> {
    return this.http.post<SedeAgregada>(api(`/api/plataforma/empresas/${origenId}/sedes`), datos);
  }

  /**
   * Prende o apaga un módulo como excepción al plan.
   *
   * @param id         empresa
   * @param modulo     código del módulo
   * @param habilitado nuevo estado
   */
  modulo(id: number, modulo: string, habilitado: boolean): Observable<EmpresaDetalle> {
    return this.http.put<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}/modulos/${modulo}`), { habilitado });
  }

  /**
   * @param id     empresa
   * @param estado nuevo estado de la suscripción
   * @param motivo motivo (obligatorio al suspender)
   */
  estado(id: number, estado: EstadoSuscripcion, motivo: string): Observable<EmpresaDetalle> {
    return this.http.patch<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}/estado`), { estado, motivo });
  }

  planes(): Observable<Plan[]> {
    return this.http.get<Plan[]>(api('/api/plataforma/planes'));
  }

  /** @param plan código, nombre y módulos que incluye */
  crearPlan(plan: PlanNuevo): Observable<Plan> {
    return this.http.post<Plan>(api('/api/plataforma/planes'), plan);
  }

  /** @param id plan; @param cambios nombre, módulos o estado activo */
  editarPlan(id: number, cambios: PlanCambios): Observable<Plan> {
    return this.http.put<Plan>(api(`/api/plataforma/planes/${id}`), cambios);
  }

  /** Catálogo de módulos que se pueden vender. */
  modulos(): Observable<ModuloPlataforma[]> {
    return this.http.get<ModuloPlataforma[]>(api('/api/plataforma/modulos'));
  }

  /** @param id empresa; @param planCodigo plan nuevo */
  cambiarPlan(id: number, planCodigo: string): Observable<EmpresaDetalle> {
    return this.http.put<EmpresaDetalle>(api(`/api/plataforma/empresas/${id}/plan`), { planCodigo });
  }

  /**
   * Auditoría global de la plataforma (accesos, altas, planes, módulos y estados).
   *
   * @param empresaId filtro opcional
   * @param pagina    número de página
   */
  auditoria(empresaId: number | null, pagina: number): Observable<Pagina<AuditoriaPlataforma>> {
    return this.http.get<Pagina<AuditoriaPlataforma>>(api('/api/plataforma/auditoria'),
      { params: parametros({ empresaId, page: pagina, size: 30, sort: 'creadoEn,desc' }) });
  }

  /**
   * Pagos de suscripción, de 20 en 20 y del más reciente al más antiguo (spec 061).
   *
   * @param filtro filtros opcionales
   * @param pagina número de página (desde 0)
   */
  pagos(filtro: FiltroPagos, pagina: number): Observable<Pagina<PagoSuscripcion>> {
    return this.http.get<Pagina<PagoSuscripcion>>(api('/api/plataforma/pagos'),
      { params: parametros({ ...filtro, page: pagina, size: 20 }) });
  }

  /**
   * Totales por estado y total recibido, sumados por el servidor con los mismos filtros de la lista.
   *
   * @param filtro filtros opcionales
   */
  resumenPagos(filtro: FiltroPagos): Observable<ResumenPagosSuscripcion> {
    return this.http.get<ResumenPagosSuscripcion>(api('/api/plataforma/pagos/resumen'), { params: parametros({ ...filtro }) });
  }

  /**
   * Periodo que cubriría un pago recibido de esa empresa y esos meses; lo calcula el servidor.
   *
   * @param empresaId empresa
   * @param meses     meses (1 a 120)
   */
  vistaPrevia(empresaId: number, meses: number): Observable<VistaPreviaPago> {
    return this.http.get<VistaPreviaPago>(api('/api/plataforma/pagos/vista-previa'), { params: parametros({ empresaId, meses }) });
  }

  /** @param pago pago que se registra (solo registro: no se cobra nada) */
  registrarPago(pago: PagoSuscripcionNuevo): Observable<PagoSuscripcion> {
    return this.http.post<PagoSuscripcion>(api('/api/plataforma/pagos'), pago);
  }

  /**
   * @param id     pago
   * @param estado EN_PROCESO o RECIBIDO
   */
  cambiarEstadoPago(id: number, estado: EstadoPagoSuscripcion): Observable<PagoSuscripcion> {
    return this.http.patch<PagoSuscripcion>(api(`/api/plataforma/pagos/${id}/estado`), { estado });
  }

  /**
   * @param id     pago
   * @param motivo motivo de la anulación (obligatorio)
   */
  anularPago(id: number, motivo: string): Observable<PagoSuscripcion> {
    return this.http.post<PagoSuscripcion>(api(`/api/plataforma/pagos/${id}/anular`), { motivo });
  }

  /** @param id empresa; vencimiento, situación, días y último pago, calculados por el servidor */
  suscripcion(id: number): Observable<SuscripcionEmpresa> {
    return this.http.get<SuscripcionEmpresa>(api(`/api/plataforma/empresas/${id}/suscripcion`));
  }

  /** @param id empresa; todos sus pagos de suscripción */
  pagosDeEmpresa(id: number): Observable<PagoSuscripcion[]> {
    return this.http.get<PagoSuscripcion[]>(api(`/api/plataforma/empresas/${id}/pagos`));
  }

  /**
   * Fija el vencimiento a mano (no cambia el estado); queda en la auditoría con el motivo.
   *
   * @param id    empresa
   * @param datos nueva fecha y motivo
   */
  fijarVencimiento(id: number, datos: VencimientoFijar): Observable<SuscripcionEmpresa> {
    return this.http.put<SuscripcionEmpresa>(api(`/api/plataforma/empresas/${id}/vencimiento`), datos);
  }

  /** Grupos de empresas con sus empresas y sus super administradores (spec 035). */
  grupos(): Observable<GrupoPlataforma[]> {
    return this.http.get<GrupoPlataforma[]>(api('/api/plataforma/grupos'));
  }

  /** @param nombre nombre del grupo nuevo */
  crearGrupo(nombre: string): Observable<GrupoPlataforma> {
    return this.http.post<GrupoPlataforma>(api('/api/plataforma/grupos'), { nombre });
  }

  /**
   * Cambia el nombre de un grupo (spec 064; 409 {@code GRUPO_DUPLICADO} si otro ya se llama así).
   *
   * @param id     grupo
   * @param nombre nombre nuevo
   */
  renombrarGrupo(id: number, nombre: string): Observable<GrupoPlataforma> {
    return this.http.patch<GrupoPlataforma>(api(`/api/plataforma/grupos/${id}`), { nombre });
  }

  /**
   * Elimina un grupo vacío (spec 064; 409 {@code GRUPO_CON_DATOS} si tiene empresas, dueños o traslados).
   *
   * @param id grupo
   */
  eliminarGrupo(id: number): Observable<void> {
    return this.http.delete<void>(api(`/api/plataforma/grupos/${id}`));
  }

  /**
   * Asigna una empresa a un grupo o la saca de él (409 {@code TRASLADOS_EN_TRANSITO} si tiene traslados sin cerrar).
   *
   * @param empresaId empresa
   * @param grupoId   grupo destino; {@code null} la saca de su grupo
   */
  asignarEmpresa(empresaId: number, grupoId: number | null): Observable<{ empresaId?: number; grupoId?: number }> {
    return this.http.put<{ empresaId?: number; grupoId?: number }>(api(`/api/plataforma/empresas/${empresaId}/grupo`), { grupoId });
  }

  /**
   * @param grupoId grupo
   * @param datos   nombre, correo y clave fuerte
   */
  crearSuperAdmin(grupoId: number, datos: SuperAdminNuevo): Observable<SuperAdmin> {
    return this.http.post<SuperAdmin>(api(`/api/plataforma/grupos/${grupoId}/super-admin`), datos);
  }

  /**
   * @param grupoId grupo
   * @param id      super administrador
   * @param activo  {@code false} lo desactiva y corta sus sesiones
   */
  estadoSuperAdmin(grupoId: number, id: number, activo: boolean): Observable<SuperAdmin> {
    return this.http.patch<SuperAdmin>(api(`/api/plataforma/grupos/${grupoId}/super-admin/${id}`), { activo });
  }

  /**
   * @param grupoId grupo
   * @param id      super administrador que vuelve a configurar su segundo factor
   */
  reiniciarMfaSuperAdmin(grupoId: number, id: number): Observable<SuperAdmin> {
    return this.http.post<SuperAdmin>(api(`/api/plataforma/grupos/${grupoId}/super-admin/${id}/reiniciar-mfa`), {});
  }

  /**
   * Restablece la clave de un dueño (spec 065; 204, la clave nunca vuelve): corta sus sesiones en todas las sedes.
   *
   * @param grupoId grupo
   * @param id      dueño
   * @param datos   clave nueva con su confirmación y si se reinicia el segundo factor
   */
  restablecerDueno(grupoId: number, id: number, datos: RestablecerDueno): Observable<void> {
    return this.http.post<void>(api(`/api/plataforma/grupos/${grupoId}/super-admin/${id}/clave`), datos);
  }
}
