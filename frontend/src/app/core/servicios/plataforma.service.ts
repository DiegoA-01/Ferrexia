import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AdminRestablecer, AuditoriaPlataforma, EmpresaCrear, EmpresaEditar, PruebaAjuste, SedeAgregada, SedeNueva, EmpresaDetalle, GrupoPlataforma, SuperAdmin, SuperAdminNuevo,
  EmpresaPlataforma, EstadoSuscripcion, ModuloPlataforma, Pagina, Plan,
  PlanCambios, PlanNuevo,
} from '../api/modelos';
import { api, parametros } from '../http/api';

/** Consola del dueño: empresas, planes, módulos y estado de la suscripción. No toca datos de negocio. */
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
   * Agrega una sede al cliente: crea otra empresa en su grupo (y el grupo y su super administrador si hacen falta).
   *
   * @param origenId empresa a la que se le agrega la sede
   * @param datos    la sede, y el grupo y el super administrador cuando el servidor los pide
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

  /** Grupos de empresas con sus empresas y sus super administradores (spec 035). */
  grupos(): Observable<GrupoPlataforma[]> {
    return this.http.get<GrupoPlataforma[]>(api('/api/plataforma/grupos'));
  }

  /** @param nombre nombre del grupo nuevo */
  crearGrupo(nombre: string): Observable<GrupoPlataforma> {
    return this.http.post<GrupoPlataforma>(api('/api/plataforma/grupos'), { nombre });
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
}
