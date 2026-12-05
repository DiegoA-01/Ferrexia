import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { IndicadorComprasFila, IndicadorDetalleFila, IndicadoresCompras, Proveedor } from '../../core/api/modelos';
import { NumeroPipe } from '../../core/formato/formato';
import { SesionService } from '../../core/sesion/sesion.service';
import { FiltroIndicadores, IndicadoresComprasService } from '../../core/servicios/indicadores-compras.service';
import { ReportesService } from '../../core/servicios/reportes.service';
import { Avisos, descargar } from '../../core/ui/avisos';
import { SelectorSede } from '../../core/ui/selector-sede';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/** @param hoy fecha de referencia @returns el mes en formato aaaa-mm */
export function mesDe(hoy: Date = new Date()): string {
  return `${hoy.getFullYear()}-${String(hoy.getMonth() + 1).padStart(2, '0')}`;
}

/**
 * @param actual        valor del mes
 * @param anterior      valor del mes anterior
 * @param mayorEsMejor  si conviene que suba
 * @returns si el indicador mejoró, empeoró o quedó igual; {@code null} si falta alguno de los dos
 */
export function tendencia(actual: number | null | undefined, anterior: number | null | undefined, mayorEsMejor: boolean)
  : 'mejor' | 'peor' | 'igual' | null {
  if (actual == null || anterior == null) {
    return null;
  }
  if (actual === anterior) {
    return 'igual';
  }
  return (actual > anterior) === mayorEsMejor ? 'mejor' : 'peor';
}

/** Texto del semáforo para lectores de pantalla y para la etiqueta. */
export const TEXTO_SEMAFORO: Record<string, string> = { VERDE: 'Cumple la meta', AMARILLO: 'Cerca de la meta', ROJO: 'No cumple la meta' };

/**
 * Reportes › Indicadores de compras (spec 057): OTIF, días de la solicitud a la orden, ahorro, compras con contrato y
 * días para pagar, cada uno con su meta, semáforo, el mes anterior y el detalle que lo explica. Quien tiene
 * META_COMPRAS_GESTIONAR cambia las metas desde aquí. Todas las cifras las calcula el backend.
 */
@Component({
  selector: 'sc-indicadores-compras',
  imports: [FormsModule, NumeroPipe, SelectorSede, VentanaVidrio],
  templateUrl: './indicadores-compras.html',
  styles: [`
    .filtros { display: flex; flex-wrap: wrap; gap: 12px; padding: 14px 20px; align-items: flex-end;
      .campo { flex: 0 0 200px; min-width: 0; }
      .entrada, .boton { height: 44px; min-height: 44px; box-sizing: border-box; } }
    .tarjetas { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 14px; }
    .indicador { display: flex; flex-direction: column; gap: 6px; border-top: 4px solid var(--sc-borde);
      &.VERDE { border-top-color: #16a34a; } &.AMARILLO { border-top-color: #d97706; } &.ROJO { border-top-color: #dc2626; } }
    .indicador h2 { font-size: 15px; margin: 0; }
    .valor { font-size: 30px; font-weight: 700; margin: 4px 0 0; }
    .valor small { font-size: 15px; font-weight: 600; color: var(--sc-texto-2); margin-left: 4px; }
    .sub { font-size: 12.5px; color: var(--sc-texto-2); margin: 0; }
    .mejor { color: #15803d; } .peor { color: #b91c1c; }
    .acciones { display: flex; gap: 8px; margin-top: auto; padding-top: 8px; }
    .nota { font-size: 12.5px; color: var(--sc-texto-2); margin: 12px 0 0; }
    .exportar { margin-left: auto; display: flex; gap: 8px; }
    @media (max-width: 640px) { .filtros .campo { flex: 1 1 100%; } .exportar { margin-left: 0; } }
  `],
})
export class IndicadoresComprasPantalla implements OnInit {
  private readonly servicio = inject(IndicadoresComprasService);
  private readonly reportes = inject(ReportesService);
  private readonly sesion = inject(SesionService);
  private readonly avisos = inject(Avisos);

  protected readonly mes = signal(mesDe());
  protected readonly sedeId = signal<number | null>(null);
  protected readonly proveedorId = signal<number | null>(null);
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly datos = signal<IndicadoresCompras | null>(null);
  protected readonly cargando = signal(false);

  /** Indicador cuyo detalle está abierto y sus filas. */
  protected readonly enDetalle = signal<IndicadorComprasFila | null>(null);
  protected readonly filasDetalle = signal<IndicadorDetalleFila[] | null>(null);

  /** Indicador cuya meta se está cambiando y el valor escrito. */
  protected readonly enMeta = signal<IndicadorComprasFila | null>(null);
  protected readonly nuevaMeta = signal<number | null>(null);
  protected readonly guardando = signal(false);

  protected readonly puedeCambiarMetas = computed(() => this.sesion.tienePermiso('META_COMPRAS_GESTIONAR') && !this.sesion.soloLectura());
  protected readonly textoSemaforo = TEXTO_SEMAFORO;
  protected readonly tendencia = tendencia;

  ngOnInit(): void {
    this.reportes.proveedores(null).subscribe({ next: p => this.proveedores.set(p.contenido), error: () => this.proveedores.set([]) });
    this.consultar();
  }

  protected consultar(): void {
    this.cargando.set(true);
    this.servicio.indicadores(this.filtro()).subscribe({
      next: d => { this.cargando.set(false); this.datos.set(d); },
      error: e => { this.cargando.set(false); this.avisos.error(e); },
    });
  }

  /** @param i indicador cuyo detalle se abre */
  protected verDetalle(i: IndicadorComprasFila): void {
    this.enDetalle.set(i);
    this.filasDetalle.set(null);
    this.servicio.detalle(i.indicador, this.filtro()).subscribe({
      next: f => this.filasDetalle.set(f),
      error: e => { this.enDetalle.set(null); this.avisos.error(e); },
    });
  }

  /** @param i indicador cuya meta se cambia */
  protected abrirMeta(i: IndicadorComprasFila): void {
    this.enMeta.set(i);
    this.nuevaMeta.set(i.meta);
  }

  protected guardarMeta(): void {
    const i = this.enMeta();
    const valor = this.nuevaMeta();
    if (!i || valor == null || valor < 0) {
      this.avisos.error('Escriba una meta de 0 o más.');
      return;
    }
    this.guardando.set(true);
    this.servicio.cambiarMeta(i.indicador, valor).subscribe({
      next: () => {
        this.guardando.set(false);
        this.enMeta.set(null);
        this.avisos.ok(`Nueva meta de «${i.nombre}»: ${valor} ${i.unidad}.`);
        this.consultar();
      },
      error: e => { this.guardando.set(false); this.avisos.error(e); },
    });
  }

  /**
   * @param formato   archivo que se descarga, con el mismo filtro de la pantalla
   * @param indicador solo el detalle de este indicador (null = el resumen)
   */
  protected exportar(formato: 'xlsx' | 'pdf', indicador: string | null = null): void {
    const nombre = indicador ? `indicador-${indicador.toLowerCase().replace(/_/g, '-')}-${this.mes()}` : `indicadores-compras-${this.mes()}`;
    this.servicio.exportar(formato, this.filtro(), indicador).subscribe({
      next: b => descargar(b, `${nombre}.${formato}`),
      error: e => this.avisos.error(e),
    });
  }

  /** @returns el filtro con lo que hay en pantalla */
  private filtro(): FiltroIndicadores {
    return { mes: this.mes(), sedeId: this.sedeId(), proveedorId: this.proveedorId() };
  }
}
