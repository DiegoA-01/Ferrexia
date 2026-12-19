import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { TableroGrupo } from '../../core/api/modelos';
import { PesosPipe } from '../../core/formato/formato';
import { mensajeError } from '../../core/http/api';
import { DuenoService } from '../../core/servicios/dueno.service';

/**
 * Tablero de mis sedes (spec 065): ventas, compras e inventario de cada sede del dueño con filtro de fechas. Todas las
 * cifras y el total vienen calculados del backend; esta pantalla solo las dibuja. Si la sesión no es de un dueño, el
 * servidor responde 404 y la pantalla lo dice.
 */
@Component({
  selector: 'sc-tablero-sedes',
  imports: [FormsModule, PesosPipe],
  template: `
    <div class="pagina">
      <div><h1>Tablero de mis sedes</h1>
        <p class="texto-2">Las cifras de todas tus sedes en un periodo. Para trabajar en una, usa "Cambiar de sede" en el menú.</p></div>

      <section class="tarjeta">
        <form class="filtros" (ngSubmit)="cargar()">
          <div class="campo"><label for="gd">Desde</label>
            <input id="gd" name="desde" type="date" class="entrada" [(ngModel)]="desde"></div>
          <div class="campo"><label for="gh">Hasta</label>
            <input id="gh" name="hasta" type="date" class="entrada" [(ngModel)]="hasta"></div>
          <button type="submit" class="boton primario" [disabled]="cargando()">Consultar</button>
        </form>
        @if (tablero(); as t) {
          <p class="texto-chico texto-2">Periodo del {{ t.desde }} al {{ t.hasta }}. Ventas netas = ventas menos devoluciones; compras con impuestos; inventario a costo.</p>
          <div class="tabla-contenedor">
            <table class="tabla">
              <thead><tr><th>Sede</th><th class="num">Ventas netas</th><th class="num">Compras</th><th class="num">Inventario valorizado</th></tr></thead>
              <tbody>
                @for (f of t.empresas ?? []; track f.empresaId) {
                  <tr><td>{{ f.razonSocial }}</td><td class="num">{{ f.ventasNetas | pesos }}</td>
                    <td class="num">{{ f.compras | pesos }}</td><td class="num">{{ f.inventarioValorizado | pesos }}</td></tr>
                } @empty {
                  <tr><td colspan="4" class="vacio">Sin sedes.</td></tr>
                }
              </tbody>
              @if (t.total; as g) {
                <tfoot><tr class="total"><td>Total de mis sedes</td><td class="num">{{ g.ventasNetas | pesos }}</td>
                  <td class="num">{{ g.compras | pesos }}</td><td class="num">{{ g.inventarioValorizado | pesos }}</td></tr></tfoot>
              }
            </table>
          </div>
        } @else if (error()) {
          <div class="aviso rojo" role="alert">{{ error() }}</div>
        } @else {
          <p class="vacio">Cargando…</p>
        }
      </section>
    </div>
  `,
  styles: `
    .pagina { display: flex; flex-direction: column; gap: 20px; }
    h1, h2, p { margin: 0 0 8px; }
    .filtros { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 12px; margin-bottom: 12px; }
    tfoot .total td { font-weight: 700; border-top: 2px solid #ddd; }
  `,
})
export class TableroSedes implements OnInit {
  private readonly servicio = inject(DuenoService);

  protected readonly tablero = signal<TableroGrupo | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly cargando = signal(false);
  protected desde = '';
  protected hasta = '';

  ngOnInit(): void {
    this.cargar();
  }

  /** Pide el tablero del periodo escrito (vacío = el mes en curso, lo decide el backend). */
  protected cargar(): void {
    this.cargando.set(true);
    this.error.set(null);
    this.servicio.tablero(this.desde || null, this.hasta || null).subscribe({
      next: t => {
        this.tablero.set(t);
        this.cargando.set(false);
      },
      error: e => {
        this.cargando.set(false);
        this.error.set(e?.status === 404 ? 'Este tablero es solo para el dueño del negocio.' : mensajeError(e));
      },
    });
  }
}
