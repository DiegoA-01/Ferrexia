import { AfterViewInit, Component, ElementRef, computed, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { ConteoDenominacion } from '../../../core/api/modelos';
import { PesosPipe } from '../../../core/formato/formato';
import { Cifra } from '../../../core/ui/cifra';
import { BILLETES, Denominacion, MONEDAS, claveDenominacion as clave } from './denominaciones';

/** Lo que el cajero escribió en el conteo del efectivo. */
export interface ConteoEscrito {
  /** Filas con cantidad o referencia, listas para enviar (spec 023). */
  readonly conteo: ConteoDenominacion[];
  /** Se escribió la cantidad de al menos una denominación (aunque sea 0). */
  readonly contoAlgo: boolean;
}

/**
 * Conteo del efectivo por billete y moneda (specs 023 y 066). El subtotal y el total son solo ayuda para digitar: el
 * backend vuelve a sumar. No muestra nada de lo esperado.
 */
@Component({
  selector: 'sc-conteo-efectivo',
  imports: [Cifra, FormsModule, PesosPipe],
  template: `
    <div class="conteo">
      @for (grupo of grupos; track grupo.titulo) {
        <table class="tabla">
          <caption>{{ grupo.titulo }}</caption>
          <thead><tr><th>Valor</th><th class="num">Cantidad</th><th class="num">Subtotal</th><th>Referencia</th></tr></thead>
          <tbody>
            @for (d of grupo.filas; track clave(d)) {
              <tr>
                <td data-etiqueta="Valor"><label [for]="'cc-' + clave(d)">{{ d.valor | pesos }}</label></td>
                <td data-etiqueta="Cantidad" class="num">
                  <input scCifra [decimales]="0" [id]="'cc-' + clave(d)" class="entrada cantidad" placeholder="0"
                    [attr.aria-label]="'Cantidad de ' + (d.tipo === 'BILLETE' ? 'billetes' : 'monedas') + ' de ' + d.valor"
                    [ngModel]="cantidades()[clave(d)] ?? null" (ngModelChange)="contarDenominacion(d, $event)"></td>
                <td data-etiqueta="Subtotal" class="num">{{ subtotal(d) | pesos }}</td>
                <td data-etiqueta="Referencia">
                  <input class="entrada" maxlength="100" placeholder="Opcional" [attr.aria-label]="'Referencia de ' + d.valor"
                    [ngModel]="referencias()[clave(d)] ?? ''" (ngModelChange)="referir(d, $event)"></td>
              </tr>
            }
          </tbody>
        </table>
      }
    </div>
    <p class="total">Efectivo contado: <strong data-prueba="total-efectivo">{{ totalEfectivo() | pesos }}</strong></p>
  `,
  styles: `
    .conteo { display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: 16px; margin: 12px 0; }
    caption { text-align: left; font-weight: 600; padding-bottom: 4px; }
    .num { text-align: right; }
    .cantidad { max-width: 90px; text-align: right; }
    .total { font-size: 15px; margin: 0 0 12px; }
  `,
})
export class ConteoEfectivo implements AfterViewInit {
  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Se emite con cada cambio del conteo. */
  readonly cambio = output<ConteoEscrito>();

  protected readonly grupos = [{ titulo: 'Billetes', filas: BILLETES }, { titulo: 'Monedas', filas: MONEDAS }];
  protected readonly clave = clave;
  /** Cantidad escrita por denominación (clave → unidades). */
  protected readonly cantidades = signal<Record<string, number | undefined>>({});
  protected readonly referencias = signal<Record<string, string>>({});

  /** Total del efectivo según el conteo (en pantalla; el backend lo vuelve a calcular). */
  protected readonly totalEfectivo = computed(() =>
    [...BILLETES, ...MONEDAS].reduce((s, d) => s + d.valor * (this.cantidades()[clave(d)] ?? 0), 0));

  /** Al abrirse, el foco va al billete de mayor valor. */
  ngAfterViewInit(): void {
    this.elemento.nativeElement.querySelector<HTMLInputElement>('#cc-' + clave(BILLETES[0]))?.focus();
  }

  /** @param d denominación @returns cantidad × valor */
  protected subtotal(d: Denominacion): number {
    return d.valor * (this.cantidades()[clave(d)] ?? 0);
  }

  /** @param d denominación; @param cantidad unidades contadas (null = vacía) */
  protected contarDenominacion(d: Denominacion, cantidad: number | null): void {
    this.cantidades.update(c => ({ ...c, [clave(d)]: cantidad == null ? undefined : Math.max(0, Math.trunc(cantidad)) }));
    this.avisar();
  }

  /** @param d denominación; @param texto referencia de la fila */
  protected referir(d: Denominacion, texto: string): void {
    this.referencias.update(r => ({ ...r, [clave(d)]: texto }));
    this.avisar();
  }

  /** Cuenta al padre lo que hay escrito. */
  private avisar(): void {
    const conteo = [...BILLETES, ...MONEDAS]
      .map(d => ({ tipo: d.tipo, valor: d.valor, cantidad: this.cantidades()[clave(d)] ?? 0,
        referencia: this.referencias()[clave(d)]?.trim() || undefined }))
      .filter(f => f.cantidad > 0 || f.referencia);
    this.cambio.emit({ conteo, contoAlgo: Object.values(this.cantidades()).some(c => c != null) });
  }
}
