import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { EntregaAtrasada, OrdenResumen } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { IndicadoresComprasService } from '../../core/servicios/indicadores-compras.service';
import { OrdenesService } from '../../core/servicios/ordenes.service';
import { Avisos } from '../../core/ui/avisos';

/** Órdenes que esperan mercancía: despachadas o recibidas en parte, y arriba las entregas atrasadas (spec 057). */
@Component({
  selector: 'sc-recepcion-lista',
  imports: [RouterLink, Estado, FechaPipe, PesosPipe],
  template: `
    <div class="pagina">
      <div>
        <p class="migas"><a routerLink="/app/inicio">Inicio</a> / Recepción</p>
        <div class="encabezado"><div><h1>Recepción</h1><p>Órdenes despachadas o con entregas pendientes. La recepción es lo único que sube el stock por compra.</p></div></div>
      </div>
      @if ((atrasadas() ?? []).length) {
        <section class="tarjeta atrasadas" aria-labelledby="t-atrasadas">
          <h2 id="t-atrasadas"><span class="material-symbols-outlined" aria-hidden="true">schedule</span> Entregas atrasadas</h2>
          <p class="texto-chico texto-2">Órdenes que pasaron su fecha de entrega sin recibirse completas. Al proveedor y a compras ya se les avisó.</p>
          <div class="tabla-contenedor">
            <table class="tabla">
              <thead><tr><th>Orden</th><th>Proveedor</th><th>Estado</th><th>Esperada</th><th class="num">Días de atraso</th></tr></thead>
              <tbody>
                @for (a of atrasadas(); track a.ordenId) {
                  <tr>
                    <td><a [routerLink]="['/app/ordenes', a.ordenId]"><strong>{{ a.consecutivo }}</strong></a></td>
                    <td>{{ a.proveedor }}</td><td><sc-estado [valor]="a.estado" /></td>
                    <td>{{ a.fechaEsperada | fecha: 'corta' }}</td>
                    <td class="num"><span class="chip" [class.rojo]="a.diasAtraso > 3" [class.ambar]="a.diasAtraso <= 3">{{ a.diasAtraso }}</span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </section>
      }
      <div class="rejilla tarjetas">
        @for (o of lista() ?? []; track o.id) {
          <a class="tarjeta orden" [routerLink]="['/app/recepcion', o.id]">
            <div class="separado"><strong>{{ o.consecutivo }}</strong><sc-estado [valor]="o.estado" /></div>
            <span>{{ o.proveedorRazonSocial }}</span>
            <span class="texto-chico texto-2">Destino {{ o.bodegaDestinoNombre }} · esperada {{ o.fechaEntregaEsperada | fecha: 'corta' }}</span>
            <span class="texto-chico texto-2">Total {{ o.total | pesos }}</span>
            <span class="boton chico">Recibir</span>
          </a>
        } @empty {
          <p class="tarjeta vacio">{{ lista() ? 'No hay mercancía por recibir.' : 'Cargando…' }}</p>
        }
      </div>
    </div>
  `,
  styles: `
    .tarjetas { grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); }
    .orden { display: flex; flex-direction: column; gap: 6px; color: inherit; text-decoration: none; }
    .orden:hover { border-color: #f0b9a4; }
    .orden .boton { align-self: flex-start; margin-top: 6px; }
    .atrasadas { margin-bottom: 14px; border-left: 4px solid #dc2626; }
    .atrasadas h2 { display: flex; align-items: center; gap: 6px; font-size: 16px; margin: 0 0 4px; }
  `,
})
export class RecepcionLista implements OnInit {
  private readonly servicio = inject(OrdenesService);
  private readonly avisos = inject(Avisos);
  private readonly indicadores = inject(IndicadoresComprasService);

  protected readonly lista = signal<OrdenResumen[] | null>(null);
  /** Órdenes que pasaron su fecha de entrega (spec 057). */
  protected readonly atrasadas = signal<EntregaAtrasada[] | null>(null);

  ngOnInit(): void {
    this.indicadores.atrasadas().subscribe({ next: a => this.atrasadas.set(a), error: () => this.atrasadas.set([]) });
    forkJoin([this.servicio.buscar({ estado: 'DESPACHADA' }), this.servicio.buscar({ estado: 'RECIBIDA_PARCIAL' })]).subscribe({
      next: ([a, b]) => this.lista.set([...(a.contenido ?? []), ...(b.contenido ?? [])]),
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
  }
}
