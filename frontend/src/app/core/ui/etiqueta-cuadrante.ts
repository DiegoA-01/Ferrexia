import { Component, Injectable, computed, effect, inject, input, signal, untracked } from '@angular/core';

import { Cuadrante, EtiquetaCuadrante } from '../api/modelos';
import { SesionService } from '../sesion/sesion.service';
import { ClasificacionService } from '../servicios/clasificacion.service';

/** Máximo de productos por llamada a {@code /etiquetas} (el backend rechaza más de 200). */
export const MAXIMO_ETIQUETAS = 200;

/** Color de la pastilla de cada cuadrante. */
export const COLOR_CUADRANTE: Record<Cuadrante, string> = {
  ESTRATEGICO: 'rojo', CUELLO_BOTELLA: 'naranja', APALANCADO: 'verde', RUTINARIO: '',
};

/**
 * Guarda las etiquetas de cuadrante ya pedidas. Una pantalla llama {@link cargar} con los productos que muestra y se hace
 * una sola llamada con los que faltan. Sin el permiso KRALJIC_VER no llama a la API y no da error.
 */
@Injectable({ providedIn: 'root' })
export class EtiquetasCuadrante {
  private readonly servicio = inject(ClasificacionService);
  private readonly sesion = inject(SesionService);
  private readonly pedidas = new Set<number>();

  private readonly mapa = signal(new Map<number, EtiquetaCuadrante>());
  /** Etiquetas conocidas por producto. */
  readonly porProducto = this.mapa.asReadonly();

  /** Vacía la caché cada vez que cambia el usuario de la sesión, para no mostrar etiquetas de otra persona o empresa. */
  constructor() {
    effect(() => {
      this.sesion.usuario();
      untracked(() => {
        this.pedidas.clear();
        this.mapa.set(new Map());
      });
    });
  }

  /**
   * Pide en una sola llamada las etiquetas de los productos que aún no se conocen.
   *
   * @param ids productos que muestra la pantalla
   */
  cargar(ids: readonly (number | undefined | null)[]): void {
    if (!this.sesion.tienePermiso('KRALJIC_VER')) {
      return;
    }
    const nuevos = [...new Set(ids.filter((i): i is number => i != null))].filter(i => !this.pedidas.has(i));
    if (!nuevos.length) {
      return;
    }
    nuevos.forEach(i => this.pedidas.add(i));
    for (let desde = 0; desde < nuevos.length; desde += MAXIMO_ETIQUETAS) {
      this.servicio.etiquetas(nuevos.slice(desde, desde + MAXIMO_ETIQUETAS)).subscribe({
        next: lista => this.mapa.update(m => new Map([...m, ...lista.map(e => [e.productoId, e] as const)])),
        error: () => nuevos.slice(desde, desde + MAXIMO_ETIQUETAS).forEach(i => this.pedidas.delete(i)),
      });
    }
  }
}

/**
 * Pastilla con el cuadrante de Kraljic de un producto y el aviso de fuente única. No pide nada por su cuenta: la pantalla
 * que la usa llama antes a {@link EtiquetasCuadrante.cargar} con todos sus productos.
 */
@Component({
  selector: 'sc-etiqueta-cuadrante',
  template: `
    @if (etiqueta(); as e) {
      <span class="chip" [class]="color()" [title]="titulo()">{{ e.nombre }}@if (e.provisional) { <small> (provisional)</small> }</span>
      @if (e.fuenteUnica) { <span class="chip ambar" title="Un solo proveedor activo cubre este producto">Fuente única</span> }
    }
  `,
  styles: `:host { display: inline-flex; gap: 4px; flex-wrap: wrap; vertical-align: middle; margin-left: 6px; }`,
})
export class EtiquetaCuadranteComponente {
  private readonly etiquetas = inject(EtiquetasCuadrante);
  private readonly sesion = inject(SesionService);

  /** Producto cuya etiqueta se muestra. */
  readonly productoId = input<number | null | undefined>(null);

  protected readonly etiqueta = computed(() => {
    const id = this.productoId();
    if (!this.sesion.tienePermiso('KRALJIC_VER')) {
      return undefined;
    }
    return id == null ? undefined : this.etiquetas.porProducto().get(id);
  });
  protected readonly color = computed(() => {
    const e = this.etiqueta();
    return e ? COLOR_CUADRANTE[e.cuadrante] : '';
  });
  protected readonly titulo = computed(() => {
    const e = this.etiqueta();
    return e ? `${e.nombre}${e.manual ? ' · corregido a mano' : ''}${e.claseAbc ? ' · ' + e.claseAbc + (e.claseXyz ?? '') : ''}` : '';
  });
}
