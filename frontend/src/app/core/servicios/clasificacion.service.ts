import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  ClasificacionDetalle, ClasificacionFila, Cuadrante, EtiquetaCuadrante, MatrizClasificacion, Pagina, ProveedorRiesgo,
  RecalculoClasificacion, UmbralesClasificacion, UmbralesNuevos,
} from '../api/modelos';
import { api, parametros } from '../http/api';

/** Filtros de la lista de productos clasificados. */
export interface FiltroClasificacion {
  cuadrante: Cuadrante | null; abc: string | null; xyz: string | null; fuenteUnica: boolean; q: string; page: number; size: number;
}

/** Clasificación de productos: matriz de Kraljic y ABC-XYZ (spec 058). Toda cifra la calcula el backend. */
@Injectable({ providedIn: 'root' })
export class ClasificacionService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/compras/clasificacion';

  /** @returns los cuatro cuadrantes con sus conteos y su estrategia */
  matriz(): Observable<MatrizClasificacion> {
    return this.http.get<MatrizClasificacion>(api(`${this.base}/matriz`));
  }

  /** @param f filtros y página @returns la página de unidades clasificadas */
  productos(f: FiltroClasificacion): Observable<Pagina<ClasificacionFila>> {
    return this.http.get<Pagina<ClasificacionFila>>(api(`${this.base}/productos`),
      { params: parametros({ ...f, fuenteUnica: f.fuenteUnica ? true : null }) });
  }

  /** @param productoId producto @returns factores, historia y proveedores de la unidad */
  detalle(productoId: number): Observable<ClasificacionDetalle> {
    return this.http.get<ClasificacionDetalle>(api(`${this.base}/productos/${productoId}`));
  }

  /** @param ids productos (máximo 200) @returns la etiqueta de cuadrante de los que tienen */
  etiquetas(ids: number[]): Observable<EtiquetaCuadrante[]> {
    return this.http.get<EtiquetaCuadrante[]>(api(`${this.base}/etiquetas`), { params: parametros({ productoIds: ids.join(',') }) });
  }

  /** @returns el resultado del recálculo de toda la empresa */
  recalcular(): Observable<RecalculoClasificacion> {
    return this.http.post<RecalculoClasificacion>(api(`${this.base}/recalcular`), {});
  }

  /** @param productoId producto @param cuadrante cuadrante elegido @param justificacion de 10 a 500 caracteres */
  corregir(productoId: number, cuadrante: Cuadrante, justificacion: string): Observable<ClasificacionFila> {
    return this.http.put<ClasificacionFila>(api(`${this.base}/productos/${productoId}/correccion`), { cuadrante, justificacion });
  }

  /** @param productoId producto cuya corrección manual se quita */
  quitarCorreccion(productoId: number): Observable<ClasificacionFila> {
    return this.http.delete<ClasificacionFila>(api(`${this.base}/productos/${productoId}/correccion`));
  }

  /** @returns los umbrales de la empresa */
  umbrales(): Observable<UmbralesClasificacion> {
    return this.http.get<UmbralesClasificacion>(api(`${this.base}/umbrales`));
  }

  /** @param u umbrales nuevos @returns los umbrales guardados */
  cambiarUmbrales(u: UmbralesNuevos): Observable<UmbralesClasificacion> {
    return this.http.put<UmbralesClasificacion>(api(`${this.base}/umbrales`), u);
  }

  /** @returns los proveedores con su nivel de riesgo */
  proveedoresEnRiesgo(): Observable<ProveedorRiesgo[]> {
    return this.http.get<ProveedorRiesgo[]>(api(`${this.base}/proveedores-riesgo`));
  }

  /** @param f filtros actuales @returns el Excel de la lista */
  exportar(f: Omit<FiltroClasificacion, 'page' | 'size'>): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/compras/clasificacion'),
      { params: parametros({ ...f, fuenteUnica: f.fuenteUnica ? true : null, formato: 'xlsx' }), responseType: 'blob' });
  }
}
