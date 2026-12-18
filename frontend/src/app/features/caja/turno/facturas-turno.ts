import { Component, OnInit, inject, input, signal } from '@angular/core';

import { MedioPagoVenta, Pagina, Venta, VentaResumen } from '../../../core/api/modelos';
import { FechaPipe, NumeroPipe, PesosPipe } from '../../../core/formato/formato';
import { VentaService } from '../../../core/servicios/venta.service';
import { Avisos } from '../../../core/ui/avisos';
import { VentanaVidrio } from '../../../core/ui/ventana-vidrio';
import { MEDIOS_VENTA } from '../../pos/pos';
import { CambioPago } from '../../ventas/cambio-pago';
import { imprimirTiquete } from '../../pos/tiquete';

/**
 * Facturas del turno abierto (spec 021): lista paginada de 20 con número, hora, cliente, total, medios y estado, y por
 * fila reimprimir (sale como COPIA), ver el detalle con líneas y pagos, y cambiar el método de pago (spec 029, con el
 * PIN del supervisor si no tiene el permiso). El backend solo
 * deja al cajero listar su propio turno abierto; lo esperado de la caja sigue oculto (cierre ciego, D20).
 */
@Component({
  selector: 'sc-facturas-turno',
  imports: [PesosPipe, NumeroPipe, FechaPipe, CambioPago, VentanaVidrio],
  template: `
    <section class="tarjeta sin-relleno">
      <h2 class="titulo">Facturas del turno</h2>
      <div class="tabla-contenedor"><table class="tabla">
        <thead><tr><th>Número</th><th>Hora</th><th>Cliente</th><th class="num">Total</th><th>Medio de pago</th><th>Estado</th><th></th></tr></thead>
        <tbody>
          @for (v of pagina()?.contenido ?? []; track v.id) {
            <tr [class.anulada]="v.estado === 'ANULADA'">
              <td><strong>{{ v.consecutivo }}</strong></td>
              <td>{{ v.confirmadaEn | fecha: 'hora' }}</td>
              <td>{{ v.cliente }}</td>
              <td class="num">{{ v.totalAPagar | pesos }}</td>
              <td>{{ textoMedios(v.medios) }}</td>
              <td>{{ v.estado === 'ANULADA' ? 'Anulada' : 'Confirmada' }}</td>
              <td class="num acciones">
                <button type="button" class="boton chico" (click)="reimprimir(v)">Reimprimir</button>
                <button type="button" class="boton chico" (click)="ver(v)">Detalle</button>
                @if (v.estado !== 'ANULADA') { <button type="button" class="boton chico" (click)="editar(v)">Cambiar pago</button> }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="7" class="vacio">{{ pagina() ? 'Todavía no hay facturas en este turno.' : 'Cargando…' }}</td></tr>
          }
        </tbody>
      </table></div>
      @if ((pagina()?.totalPaginas ?? 0) > 1) {
        <div class="fila paginacion">
          <button type="button" class="boton chico" [disabled]="pagina()!.pagina === 0" (click)="cargar(pagina()!.pagina! - 1)">Anterior</button>
          <span>Página {{ pagina()!.pagina! + 1 }} de {{ pagina()!.totalPaginas }}</span>
          <button type="button" class="boton chico" [disabled]="pagina()!.pagina! + 1 >= pagina()!.totalPaginas!" (click)="cargar(pagina()!.pagina! + 1)">Siguiente</button>
        </div>
      }
    </section>

    @if (detalle(); as d) {
      <sc-ventana-vidrio [abierta]="true" idTitulo="ft-detalle" [titulo]="'Factura ' + d.consecutivo"
        [bloquearCierre]="editando()" (cerrar)="cerrarDetalle()">
        <span subtitulo>{{ d.confirmadaEn | fecha: 'hora' }}@if (d.vendedor) { · vendió {{ d.vendedor }} }</span>
        @if (d.estado === 'ANULADA') { <span etiqueta class="chip rojo">Anulada</span> }
        <div cifra><span>Total pagado</span><strong>{{ d.totalAPagar | pesos }}</strong></div>
        <div franja class="franja-datos">
          <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">person</span><span class="etq">Cliente</span><strong>{{ d.cliente }}</strong></div>
          <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event</span><span class="etq">Hora</span><strong>{{ d.confirmadaEn | fecha: 'hora' }}</strong></div>
        </div>
        <section class="seccion-vidrio">
          <h3>Productos</h3>
          <div class="tabla-contenedor tabla-vidrio"><table class="tabla">
            <thead><tr><th>Producto</th><th class="num">Cantidad</th><th class="num">Precio</th><th class="num">Total</th></tr></thead>
            <tbody>@for (l of d.lineas ?? []; track $index) {
              <tr><td>{{ l.nombre }}</td><td class="num">{{ l.cantidad | numero }} {{ l.unidad }}</td>
                <td class="num">{{ l.precioUnitario | pesos }}</td><td class="num">{{ l.totalLinea | pesos }}</td></tr>
            }</tbody>
            <tfoot><tr><td colspan="3" class="num">Total pagado</td><td class="num">{{ d.totalAPagar | pesos }}</td></tr></tfoot>
          </table></div>
        </section>
        <section class="seccion-vidrio">
          <h3>Pagos</h3>
          <ul class="sin-margen">@for (p of d.pagos ?? []; track $index) {
            <li>{{ textoMedio(p.medio) }}: {{ p.monto | pesos }}</li>
          }</ul>
        </section>
        @if (d.cambiosPago?.length) {
          <section class="seccion-vidrio">
            <h3>Correcciones de pago</h3>
            @for (c of d.cambiosPago ?? []; track $index) {
              <p class="nota-vidrio sin-margen">Pago corregido {{ c.fecha | fecha: 'hora' }} por {{ c.usuario }}@if (c.autorizadoPor) { (autorizó {{ c.autorizadoPor }}) }: {{ c.motivo }}</p>
            }
          </section>
        }
        @if (editando()) {
          <sc-cambio-pago [venta]="d" [turnoId]="turnoId()" (cambiado)="alCambiar($event)" (cancelado)="editando.set(false)" />
        }
        <button pie type="button" class="boton" [disabled]="editando()" (click)="cerrarDetalle()">Cerrar</button>
      </sc-ventana-vidrio>
    }
  `,
  styles: `
    .titulo { margin: 0; padding: 14px 20px 0; }
    .acciones { white-space: nowrap; button + button { margin-left: 4px; } }
    tr.anulada td { color: var(--sc-texto-3); }
    .paginacion { padding: 10px 20px; align-items: center; }
  `,
})
export class FacturasTurno implements OnInit {
  private readonly ventas = inject(VentaService);
  private readonly avisos = inject(Avisos);

