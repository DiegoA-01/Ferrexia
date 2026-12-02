import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AnulacionFila, AnulacionesReporte, Venta } from '../../core/api/modelos';
import { FechaPipe, NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { FiltroAnuladas, ReportesVentasService } from '../../core/servicios/reportes-ventas.service';
import { VentaService } from '../../core/servicios/venta.service';
import { Avisos, descargar } from '../../core/ui/avisos';
import { SelectorSede } from '../../core/ui/selector-sede';
import { ESTILO_TOTALES, VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { MEDIOS } from '../caja/caja';

/** Filtros rápidos por fecha de anulación. */
export type Rapido = 'HOY' | 'AYER' | 'SEMANA' | 'MES';

/** @param d fecha @returns la fecha en ISO local (yyyy-MM-dd) */
export function iso(d: Date): string {
  const dos = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${dos(d.getMonth() + 1)}-${dos(d.getDate())}`;
}

/**
 * @param r filtro rápido
 * @param hoy día de hoy (se recibe para poder probarlo)
 * @returns el rango {@code [desde, hasta]} en ISO: hoy, ayer, desde el lunes de esta semana o desde el día 1 del mes
 */
export function rango(r: Rapido, hoy: Date = new Date()): [string, string] {
  const base = new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate());
  if (r === 'AYER') {
    const ayer = new Date(base);
    ayer.setDate(base.getDate() - 1);
    return [iso(ayer), iso(ayer)];
  }
  if (r === 'SEMANA') {
    const lunes = new Date(base);
    lunes.setDate(base.getDate() - ((base.getDay() + 6) % 7));
    return [iso(lunes), iso(base)];
  }
  if (r === 'MES') {
    return [iso(new Date(base.getFullYear(), base.getMonth(), 1)), iso(base)];
  }
  return [iso(base), iso(base)];
}

/**
 * Reportes › Anulaciones (spec 049): ventas anuladas por fecha de anulación, con sus filtros, totales, anulaciones por
 * persona y el detalle de cada venta. Todas las cifras las calcula el backend; la pantalla solo las muestra.
 */
@Component({
  selector: 'sc-anulaciones',
  imports: [FormsModule, PesosPipe, NumeroPipe, FechaPipe, SelectorSede, VentanaVidrio],
  templateUrl: './anulaciones.html',
  styles: [ESTILO_TOTALES, `
    .filtros { display: flex; flex-wrap: wrap; gap: 12px; padding: 14px 20px; align-items: flex-end;
      .campo { flex: 0 0 170px; min-width: 0; }
      .entrada, .boton { height: 44px; min-height: 44px; box-sizing: border-box; }
      .boton { padding: 0 16px; justify-content: center; }
      .boton.activo { background: var(--sc-primario); border-color: var(--sc-primario); color: #fff; }
      .boton.activo:hover:not(:disabled) { background: var(--sc-primario-hover); } }
    .rapidos { display: flex; flex-wrap: wrap; gap: 8px; padding: 0 20px 14px; }
    .sub { display: block; font-size: 12px; color: var(--sc-texto-2); }
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 12px; margin-bottom: 12px; }
    .kpi .etiqueta { font-size: 12px; } .kpi .valor { font-size: 22px; margin: 2px 0 0; }
    .datos-venta { font-size: 12.5px; color: var(--sc-texto-2); line-height: 1.5; margin: 0; }
    .motivo { max-width: 260px; }
    .personas { display: flex; flex-wrap: wrap; gap: 8px; margin: 0; padding: 0; list-style: none; }
    .personas li { padding: 6px 12px; border-radius: 999px; background: rgba(255, 255, 255, .7); border: 1px solid var(--sc-borde); font-size: 13px; }
    .personas li strong { margin-left: 6px; }
    .exportar { margin-left: auto; display: flex; gap: 8px; }
    @media (max-width: 640px) { .filtros .campo { flex: 1 1 100%; } .exportar { margin-left: 0; } }
  `],
})
export class Anulaciones implements OnInit {
  private readonly servicio = inject(ReportesVentasService);
  private readonly ventas = inject(VentaService);
  private readonly avisos = inject(Avisos);

  protected readonly desde = signal(rango('HOY')[0]);
  protected readonly hasta = signal(rango('HOY')[1]);
  protected readonly cajaId = signal<number | null>(null);
  protected readonly cajeroId = signal<number | null>(null);
  protected readonly anuladaPorId = signal<number | null>(null);
  protected readonly sedeId = signal<number | null>(null);
  protected readonly reporte = signal<AnulacionesReporte | null>(null);
  protected readonly detalle = signal<Venta | null>(null);
  protected readonly cargando = signal(false);
  protected readonly medios = MEDIOS as Record<string, string>;

  protected readonly rapidos: { clave: Rapido; texto: string }[] = [
    { clave: 'HOY', texto: 'Hoy' }, { clave: 'AYER', texto: 'Ayer' },
    { clave: 'SEMANA', texto: 'Esta semana' }, { clave: 'MES', texto: 'Este mes' },
  ];
  /** El filtro rápido que coincide con las fechas elegidas (ninguno si es un rango propio). */
  protected readonly activo = computed<Rapido | null>(() => {
    const actual = [this.desde(), this.hasta()];
    return this.rapidos.find(r => rango(r.clave).every((f, i) => f === actual[i]))?.clave ?? null;
  });
  protected readonly paginaActual = computed(() => this.reporte()?.pagina?.pagina ?? 0);
  protected readonly totalPaginas = computed(() => this.reporte()?.pagina?.totalPaginas ?? 0);

  ngOnInit(): void {
    this.consultar();
  }

  /** @param r filtro rápido; fija el rango y vuelve a consultar */
  protected elegir(r: Rapido): void {
    const [d, h] = rango(r);
    this.desde.set(d);
    this.hasta.set(h);
    this.consultar();
  }

  /** @param pagina página a pedir (desde 0); con los filtros actuales */
  protected consultar(pagina = 0): void {
    this.cargando.set(true);
    this.servicio.anuladas(this.filtro(), pagina).subscribe({
      next: r => {
        this.cargando.set(false);
        this.reporte.set(r);
      },
      error: e => {
        this.cargando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Quita caja, cajero y quien anuló (el rango de fechas se queda) y consulta. */
  protected limpiar(): void {
    this.cajaId.set(null);
    this.cajeroId.set(null);
    this.anuladaPorId.set(null);
    this.sedeId.set(null);
    this.consultar();
  }

  /** @param f anulación que se abre; trae el detalle de la venta y lo muestra en la ventana flotante */
  protected ver(f: AnulacionFila): void {
    this.ventas.obtener(f.ventaId!).subscribe({ next: d => this.detalle.set(d), error: e => this.avisos.error(e) });
  }

  /** @param formato archivo que se descarga, con el mismo filtro de la pantalla */
  protected exportar(formato: 'xlsx' | 'pdf'): void {
    this.servicio.exportarAnuladas(formato, this.filtro()).subscribe({
      next: b => descargar(b, `ventas-anuladas-${this.desde()}-a-${this.hasta()}.${formato}`),
      error: e => this.avisos.error(e),
    });
  }

  /** @param medio código del medio de pago @returns su nombre */
  protected textoMedio(medio: string | undefined): string {
    return this.medios[medio ?? ''] ?? medio ?? '';
  }

  /** @returns el filtro con lo que hay en pantalla */
  private filtro(): FiltroAnuladas {
    return {
      desde: this.desde(), hasta: this.hasta(), cajaId: this.cajaId(), cajeroId: this.cajeroId(),
      anuladaPorId: this.anuladaPorId(), sedeId: this.sedeId(),
    };
  }
}
