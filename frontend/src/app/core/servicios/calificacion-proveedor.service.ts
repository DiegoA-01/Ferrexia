import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  Cuadrante, EstadoPlanMejora, EvaluacionPendiente, Pagina, PercepcionProveedor, PeriodoProveedor, PesosCalificacion,
  PesosIndicadores, PesosVigentes, PlanMejora, PlanMejoraCambios, ProcesoPeriodo, RevisionProveedor,
} from '../api/modelos';
import { api, parametros } from '../http/api';

/**
 * Calificación de proveedores por cuadrante (spec 059): pesos y mínimo, periodos, planes de mejora, observación,
 * calendario de evaluaciones y revisiones. Todo puntaje lo calcula el backend; aquí solo se piden y se envían datos.
 */
@Injectable({ providedIn: 'root' })
export class CalificacionProveedorService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/proveedores/calificacion';

  /** @returns las cuatro versiones activas de pesos y el puntaje mínimo de la empresa */
  pesos(): Observable<PesosVigentes> {
    return this.http.get<PesosVigentes>(api(`${this.base}/pesos`));
  }

  /** @param cuadrante cuadrante a cambiar @param pesos seis pesos (el servidor exige que sumen 100) */
  cambiarPesos(cuadrante: Cuadrante, pesos: PesosIndicadores): Observable<PesosCalificacion> {
    return this.http.put<PesosCalificacion>(api(`${this.base}/pesos/${cuadrante}`), pesos);
  }

  /** @param cuadrante filtro opcional @param pagina desde 0 @returns versiones de pesos, las más recientes primero */
  historial(cuadrante: Cuadrante | null, pagina: number): Observable<Pagina<PesosCalificacion>> {
    return this.http.get<Pagina<PesosCalificacion>>(api(`${this.base}/pesos/historial`), { params: parametros({ cuadrante, page: pagina, size: 10 }) });
  }

  /** @param puntajeMinimo mínimo de 0 a 100 @returns pesos vigentes con el mínimo guardado */
  cambiarMinimo(puntajeMinimo: number): Observable<PesosVigentes> {
    return this.http.put<PesosVigentes>(api(`${this.base}/minimo`), { puntajeMinimo });
  }

  /** @param estado filtro opcional @param pagina desde 0 @returns bandeja de planes de mejora de la empresa */
  planes(estado: EstadoPlanMejora | null, pagina: number): Observable<Pagina<PlanMejora>> {
    return this.http.get<Pagina<PlanMejora>>(api(`${this.base}/planes`), { params: parametros({ estado, page: pagina, size: 20 }) });
  }

  /** @returns resumen de procesar el mes anterior */
  procesarMesAnterior(): Observable<ProcesoPeriodo> {
    return this.http.post<ProcesoPeriodo>(api(`${this.base}/periodos/procesar`), {});
  }

  /** @returns los proveedores con su próxima evaluación */
  calendario(): Observable<EvaluacionPendiente[]> {
    return this.http.get<EvaluacionPendiente[]>(api(`${this.base}/calendario`));
  }

  /** @param id proveedor @returns puntaje de cada mes */
  periodos(id: number): Observable<PeriodoProveedor[]> {
    return this.http.get<PeriodoProveedor[]>(api(`/api/proveedores/${id}/periodos`));
  }

  /** @param id proveedor @param pagina desde 0 @returns planes de mejora del proveedor */
  planesDe(id: number, pagina: number): Observable<Pagina<PlanMejora>> {
    return this.http.get<Pagina<PlanMejora>>(api(`/api/proveedores/${id}/planes-mejora`), { params: parametros({ page: pagina, size: 20 }) });
  }

  /** @param id proveedor @param hallazgo lo que se encontró (obligatorio) */
  abrirPlan(id: number, hallazgo: string): Observable<PlanMejora> {
    return this.http.post<PlanMejora>(api(`/api/proveedores/${id}/planes-mejora`), { hallazgo });
  }

  /** @param id proveedor @param planId plan @param cambios acción, responsable y fecha compromiso */
  actualizarPlan(id: number, planId: number, cambios: PlanMejoraCambios): Observable<PlanMejora> {
    return this.http.put<PlanMejora>(api(`/api/proveedores/${id}/planes-mejora/${planId}`), cambios);
  }

  /** @param id proveedor @param planId plan con acción y fecha; envía el aviso al proveedor */
  comunicar(id: number, planId: number): Observable<PlanMejora> {
    return this.http.post<PlanMejora>(api(`/api/proveedores/${id}/planes-mejora/${planId}/comunicar`), {});
  }

  /** @param id proveedor @param planId plan @param resultado CUMPLIDO o INCUMPLIDO @param observacion obligatoria */
  cerrarPlan(id: number, planId: number, resultado: 'CUMPLIDO' | 'INCUMPLIDO', observacion: string): Observable<PlanMejora> {
    return this.http.post<PlanMejora>(api(`/api/proveedores/${id}/planes-mejora/${planId}/cerrar`), { resultado, observacion });
  }

  /** @param id proveedor @param motivo de 10 a 300 caracteres */
  quitarObservacion(id: number, motivo: string): Observable<void> {
    return this.http.post<void>(api(`/api/proveedores/${id}/observacion/quitar`), { motivo });
  }

  /** @param id proveedor @param pagina desde 0 @returns revisiones del calendario */
  revisiones(id: number, pagina: number): Observable<Pagina<RevisionProveedor>> {
    return this.http.get<Pagina<RevisionProveedor>>(api(`/api/proveedores/${id}/revisiones`), { params: parametros({ page: pagina, size: 10 }) });
  }

  /** @param id proveedor @param nota obligatoria @param percepcion solo si el cuadrante es crítico */
  revisar(id: number, nota: string, percepcion: PercepcionProveedor | null): Observable<RevisionProveedor> {
    return this.http.post<RevisionProveedor>(api(`/api/proveedores/${id}/revisiones`), { nota, percepcion: percepcion ?? undefined });
  }
}
