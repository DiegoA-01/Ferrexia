import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Negociacion } from '../../core/api/modelos';
import { NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { NegociacionService } from '../../core/servicios/negociacion.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { Cifra } from '../../core/ui/cifra';

/**
 * Tarjeta "Negociación" de una RFQ (spec 059): precio objetivo y máximo por producto (internos, nunca salen al
 * proveedor; se editan con la RFQ en borrador o abierta) y el checklist de negociación. Cuando la RFQ ya cerró, el
 * servidor dice qué ofertas quedaron sobre el máximo y por cuánto; la pantalla no calcula esa diferencia.
 */
@Component({
  selector: 'sc-negociacion',
  imports: [Cifra, FormsModule, NumeroPipe, PesosPipe],
  templateUrl: './negociacion.html',
  styles: [`
    .fila { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin-top: 10px; }
    .precio { max-width: 150px; }
    .item { display: flex; align-items: center; gap: 8px; padding: 4px 0; cursor: pointer; }
    .sub { display: block; font-size: 12px; color: var(--sc-texto-2); }
  `],
})
export class NegociacionRfq implements OnInit {
  private readonly servicio = inject(NegociacionService);
  private readonly avisos = inject(Avisos);
  private readonly sesion = inject(SesionService);

  /** RFQ de la que se muestra la negociación. */
  readonly rfqId = input.required<number>();
  /** Avisa cada vez que se carga o cambia la negociación (el análisis marca las ofertas "Sobre el máximo"). */
  readonly cargada = output<Negociacion>();

  protected readonly datos = signal<Negociacion | null>(null);
  protected readonly precios = signal<Record<number, { objetivo: number | null; maximo: number | null }>>({});
  protected readonly trabajando = signal(false);

  /** Spec 053: fijar precios y marcar el checklist va por permiso, no por rol. */
  protected readonly puedeGestionar = computed(() => this.sesion.tienePermiso('RFQ_GESTIONAR') && !this.sesion.soloLectura());
  /** Los precios se editan solo si el servidor dice que la RFQ los admite (borrador o abierta). */
  protected readonly editable = computed(() => this.puedeGestionar() && !!this.datos()?.editable);
  protected readonly hayOfertasSobreMaximo = computed(() => (this.datos()?.lineas ?? []).some(l => l.ofertasSobreMaximo?.length));
  protected readonly checklistEditable = computed(() => this.puedeGestionar() && this.datos()?.estado !== 'CANCELADA');

  ngOnInit(): void {
    this.servicio.obtener(this.rfqId()).subscribe({ next: d => this.recibir(d), error: e => this.avisos.error(e) });
  }

  /** @param lineaId línea @param campo objetivo o máximo @param valor precio escrito */
  protected cambiar(lineaId: number, campo: 'objetivo' | 'maximo', valor: number | null): void {
    this.precios.update(p => ({ ...p, [lineaId]: { ...p[lineaId], [campo]: valor } }));
  }

  /** Guarda los precios escritos; el servidor valida que sean mayores que 0 y que el objetivo no pase del máximo. */
  protected guardar(): void {
    const lineas = (this.datos()?.lineas ?? []).map(l => ({
      rfqLineaId: l.rfqLineaId!,
      precioObjetivo: this.precios()[l.rfqLineaId!]?.objetivo ?? undefined,
      precioMaximo: this.precios()[l.rfqLineaId!]?.maximo ?? undefined,
    }));
    if (!lineas.length) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.fijarPrecios(this.rfqId(), lineas).subscribe({
      next: d => {
        this.trabajando.set(false);
        this.recibir(d);
        this.avisos.ok('Precios internos guardados. El proveedor no los ve.');
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param itemId ítem del checklist @param cumplido nuevo estado de la casilla */
  protected marcar(itemId: number, cumplido: boolean): void {
    this.servicio.marcar(this.rfqId(), itemId, cumplido).subscribe({
      next: i => {
        const d = this.datos();
        if (d) {
          this.datos.set({ ...d, checklist: (d.checklist ?? []).map(x => (x.id === i.id ? i : x)) });
        }
      },
      error: e => this.avisos.error(e),
    });
  }

  private recibir(d: Negociacion): void {
    this.datos.set(d);
    this.precios.set(Object.fromEntries((d.lineas ?? []).map(l => [l.rfqLineaId!, { objetivo: l.precioObjetivo ?? null, maximo: l.precioMaximo ?? null }])));
    this.cargada.emit(d);
  }
}
