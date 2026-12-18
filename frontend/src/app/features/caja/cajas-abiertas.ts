import { Component, OnInit, inject, signal } from '@angular/core';

import { Turno, TurnoAbierto } from '../../core/api/modelos';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { CajaService } from '../../core/servicios/caja.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { CierreTurno } from './turno/cierre-turno';
import { MovimientoCaja, TIPOS_MOVIMIENTO, TipoMovimiento } from './turno/movimiento-caja';

/** Lo que se hace sobre el turno elegido: un movimiento de efectivo o cerrarlo. */
export type AccionAjena = TipoMovimiento | 'CERRAR';

/**
 * Cajas abiertas (spec 048, D29), para quien tiene el permiso "Cerrar y operar turnos de otros". Lista los turnos
 * abiertos de la empresa con su cajero, desde cuándo y el efectivo esperado (lo calcula el backend), y deja registrar
 * un retiro, un gasto o un ingreso, o cerrar el turno contando el efectivo. Todo queda a nombre de quien lo hace.
 */
@Component({
  selector: 'sc-cajas-abiertas',
  imports: [PesosPipe, FechaPipe, VentanaVidrio, MovimientoCaja, CierreTurno],
  template: `
    <section class="tarjeta sin-relleno">
      <p class="texto-chico texto-2 nota">Aquí están las cajas con turno abierto. Con el permiso puede registrar retiros, gastos e ingresos
        o cerrar el turno de otra persona; el movimiento y el cierre quedan a su nombre y en la auditoría.</p>
      @if (cargado()) {
        <div class="tabla-contenedor">
          <table class="tabla">
            <thead><tr><th>Caja</th><th>Cajero</th><th>Desde</th><th class="num">Base</th><th class="num">Efectivo esperado</th><th></th></tr></thead>
            <tbody>
              @for (t of turnos(); track t.turnoId) {
                <tr>
                  <td><strong>{{ t.caja }}</strong></td>
                  <td>{{ t.cajero }}</td>
                  <td>{{ t.abiertoEn | fecha }}</td>
                  <td class="num">{{ t.baseApertura | pesos }}</td>
                  <td class="num">{{ t.esperadoEfectivo | pesos }}</td>
                  <td class="num acciones">
                    @for (tipo of tipos; track tipo) {
                      <button type="button" class="boton chico" (click)="elegir(t, tipo)">{{ textos[tipo] }}</button>
                    }
                    <button type="button" class="boton chico peligro" (click)="elegir(t, 'CERRAR')">Cerrar turno</button>
                  </td>
                </tr>
              } @empty {
                <tr><td colspan="6" class="vacio">No hay cajas con turno abierto.</td></tr>
              }
            </tbody>
          </table>
        </div>
      } @else { <p class="cargando">Cargando cajas abiertas…</p> }
    </section>

    @if (elegido(); as t) {
      <sc-ventana-vidrio [abierta]="true" [titulo]="titulo()" (cerrar)="soltar()">
        <span subtitulo>{{ accion() === 'CERRAR' ? 'Cuenta el efectivo para cerrar este turno; queda a tu nombre y en la auditoría.' : 'El movimiento queda a tu nombre y en la auditoría.' }}</span>
        <div franja class="franja-datos">
          <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">point_of_sale</span><span class="etq">Caja</span><strong>{{ t.caja }}</strong></div>
          <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">person</span><span class="etq">Cajero</span><strong>{{ t.cajero }}</strong></div>
          <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event</span><span class="etq">Abierto desde</span><strong>{{ t.abiertoEn | fecha }}</strong></div>
        </div>
        @if (accion() === 'CERRAR') {
          <sc-cierre-turno [turnoId]="t.turnoId!" (cerrado)="alCerrar($event)" />
        } @else {
          <sc-movimiento-caja [turnoId]="t.turnoId!" [tipo]="movimiento()" (actualizado)="alMover()" />
        }
      </sc-ventana-vidrio>
    }
  `,
  styles: `
    .nota { margin: 12px 16px 0; }
    .acciones { display: flex; gap: 6px; flex-wrap: wrap; justify-content: flex-end; }
  `,
})
export class CajasAbiertas implements OnInit {
  private readonly servicio = inject(CajaService);
  private readonly avisos = inject(Avisos);

  protected readonly tipos: TipoMovimiento[] = ['RETIRO', 'GASTO', 'INGRESO'];
  protected readonly textos = TIPOS_MOVIMIENTO;
  protected readonly turnos = signal<TurnoAbierto[]>([]);
  protected readonly cargado = signal(false);
  protected readonly elegido = signal<TurnoAbierto | null>(null);
  protected readonly accion = signal<AccionAjena>('RETIRO');

  ngOnInit(): void {
    this.cargar();
  }

  /** Vuelve a leer los turnos abiertos y sus esperados. */
  protected cargar(): void {
    this.servicio.abiertos().subscribe({
      next: l => {
        this.turnos.set(l);
        this.cargado.set(true);
      },
      error: e => {
        this.cargado.set(true);
        this.avisos.error(e);
      },
    });
  }

  /**
   * @param t      turno sobre el que se actúa
   * @param accion movimiento de efectivo o cierre
   */
  protected elegir(t: TurnoAbierto, accion: AccionAjena): void {
    this.accion.set(accion);
    this.elegido.set(t);
  }

  /** Cierra la ventana sin hacer nada más. */
  protected soltar(): void {
    this.elegido.set(null);
  }

  /** @returns el tipo de movimiento de la acción elegida (retiro si no es un movimiento) */
  protected movimiento(): TipoMovimiento {
    const a = this.accion();
    return a === 'CERRAR' ? 'RETIRO' : a;
  }

  /** @returns título de la ventana según la acción y la caja */
  protected titulo(): string {
    const t = this.elegido();
    const que = this.accion() === 'CERRAR' ? 'Cerrar turno' : TIPOS_MOVIMIENTO[this.movimiento()];
    return `${que} · ${t?.caja ?? ''} · ${t?.cajero ?? ''}`;
  }

  /** Un movimiento quedó registrado: cierra la ventana y refresca el esperado. */
  protected alMover(): void {
    this.soltar();
    this.cargar();
  }

  /** @param t turno ya cerrado con su tiquete (esperado, contado y diferencia) */
  protected alCerrar(t: Turno): void {
    this.soltar();
    this.avisos.ok(t.requiereAprobacion
      ? 'Turno cerrado: la diferencia pasa la tolerancia y queda por aprobar.'
      : 'Turno cerrado: cuadró dentro de la tolerancia.');
    this.cargar();
  }
}
