import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Presentacion } from '../../core/api/modelos';
import { NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { InventarioService } from '../../core/servicios/inventario.service';
import { Avisos } from '../../core/ui/avisos';
import { Cifra } from '../../core/ui/cifra';

/** Lo que se escribe para una presentación nueva o editada. */
interface Borrador {
  id: number | null;
  nombre: string;
  cantidad: number | null;
  codigoBarras: string;
  precioVenta: number | null;
}

/**
 * Spec 045: presentaciones de un producto (Caja de 50, Bolsa de 10…). Cada una dice cuántas unidades del producto trae;
 * el servidor calcula el valor por unidad y el precio sugerido. El precio propio solo lo fija quien maneja precios.
 */
@Component({
  selector: 'sc-presentaciones-producto',
  imports: [FormsModule, Cifra, PesosPipe, NumeroPipe],
  template: `
    <section class="presentaciones" aria-labelledby="t-presentaciones">
      <h3 id="t-presentaciones">Presentaciones <span class="texto-chico texto-2">caja, bolsa, paquete o rollo; el stock sigue en {{ unidad() }}</span></h3>
      @if (lista(); as l) {
        @for (p of l; track p.id) {
          <div class="fila-pres" [class.inactiva]="!p.activo">
            <div class="datos">
              <strong>{{ p.nombre }}</strong>
              <span class="texto-chico texto-2">{{ p.cantidad | numero }} {{ unidad() }}@if (p.codigoBarras) { · código {{ p.codigoBarras }} }@if (!p.activo) { · inactiva }</span>
              <span class="texto-chico">
                @if (p.precioEfectivo != null) {
                  {{ p.precioEfectivo | pesos }} {{ p.precioVenta != null ? '(precio propio)' : '(unidad × ' + (p.cantidad | numero) + ')' }}
                  · <strong>{{ p.valorPorUnidad | pesos }} por {{ unidad() }}</strong>
                  @if (p.precioVenta != null && p.precioSugerido != null) { · sin precio propio serían {{ p.precioSugerido | pesos }} }
                } @else { Sin precio: fija primero el precio de la unidad }
                @if (p.costoPresentacion != null) { · costo {{ p.costoPresentacion | pesos }} }
              </span>
            </div>
            @if (puedeGestionar()) {
              <div class="fila">
                <button type="button" class="boton chico" (click)="editar(p)">Editar</button>
                <button type="button" class="boton chico" [disabled]="trabajando()" (click)="cambiarEstado(p)">{{ p.activo ? 'Desactivar' : 'Activar' }}</button>
              </div>
            }
          </div>
        } @empty {
          <p class="texto-chico texto-2">Este producto se vende solo por {{ unidad() }}.</p>
        }
      } @else {
        <p class="texto-chico texto-2">Cargando presentaciones…</p>
      }

      @if (puedeGestionar()) {
        @if (borrador(); as b) {
          <div class="form-pres" role="group" [attr.aria-label]="b.id ? 'Editar presentación' : 'Presentación nueva'">
            <div class="campo"><label for="pr-nombre">Nombre</label>
              <input id="pr-nombre" class="entrada" maxlength="60" placeholder="Caja de 50" [ngModel]="b.nombre"
                     (ngModelChange)="cambiar('nombre', $event)"></div>
            <div class="campo"><label for="pr-cant">Trae ({{ unidad() }})</label>
              <input scCifra [decimales]="4" id="pr-cant" min="0" class="entrada num" [ngModel]="b.cantidad"
                     (ngModelChange)="cambiar('cantidad', $event)"></div>
            <div class="campo"><label for="pr-cb">Código de barras (opcional)</label>
              <input id="pr-cb" class="entrada" maxlength="60" [ngModel]="b.codigoBarras" (ngModelChange)="cambiar('codigoBarras', $event)"></div>
            @if (puedePrecios()) {
              <div class="campo"><label for="pr-precio">Precio propio (opcional)</label>
                <input scCifra id="pr-precio" min="0" class="entrada num" [ngModel]="b.precioVenta" (ngModelChange)="cambiar('precioVenta', $event)">
                <span class="ayuda">Vacío: se cobra el precio de la unidad × lo que trae.</span></div>
            }
            <div class="fila">
              <button type="button" class="boton primario chico" [disabled]="trabajando()" (click)="guardar()">{{ b.id ? 'Guardar' : 'Agregar' }}</button>
              <button type="button" class="boton chico" (click)="borrador.set(null)">Cancelar</button>
            </div>
          </div>
        } @else {
          <button type="button" class="boton chico" (click)="nueva()"><span class="material-symbols-outlined">add</span> Agregar presentación</button>
        }
      }
    </section>
  `,
  styles: `
    .presentaciones { display: grid; gap: 8px; padding-top: 8px; border-top: 1px solid var(--sc-borde); }
    .presentaciones h3 { margin: 0; font-size: 15px; display: flex; flex-wrap: wrap; gap: 6px; align-items: baseline; }
    .fila-pres { display: flex; flex-wrap: wrap; gap: 8px 12px; align-items: center; justify-content: space-between; padding: 6px 0; }
    .fila-pres.inactiva { opacity: .6; }
    .datos { display: grid; gap: 2px; min-width: 0; }
    .form-pres { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 8px 12px; align-items: end; }
    .form-pres .fila { grid-column: 1 / -1; }
  `,
})
export class PresentacionesProducto implements OnInit {
  private readonly servicio = inject(InventarioService);
  private readonly avisos = inject(Avisos);

  readonly productoId = input.required<number>();
  /** Código de la unidad del producto (en la que está el stock). */
  readonly unidad = input('UND');
  readonly puedeGestionar = input(false);
  readonly puedePrecios = input(false);

  protected readonly lista = signal<Presentacion[] | null>(null);
  protected readonly borrador = signal<Borrador | null>(null);
  protected readonly trabajando = signal(false);

  ngOnInit(): void {
    this.cargar();
  }

  protected nueva(): void {
    this.borrador.set({ id: null, nombre: '', cantidad: null, codigoBarras: '', precioVenta: null });
  }

  /** @param p presentación que se edita */
  protected editar(p: Presentacion): void {
    this.borrador.set({ id: p.id!, nombre: p.nombre ?? '', cantidad: p.cantidad ?? null, codigoBarras: p.codigoBarras ?? '',
      precioVenta: p.precioVenta ?? null });
  }

  /** @param campo campo del borrador; @param valor lo escrito */
  protected cambiar(campo: keyof Borrador, valor: unknown): void {
    this.borrador.update(b => (b ? { ...b, [campo]: valor } : b));
  }

  protected guardar(): void {
    const b = this.borrador();
    if (!b) {
      return;
    }
    if (!b.nombre.trim() || !b.cantidad || b.cantidad <= 0) {
      this.avisos.ok('Escribe el nombre y cuántas unidades trae.');
      return;
    }
    const datos = { nombre: b.nombre.trim(), cantidad: b.cantidad, codigoBarras: b.codigoBarras.trim() || undefined,
      precioVenta: b.precioVenta ?? undefined };
    this.trabajando.set(true);
    (b.id ? this.servicio.actualizarPresentacion(this.productoId(), b.id, datos)
      : this.servicio.crearPresentacion(this.productoId(), datos)).subscribe({
      next: p => {
        this.trabajando.set(false);
        this.borrador.set(null);
        const porUnidad = p.valorPorUnidad != null ? new Intl.NumberFormat('es-CO').format(p.valorPorUnidad) : null;
        this.avisos.ok(`${p.nombre} guardada: ${porUnidad != null ? 'sale a $ ' + porUnidad + ' por ' + this.unidad() : 'sin precio todavía'}.`);
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param p presentación que se activa o desactiva */
  protected cambiarEstado(p: Presentacion): void {
    this.trabajando.set(true);
    this.servicio.estadoPresentacion(this.productoId(), p.id!, !p.activo).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  private cargar(): void {
    this.servicio.presentaciones(this.productoId()).subscribe({
      next: l => this.lista.set(l),
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
  }
}
