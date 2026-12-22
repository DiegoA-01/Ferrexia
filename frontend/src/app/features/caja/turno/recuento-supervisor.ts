import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { ArqueoDetalle, MedioPago } from '../../../core/api/modelos';
import { CajaService } from '../../../core/servicios/caja.service';
import { Avisos } from '../../../core/ui/avisos';
import { Cifra } from '../../../core/ui/cifra';
import { MEDIOS } from '../caja';
import { ConteoEfectivo, ConteoEscrito } from './conteo-efectivo';

/**
 * Recuento del supervisor sobre un turno por aprobar (spec 066, D81). Pide todos los medios como el primer conteo; el
 * resultado queda al lado del conteo del cajero y no cambia la diferencia oficial del turno.
 */
@Component({
  selector: 'sc-recuento-supervisor',
  imports: [Cifra, FormsModule, ConteoEfectivo],
  template: `
    <section class="seccion-vidrio">
      <h3>Recontar</h3>
      <p class="nota-vidrio">Su recuento queda al lado del conteo del cajero; no cambia la diferencia registrada.</p>
      <sc-conteo-efectivo (cambio)="efectivo.set($event)" />
      <div class="rejilla-form">
        @for (m of otros; track m) {
          <div class="campo"><label [for]="'cc-' + m">{{ textoMedio(m) }}</label>
            <input scCifra [id]="'cc-' + m" min="0" class="entrada" [ngModel]="contado()[m] ?? null" (ngModelChange)="contar(m, $event)"></div>
        }
        <div class="campo ancho"><label for="cc-obs">Nota</label>
          <input id="cc-obs" class="entrada" maxlength="500" placeholder="Opcional" [ngModel]="observacion()" (ngModelChange)="observacion.set($event)"></div>
      </div>
      <div class="botones">
        <button type="button" class="boton" [disabled]="enviando()" (click)="cancelar.emit()">Cancelar</button>
        <button type="button" class="boton primario" [disabled]="!completo() || enviando()" (click)="guardar()">Guardar recuento</button>
      </div>
    </section>
  `,
  styles: `.botones { display: flex; gap: 8px; justify-content: flex-end; margin-top: 12px; }`,
})
export class RecuentoSupervisor {
  private readonly caja = inject(CajaService);
  private readonly avisos = inject(Avisos);

  /** Turno por aprobar que se recuenta. */
  readonly turnoId = input.required<number>();
  /** El recuento quedó guardado: llega el detalle con todos los intentos. */
  readonly recontado = output<ArqueoDetalle>();
  /** Se descartó el recuento. */
  readonly cancelar = output<void>();

  protected readonly otros = (Object.keys(MEDIOS) as MedioPago[]).filter(m => m !== 'EFECTIVO');
  protected readonly efectivo = signal<ConteoEscrito>({ conteo: [], contoAlgo: false });
  protected readonly contado = signal<Partial<Record<MedioPago, number>>>({});
  protected readonly observacion = signal('');
  protected readonly enviando = signal(false);
  /** Hay efectivo y los cuatro medios escritos (0 vale). */
  protected readonly completo = computed(() => this.efectivo().contoAlgo && this.otros.every(m => this.contado()[m] != null));

  /** @param m medio; @param valor contado (null = vacío) */
  protected contar(m: MedioPago, valor: number | null): void {
    this.contado.update(c => ({ ...c, [m]: valor ?? undefined }));
  }

  /** @param m medio @returns texto */
  protected textoMedio(m: MedioPago): string {
    return MEDIOS[m];
  }

  /** Guarda el recuento; el servidor vuelve a sumar el efectivo y calcula las diferencias. */
  protected guardar(): void {
    const otros: Partial<Record<MedioPago, number>> = {};
    this.otros.forEach(m => (otros[m] = this.contado()[m] ?? 0));
    const conteo = this.efectivo().conteo;
    this.enviando.set(true);
    this.caja.recuento(this.turnoId(), {
      contadoEfectivo: conteo.length ? null : 0, contadoOtros: otros,
      observacion: this.observacion().trim() || null, conteo: conteo.length ? conteo : null,
    }).subscribe({
      next: d => {
        this.enviando.set(false);
        this.avisos.ok('Recuento guardado.');
        this.recontado.emit(d);
      },
      error: e => {
        this.enviando.set(false);
        this.avisos.error(e);
      },
    });
  }
}
