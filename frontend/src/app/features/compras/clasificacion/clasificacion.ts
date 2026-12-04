import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  ClasificacionDetalle, ClasificacionFila, Cuadrante, CuadranteResumen, MatrizClasificacion, UmbralesClasificacion,
} from '../../../core/api/modelos';
import { NumeroPipe, PesosPipe } from '../../../core/formato/formato';
import { SesionService } from '../../../core/sesion/sesion.service';
import { ClasificacionService } from '../../../core/servicios/clasificacion.service';
import { Avisos, descargar } from '../../../core/ui/avisos';
import { COLOR_CUADRANTE } from '../../../core/ui/etiqueta-cuadrante';
import { VentanaVidrio } from '../../../core/ui/ventana-vidrio';

/** Textos de cada cuadrante, en el orden en que se dibuja la matriz (riesgo arriba, impacto a la derecha). */
export const ORDEN_MATRIZ: readonly Cuadrante[] = ['CUELLO_BOTELLA', 'ESTRATEGICO', 'RUTINARIO', 'APALANCADO'];

/** Texto de cada tipo de unidad. */
export const TEXTO_TIPO: Record<string, string> = { SIMPLE: 'Producto', AGRUPADOR: 'Agrupador', VARIANTE: 'Variante' };

/** Umbral numérico editable. */
export type CampoUmbral = Exclude<keyof UmbralesClasificacion, 'nota'>;

/** Campos del formulario de umbrales con su texto. */
export const CAMPOS_UMBRAL: readonly { campo: CampoUmbral; texto: string }[] = [
  { campo: 'impacto', texto: 'Impacto alto desde (% acumulado del gasto)' },
  { campo: 'riesgo', texto: 'Riesgo alto desde (0 a 100)' },
  { campo: 'xyzX', texto: 'Clase X: coeficiente de variación menor que' },
  { campo: 'xyzZ', texto: 'Clase Z: coeficiente de variación mayor que' },
  { campo: 'minEstrategico', texto: 'Mínimo de proveedores (estratégico)' },
  { campo: 'minApalancado', texto: 'Mínimo de proveedores (apalancado)' },
  { campo: 'minCuelloBotella', texto: 'Mínimo de proveedores (cuello de botella)' },
  { campo: 'minRutinario', texto: 'Mínimo de proveedores (rutinario)' },
];

/** Mínimo de caracteres de la justificación de una corrección manual (igual que el backend). */
export const MIN_JUSTIFICACION = 10;

/**
 * Compras › Clasificación de productos (spec 058): matriz de Kraljic (impacto contra riesgo de suministro) y clases
 * ABC-XYZ. Quien tiene KRALJIC_GESTIONAR recalcula, corrige a mano (con justificación) y cambia los umbrales. Todo número
 * lo calcula el backend; la pantalla solo filtra y dibuja.
 */
@Component({
  selector: 'sc-clasificacion',
  imports: [FormsModule, NumeroPipe, PesosPipe, VentanaVidrio],
  templateUrl: './clasificacion.html',
  styles: [`
    .matriz { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .cuadrante { display: flex; flex-direction: column; gap: 4px; text-align: left; cursor: pointer; font: inherit; color: inherit;
      border: 2px solid var(--sc-borde); border-top-width: 5px; background: #fff; border-radius: 14px; padding: 14px;
      &.rojo { border-top-color: #dc2626; } &.naranja { border-top-color: #ea580c; } &.verde { border-top-color: #16a34a; }
      &.activo { outline: 3px solid var(--sc-primario, #d93a0b); } }
    .cuadrante h2 { font-size: 16px; margin: 0; }
    .cuadrante .cifra { font-size: 28px; font-weight: 700; }
    .sub { font-size: 12.5px; color: var(--sc-texto-2); margin: 0; }
    .ejes { display: flex; justify-content: space-between; font-size: 12px; color: var(--sc-texto-2); margin: 6px 2px 0; }
    .filtros { display: flex; flex-wrap: wrap; gap: 12px; padding: 14px 20px; align-items: flex-end;
      .campo { flex: 0 0 180px; min-width: 0; } .entrada, .boton { height: 44px; min-height: 44px; box-sizing: border-box; } }
    .fila-clic { cursor: pointer; }
    .acciones { display: flex; flex-wrap: wrap; gap: 8px; }
    .pie-pagina { display: flex; gap: 10px; align-items: center; justify-content: flex-end; padding: 10px 20px; }
    @media (max-width: 640px) { .matriz { grid-template-columns: 1fr; } .filtros .campo { flex: 1 1 100%; } }
  `],
})
export class ClasificacionPantalla implements OnInit {
  private readonly servicio = inject(ClasificacionService);
  private readonly sesion = inject(SesionService);
  private readonly avisos = inject(Avisos);

