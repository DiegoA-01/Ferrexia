import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AgrupacionVenta, AnulacionesReporte, CajaReporte, Cuadre, Pagina, PeriodoTablero, TableroVentas, TableroVentasResumen, VentaReporte, VentaSinExistencia, VentasTurnoReporte,
} from '../api/modelos';
import { api, parametros } from '../http/api';

/** Reportes de ventas y caja, bloque de ventas del tablero y cuadre diario (spec 009). Todo lo calcula el backend. */
@Injectable({ providedIn: 'root' })
export class ReportesVentasService {
  private readonly http = inject(HttpClient);

  /** @param desde fecha ISO; @param hasta fecha ISO; @param agrupar agrupación; @param sedeId sede (null = toda la empresa) */
  ventas(desde: string | null, hasta: string | null, agrupar: AgrupacionVenta, sedeId: number | null = null): Observable<VentaReporte> {
    return this.http.get<VentaReporte>(api('/api/reportes/ventas'), { params: parametros({ desde, hasta, agrupar, sedeId }) });
  }

  /** @param desde fecha ISO; @param hasta fecha ISO */
  caja(desde: string | null, hasta: string | null): Observable<CajaReporte> {
    return this.http.get<CajaReporte>(api('/api/reportes/caja'), { params: parametros({ desde, hasta }) });
  }

  /**
   * Ventas anuladas (spec 049): el periodo va por la fecha de la anulación.
   *
   * @param f      filtro (fechas ISO, caja, cajero, quien anuló y sede; null = todos)
   * @param pagina página (desde 0)
   */
  anuladas(f: FiltroAnuladas, pagina = 0): Observable<AnulacionesReporte> {
    return this.http.get<AnulacionesReporte>(api('/api/reportes/ventas/anuladas'), { params: parametros({ ...f, page: pagina, size: 15 }) });
  }

  /** @param formato xlsx o pdf; @param f mismo filtro de la pantalla */
  exportarAnuladas(formato: 'xlsx' | 'pdf', f: FiltroAnuladas): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/reportes/ventas/anuladas'), { params: parametros({ formato, ...f }), responseType: 'blob' });
  }

  /** @param desde fecha ISO; @param hasta fecha ISO; @param estado PENDIENTE, REGULARIZADA o ANULADA (null = todos) (spec 030) */
  ventasSinExistencia(desde: string | null, hasta: string | null, estado: string | null): Observable<VentaSinExistencia[]> {
    return this.http.get<VentaSinExistencia[]>(api('/api/reportes/ventas-sin-existencia'), { params: parametros({ desde, hasta, estado }) });
  }

  /** @param desde fecha ISO; @param hasta fecha ISO; @param cajaId solo esa caja (null = todas) */
  ventasPorTurno(desde: string | null, hasta: string | null, cajaId: number | null): Observable<VentasTurnoReporte> {
    return this.http.get<VentasTurnoReporte>(api('/api/reportes/caja/turnos'), { params: parametros({ desde, hasta, cajaId }) });
  }

  /** @param desde fecha ISO; @param hasta fecha ISO; @param cajaId solo esa caja (null = todas) */
  exportarVentasPorTurno(desde: string | null, hasta: string | null, cajaId: number | null): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/reportes/caja/turnos'),
      { params: parametros({ formato: 'xlsx', desde, hasta, cajaId }), responseType: 'blob' });
  }

  /** Bloque de ventas del tablero del dueño. */
  tablero(): Observable<TableroVentas> {
    return this.http.get<TableroVentas>(api('/api/reportes/tablero/ventas'));
  }

  /**
   * Resumen de ventas del tablero por periodo (spec 040): medidor, ticket, anuladas y la serie por hora o por día.
   *
   * @param periodo HOY, SEMANA o MES
   * @param medio   medio de pago por el que se filtra la gráfica (null = todos)
   * @param sedeId  sede (null = toda la empresa)
   */
  resumenTablero(periodo: PeriodoTablero, medio: string | null, sedeId: number | null): Observable<TableroVentasResumen> {
    return this.http.get<TableroVentasResumen>(api('/api/reportes/tablero/ventas/resumen'), { params: parametros({ periodo, medio, sedeId }) });
  }

  /** @param soloDescuadres solo los días que no cuadran; @param pagina página */
  cuadres(soloDescuadres: boolean, pagina = 0): Observable<Pagina<Cuadre>> {
    return this.http.get<Pagina<Cuadre>>(api('/api/reportes/cuadre'), { params: parametros({ soloDescuadres, page: pagina }) });
  }

  /** @param fecha día ISO que se vuelve a revisar */
  revisar(fecha: string): Observable<Cuadre> {
    return this.http.post<Cuadre>(api(`/api/reportes/cuadre/${fecha}`), {});
  }

  /** @param formato xlsx o pdf; @param desde fecha ISO; @param hasta fecha ISO; @param agrupar agrupación; @param sedeId sede (null = toda la empresa) */
  exportarVentas(formato: 'xlsx' | 'pdf', desde: string | null, hasta: string | null, agrupar: AgrupacionVenta,
    sedeId: number | null = null): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/reportes/ventas'),
      { params: parametros({ formato, desde, hasta, agrupar, sedeId }), responseType: 'blob' });
  }

  /** @param formato xlsx o pdf; @param desde fecha ISO; @param hasta fecha ISO */
  exportarCaja(formato: 'xlsx' | 'pdf', desde: string | null, hasta: string | null): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/reportes/caja'), { params: parametros({ formato, desde, hasta }), responseType: 'blob' });
  }
}

/** Filtro del reporte de ventas anuladas (spec 049); lo que va vacío no se envía. */
export interface FiltroAnuladas {
  desde: string | null;
  hasta: string | null;
  cajaId: number | null;
  cajeroId: number | null;
  anuladaPorId: number | null;
  sedeId: number | null;
}
