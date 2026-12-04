import { Component, effect, inject, input, signal } from '@angular/core';

import { CalendarioPagos } from '../../core/api/modelos';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { IndicadoresComprasService } from '../../core/servicios/indicadores-compras.service';
import { Avisos } from '../../core/ui/avisos';
import { ESTILO_TOTALES } from '../../core/ui/ventana-vidrio';

/**
 * Calendario de pagos (spec 057): facturas con saldo agrupadas por la semana en que vencen. El vencimiento es la fecha
 * de la factura más el plazo de la cotización adjudicada (30 días si no lo dice). Todo lo calcula el backend.
 */
@Component({
  selector: 'sc-calendario-pagos',
  imports: [FechaPipe, PesosPipe],
  template: `
    @if (calendario(); as c) {
      <dl class="totales">
        <div><dt>Por pagar</dt><dd>{{ c.totalPendiente | pesos }}</dd></div>
        <div><dt>Ya vencido</dt><dd [class.rojo-texto]="c.totalVencido > 0">{{ c.totalVencido | pesos }}</dd></div>
      </dl>
      @for (s of c.semanas; track s.inicio) {
        <h3 class="semana">Semana del {{ s.inicio | fecha: 'corta' }} <span>{{ s.total | pesos }}</span></h3>
        <div class="tabla-contenedor">
          <table class="tabla">
            <thead><tr><th>Factura</th><th>Orden</th><th>Proveedor</th><th>Vence</th><th class="num">Plazo</th><th class="num">Saldo</th></tr></thead>
            <tbody>
              @for (f of s.facturas; track f.numero + f.orden) {
                <tr>
                  <td><strong>{{ f.numero }}</strong></td><td>{{ f.orden }}</td><td>{{ f.proveedor }}</td>
                  <td>{{ f.vence | fecha: 'corta' }} @if (f.vencida) { <span class="chip rojo">Vencida</span> }</td>
                  <td class="num">{{ f.plazoDias === 0 ? 'Contado' : f.plazoDias + ' días' }}</td>
                  <td class="num">{{ f.saldo | pesos }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @empty {
        <p class="vacio">No hay facturas con saldo por pagar.</p>
      }
    } @else {
      <p class="vacio">Cargando…</p>
    }
  `,
  styles: [ESTILO_TOTALES, `
    .totales { margin-bottom: 14px; }
    .semana { display: flex; justify-content: space-between; font-size: 14px; margin: 14px 0 6px; }
    .semana span { font-weight: 700; }
    .rojo-texto { color: #b91c1c; }
  `],
})
export class CalendarioPagosVista {
  private readonly servicio = inject(IndicadoresComprasService);
  private readonly avisos = inject(Avisos);

  /** Solo este proveedor ({@code null} = todos). */
  readonly proveedorId = input<number | null>(null);
  protected readonly calendario = signal<CalendarioPagos | null>(null);

  constructor() {
    effect(() => {
      const proveedor = this.proveedorId();
      this.calendario.set(null);
      this.servicio.calendarioPagos(proveedor).subscribe({
        next: c => this.calendario.set(c),
        error: e => { this.calendario.set({ totalPendiente: 0, totalVencido: 0, semanas: [] }); this.avisos.error(e); },
      });
    });
  }
}