  /** Turno abierto del cajero. */
  readonly turnoId = input.required<number>();

  protected readonly pagina = signal<Pagina<VentaResumen> | null>(null);
  protected readonly detalle = signal<Venta | null>(null);
  /** Se está cambiando el método de pago de la factura abierta (spec 029). */
  protected readonly editando = signal(false);

  ngOnInit(): void {
    this.cargar();
  }

  /** @param pagina página (20 por página) */
  protected cargar(pagina = 0): void {
    this.ventas.buscar({ turnoId: this.turnoId(), pagina }).subscribe({
      next: p => this.pagina.set(p),
      error: e => this.avisos.error(e),
    });
  }

  /** @param v factura; el tiquete sale como COPIA y la reimpresión queda en la auditoría */
  protected reimprimir(v: VentaResumen): void {
    this.ventas.tiquete(v.id!).subscribe({ next: t => imprimirTiquete(t), error: e => this.avisos.error(e) });
  }

  /** @param v factura; abre su detalle con líneas y pagos */
  protected ver(v: VentaResumen): void {
    this.editando.set(false);
    this.ventas.obtener(v.id!).subscribe({ next: d => this.detalle.set(d), error: e => this.avisos.error(e) });
  }

  /** @param v factura; abre su detalle con el formulario para cambiar el método de pago */
  protected editar(v: VentaResumen): void {
    this.ventas.obtener(v.id!).subscribe({
      next: d => {
        this.detalle.set(d);
        this.editando.set(true);
      },
      error: e => this.avisos.error(e),
    });
  }

  /** Cierra el detalle de la factura y el formulario de cambio de pago, si estaba abierto. */
  protected cerrarDetalle(): void {
    this.editando.set(false);
    this.detalle.set(null);
  }

  /** @param v factura con los pagos corregidos */
  protected alCambiar(v: Venta): void {
    this.detalle.set(v);
    this.editando.set(false);
    this.cargar(this.pagina()?.pagina ?? 0);
  }

  /** @param medios medios usados @returns texto ("Efectivo y Transferencia") */
  protected textoMedios(medios: MedioPagoVenta[] | undefined): string {
    const textos = (medios ?? []).map(m => MEDIOS_VENTA[m] ?? m);
    return textos.length ? textos.join(' y ') : '—';
  }

  /** @param m medio @returns texto */
  protected textoMedio(m: MedioPagoVenta | undefined): string {
    return m ? MEDIOS_VENTA[m] ?? m : '—';
  }
}
