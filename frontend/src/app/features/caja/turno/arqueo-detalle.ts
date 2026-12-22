import { Component, OnInit, inject, input, signal } from '@angular/core';

import { ArqueoDetalle, MedioPago, SoporteArqueo } from '../../../core/api/modelos';
import { FechaPipe, PesosPipe } from '../../../core/formato/formato';
import { CajaService } from '../../../core/servicios/caja.service';
import { Avisos, descargar } from '../../../core/ui/avisos';
import { MEDIOS } from '../caja';

/**
 * Los intentos de conteo de un turno (spec 066): por intento, quién contó, cuándo y la tabla por medio (contado,
 * esperado, diferencia y resultado), el conteo por billete, los soportes y los medios sin soporte. Solo muestra lo que
 * llega del servidor y no calcula nada. El cajero solo lo ve después del arqueo final; si el servidor responde que no
 * hay detalle, la sección queda vacía.
 */
@Component({
  selector: 'sc-arqueo-detalle',
  imports: [PesosPipe, FechaPipe],
  template: `
    @if (detalle(); as d) {
      @for (i of d.intentos ?? []; track i.id) {
        <div class="intento" [attr.data-intento]="i.id">
          <h3>{{ i.origen === 'SUPERVISOR' ? 'Supervisor' : 'Cajero' }} · intento {{ i.numero }}
            <span class="texto-chico texto-2">{{ i.contadoPor }} · {{ i.creadoEn | fecha: 'hora' }}</span></h3>
          @if (i.observacion) { <p class="nota-vidrio">{{ i.observacion }}</p> }
          <div class="tabla-contenedor"><table class="tabla tabla-vidrio">
            <thead><tr><th>Medio</th><th class="num">Contado</th><th class="num">Esperado</th><th class="num">Diferencia</th><th>Resultado</th></tr></thead>
            <tbody>@for (m of i.medios ?? []; track m.medio) {
              <tr><td>{{ textoMedio(m.medio!) }}@if (i.origen === 'CAJERO' && i.numero! > 1) {
                  @if (m.recontado) { <span class="chip">Recontado</span> } @else { <span class="chip">Del intento anterior</span> }
                }</td>
                <td class="num">{{ m.contado | pesos }}</td><td class="num">{{ m.esperado | pesos }}</td>
                <td class="num" [class.rojo]="m.diferencia !== 0">{{ m.diferencia | pesos }}</td>
                <td><span class="chip" [class.verde]="m.resultado === 'CUADRA'" [class.rojo]="m.resultado === 'NO_CUADRA'">{{ m.resultado === 'CUADRA' ? 'Cuadra' : 'No cuadra' }}</span></td></tr>
            }</tbody>
          </table></div>
          @if (i.conteo?.length) {
            <p class="texto-chico texto-2">Efectivo por billete y moneda:
              @for (f of i.conteo!; track $index) { <span>{{ f.cantidad }} × {{ f.valor | pesos }}{{ f.tipo === 'MONEDA' ? ' (moneda)' : '' }}{{ $last ? '' : ' · ' }}</span> }</p>
          }
        </div>
      } @empty { <p class="texto-2">Sin intentos de conteo registrados.</p> }

      @if (d.soportes?.length) {
        <h3>Soportes</h3>
        <ul class="soportes">
          @for (s of d.soportes!; track s.id) {
            <li><span>{{ textoMedio(s.medio!) }}:</span>
              <a href="#" (click)="abrir($event, s)">{{ s.nombreArchivo }}</a>
              <span class="texto-chico texto-2">{{ s.subidoPor }} · {{ s.creadoEn | fecha: 'hora' }}</span></li>
          }
        </ul>
      }
      @if (d.sinSoporte?.length) {
        <p>@for (m of d.sinSoporte!; track m) { <span class="chip ambar" data-prueba="sin-soporte">Sin soporte: {{ textoMedio(m) }}</span> }</p>
      }
    }
  `,
  styles: `
    h3 { margin: 12px 0 4px; font-size: 14px; }
    .num { text-align: right; }
    td.rojo { color: #b3261e; font-weight: 600; }
    .soportes { list-style: none; padding: 0; margin: 0; display: grid; gap: 4px; li { display: flex; gap: 8px; flex-wrap: wrap; } }
    .chip { margin-left: 4px; }
  `,
})
export class ArqueoDetalleVista implements OnInit {
  private readonly caja = inject(CajaService);
  private readonly avisos = inject(Avisos);

  /** Turno del que se muestran los intentos. */
  readonly turnoId = input.required<number>();
  /** Lo que respondió el servidor (null mientras llega o si no hay nada que ver). */
  protected readonly detalle = signal<ArqueoDetalle | null>(null);

  ngOnInit(): void {
    this.caja.arqueo(this.turnoId()).subscribe({ next: d => this.detalle.set(d), error: () => undefined });
  }

  /** @param d detalle nuevo (por ejemplo, tras un recuento del supervisor) */
  recibir(d: ArqueoDetalle): void {
    this.detalle.set(d);
  }

  /** @param m medio @returns texto */
  protected textoMedio(m: MedioPago): string {
    return MEDIOS[m];
  }

  /** @param e clic del enlace; @param s soporte que se descarga */
  protected abrir(e: Event, s: SoporteArqueo): void {
    e.preventDefault();
    this.caja.contenidoSoporte(s.documentoId!).subscribe({
      next: b => descargar(b, s.nombreArchivo ?? 'soporte'),
      error: err => this.avisos.error(err),
    });
  }
}