  protected readonly matriz = signal<MatrizClasificacion | null>(null);
  protected readonly filas = signal<ClasificacionFila[]>([]);
  protected readonly total = signal(0);
  protected readonly pagina = signal(0);
  protected readonly paginas = signal(0);
  protected readonly cargando = signal(false);

  protected readonly cuadrante = signal<Cuadrante | null>(null);
  protected readonly abc = signal<string | null>(null);
  protected readonly xyz = signal<string | null>(null);
  protected readonly fuenteUnica = signal(false);
  protected readonly q = signal('');

  protected readonly detalle = signal<ClasificacionDetalle | null>(null);
  protected readonly cuadranteNuevo = signal<Cuadrante | null>(null);
  protected readonly justificacion = signal('');
  protected readonly umbrales = signal<UmbralesClasificacion | null>(null);
  protected readonly ocupado = signal(false);

  protected readonly puedeGestionar = computed(() => this.sesion.tienePermiso('KRALJIC_GESTIONAR') && !this.sesion.soloLectura());
  protected readonly justificacionValida = computed(() => this.justificacion().trim().length >= MIN_JUSTIFICACION);
  protected readonly color = COLOR_CUADRANTE;
  protected readonly textoTipo = TEXTO_TIPO;
  protected readonly camposUmbral = CAMPOS_UMBRAL;
  protected readonly cuadrantes: readonly Cuadrante[] = ['ESTRATEGICO', 'APALANCADO', 'CUELLO_BOTELLA', 'RUTINARIO'];

  /** Los cuadrantes en el orden de la matriz, con su resumen. */
  protected readonly resumenes = computed<CuadranteResumen[]>(() => {
    const m = this.matriz();
    return m ? ORDEN_MATRIZ.map(c => m.cuadrantes.find(x => x.cuadrante === c)).filter((x): x is CuadranteResumen => !!x) : [];
  });

  ngOnInit(): void {
    this.recargar();
  }

  /** Vuelve a pedir la matriz y la primera página de la lista. */
  protected recargar(): void {
    this.servicio.matriz().subscribe({ next: m => this.matriz.set(m), error: e => this.avisos.error(e) });
    this.consultar(0);
  }

  /** @param pagina página a pedir (desde 0) */
  protected consultar(pagina: number): void {
    this.cargando.set(true);
    this.servicio.productos({ ...this.filtro(), page: pagina, size: 20 }).subscribe({
      next: p => {
        this.cargando.set(false);
        this.filas.set(p.contenido);
        this.total.set(p.totalElementos);
        this.pagina.set(p.pagina);
        this.paginas.set(p.totalPaginas);
      },
      error: e => { this.cargando.set(false); this.avisos.error(e); },
    });
  }

  /** @param c cuadrante tocado en la matriz: lo filtra, o quita el filtro si ya estaba */
  protected elegirCuadrante(c: Cuadrante): void {
    this.cuadrante.set(this.cuadrante() === c ? null : c);
    this.consultar(0);
  }

  /** Quita todos los filtros. */
  protected limpiar(): void {
    this.cuadrante.set(null);
    this.abc.set(null);
    this.xyz.set(null);
    this.fuenteUnica.set(false);
    this.q.set('');
    this.consultar(0);
  }

