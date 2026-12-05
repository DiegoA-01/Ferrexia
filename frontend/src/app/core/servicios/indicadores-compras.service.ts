import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { CalendarioPagos, EntregaAtrasada, IndicadorDetalleFila, IndicadoresCompras, MetaCompras } from '../api/modelos';
import { api, parametros } from '../http/api';

/** Filtro de los indicadores: mes (aaaa-mm) y, opcionales, sede y proveedor. */
export interface FiltroIndicadores { mes: string; sedeId: number | null; proveedorId: number | null; }

/** Indicadores de compras, metas, entregas atrasadas y calendario de pagos (spec 057). */
@Injectable({ providedIn: 'root' })
export class IndicadoresComprasService {
  private readonly http = inject(HttpClient);

  /** @param f mes y filtros @returns los cinco indicadores */
  indicadores(f: FiltroIndicadores): Observable<IndicadoresCompras> {
    return this.http.get<IndicadoresCompras>(api('/api/reportes/indicadores-compras'), { params: parametros({ ...f }) });
  }

  /** @param indicador código @param f mes y filtros @returns lo que explica el indicador */
  detalle(indicador: string, f: FiltroIndicadores): Observable<IndicadorDetalleFila[]> {
    return this.http.get<IndicadorDetalleFila[]>(api(`/api/reportes/indicadores-compras/${indicador}/detalle`), { params: parametros({ ...f }) });
  }

  /**
   * @param formato   xlsx o pdf
   * @param f         mes y filtros de la pantalla
   * @param indicador solo el detalle de este indicador (null = resumen; en PDF con el detalle de todos)
   */
  exportar(formato: 'xlsx' | 'pdf', f: FiltroIndicadores, indicador: string | null = null): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/reportes/indicadores-compras'),
      { params: parametros({ formato, ...f, indicador }), responseType: 'blob' });
  }

  /** @returns la meta vigente de cada indicador */
  metas(): Observable<MetaCompras[]> {
    return this.http.get<MetaCompras[]>(api('/api/reportes/indicadores-compras/metas'));
  }

  /** @param indicador código @param valorMeta nueva meta (la anterior queda cerrada) */
  cambiarMeta(indicador: string, valorMeta: number): Observable<MetaCompras> {
    return this.http.put<MetaCompras>(api(`/api/reportes/indicadores-compras/metas/${indicador}`), { valorMeta });
  }

  /** @returns órdenes que pasaron su fecha de entrega sin recibirse completas */
  atrasadas(): Observable<EntregaAtrasada[]> {
    return this.http.get<EntregaAtrasada[]>(api('/api/recepciones/atrasadas'));
  }

  /** @param proveedorId solo este proveedor (null = todos) @returns facturas por pagar por semana */
  calendarioPagos(proveedorId: number | null = null): Observable<CalendarioPagos> {
    return this.http.get<CalendarioPagos>(api('/api/pagos/calendario'), { params: parametros({ proveedorId }) });
  }
}