  /** Recalcula toda la empresa y refresca la pantalla. */
  protected recalcular(): void {
    this.ocupado.set(true);
    this.servicio.recalcular().subscribe({
      next: r => {
        this.ocupado.set(false);
        this.avisos.ok(`Clasificación al día: ${r.unidades} productos.${r.nuevasFuentes ? ` ${r.nuevasFuentes} quedaron con fuente única.` : ''}`);
        this.recargar();
      },
      error: e => { this.ocupado.set(false); this.avisos.error(e); },
    });
  }

  /** Descarga el Excel con los filtros de la pantalla. */
  protected exportar(): void {
    this.servicio.exportar(this.filtro()).subscribe({
      next: b => descargar(b, 'clasificacion-de-productos.xlsx'),
      error: e => this.avisos.error(e),
    });
  }

  /** @param f fila cuyo detalle se abre */
  protected abrir(f: ClasificacionFila): void {
    this.cuadranteNuevo.set(null);
    this.justificacion.set('');
    this.servicio.detalle(f.productoId).subscribe({ next: d => this.detalle.set(d), error: e => this.avisos.error(e) });
  }

  /** @param productoId producto cuyo detalle se vuelve a pedir tras cambiar la corrección @param mensaje aviso de éxito */
  private refrescarDetalle(productoId: number, mensaje: string): void {
    this.servicio.detalle(productoId).subscribe({
      next: d => { this.ocupado.set(false); this.detalle.set(d); this.avisos.ok(mensaje); this.recargar(); },
      error: e => { this.ocupado.set(false); this.avisos.error(e); },
    });
  }

  /** Guarda la corrección manual: exige cuadrante y una justificación de {@link MIN_JUSTIFICACION} caracteres o más. */
  protected corregir(): void {
    const d = this.detalle();
    const c = this.cuadranteNuevo();
    if (!d || !c || !this.justificacionValida()) {
      this.avisos.error(`Elija el cuadrante y escriba una justificación de al menos ${MIN_JUSTIFICACION} caracteres.`);
      return;
    }
    this.ocupado.set(true);
    this.servicio.corregir(d.fila.productoId, c, this.justificacion().trim()).subscribe({
      next: () => this.refrescarDetalle(d.fila.productoId, 'Corrección guardada.'),
      error: e => { this.ocupado.set(false); this.avisos.error(e); },
    });
  }

  /** Quita la corrección manual y vuelve al cuadrante calculado. */
  protected quitarCorreccion(): void {
    const d = this.detalle();
    if (!d) {
      return;
    }
    this.ocupado.set(true);
    this.servicio.quitarCorreccion(d.fila.productoId).subscribe({
      next: () => this.refrescarDetalle(d.fila.productoId, 'Corrección quitada.'),
      error: e => { this.ocupado.set(false); this.avisos.error(e); },
    });
  }

  /** Abre la ventana de umbrales con los valores de la empresa. */
  protected abrirUmbrales(): void {
    this.servicio.umbrales().subscribe({ next: u => this.umbrales.set({ ...u }), error: e => this.avisos.error(e) });
  }

  /** @param campo nombre del umbral @param valor valor escrito */
  protected cambiarUmbral(campo: CampoUmbral, valor: number): void {
    this.umbrales.update(u => (u ? { ...u, [campo]: valor } : u));
  }

  /** Guarda los umbrales; el backend los valida y la próxima vez que se recalcule se aplican. */
  protected guardarUmbrales(): void {
    const u = this.umbrales();
    if (!u) {
      return;
    }
    const { nota, ...nuevos } = u;
    this.ocupado.set(true);
    this.servicio.cambiarUmbrales(nuevos).subscribe({
      next: () => { this.ocupado.set(false); this.umbrales.set(null); this.avisos.ok('Umbrales guardados. Recalcule para aplicarlos.'); },
      error: e => { this.ocupado.set(false); this.avisos.error(e); },
    });
  }

  /** @returns los filtros que hay en pantalla */
  private filtro() {
    return { cuadrante: this.cuadrante(), abc: this.abc(), xyz: this.xyz(), fuenteUnica: this.fuenteUnica(), q: this.q().trim() };
  }
}
