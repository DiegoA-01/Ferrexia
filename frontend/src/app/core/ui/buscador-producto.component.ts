import { Component, ElementRef, HostListener, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Producto } from '../api/modelos';
import { InventarioService } from '../servicios/inventario.service';

let secuencia = 0;

/**
 * Buscador de producto (spec 039): combobox accesible con lista flotante propia. Se abre al enfocar o hacer clic,
 * sin texto muestra los primeros 15 productos activos por nombre, sugiere desde el primer carácter (código o nombre; el backend pone primero los que empiezan por el texto), se maneja
 * con flechas, Enter y Escape, y emite el producto elegido. No ofrece los productos generales con variantes (spec 028).
 */
@Component({
  selector: 'sc-buscador-producto',
  imports: [FormsModule],
  template: `
    <div class="caja">
      <input class="entrada" type="text" autocomplete="off" role="combobox"
             [id]="idEntrada()" [attr.aria-label]="etiqueta()" [placeholder]="placeholder()"
             [attr.aria-expanded]="abierta()" [attr.aria-controls]="idLista" aria-autocomplete="list"
             [attr.aria-activedescendant]="activa() >= 0 ? idOpcion(activa()) : null"
             [disabled]="deshabilitado()" [ngModel]="texto()" (ngModelChange)="escribir($event)"
             (focus)="abrir()" (click)="abrir()" (keydown)="teclado($event)">
      @if (texto() && !deshabilitado()) {
        <button type="button" class="limpiar" aria-label="Quitar producto" (mousedown)="$event.preventDefault()" (click)="limpiar()">
          <span class="material-symbols-outlined" aria-hidden="true">close</span></button>
      }
      @if (abierta()) {
        <ul class="lista" role="listbox" [id]="idLista" [attr.aria-label]="'Productos'">
          @for (p of opciones(); track p.id; let i = $index) {
            <li role="option" [id]="idOpcion(i)" [class.activa]="i === activa()" [attr.aria-selected]="i === activa()"
                (mousedown)="$event.preventDefault()" (click)="elegir(p)" (mouseenter)="activa.set(i)">
              <span class="codigo">{{ p.codigo }}</span>
              <span class="nombre">{{ p.nombre }}</span>
              @if (p.unidadMedida?.codigo) { <span class="unidad">{{ p.unidadMedida?.codigo }}</span> }
            </li>
          } @empty {
            <li class="vacio" role="presentation">{{ mensajeVacio() }}</li>
          }
        </ul>
      }
    </div>
  `,
  styles: `
    :host { display: block; }
    .caja { position: relative; }
    .entrada { width: 100%; padding-right: 36px; box-sizing: border-box; }
    .limpiar {
      position: absolute; right: 6px; top: 50%; transform: translateY(-50%); border: 0; background: transparent; cursor: pointer;
      width: 28px; height: 28px; border-radius: 50%; color: var(--sc-texto-2); display: grid; place-items: center;
      &:hover { background: #f1f1f1; }
      &:focus-visible { outline: 3px solid #f6b9a3; }
      .material-symbols-outlined { font-size: 18px; }
    }
    .lista {
      position: absolute; z-index: 30; left: 0; right: 0; top: calc(100% + 4px); margin: 0; padding: 6px; list-style: none;
      background: #fff; border: 1px solid var(--sc-borde, #e0e0e0); border-radius: 12px; box-shadow: 0 12px 28px rgba(0, 0, 0, .16);
      max-height: 280px; overflow-y: auto; scrollbar-width: none;
      &::-webkit-scrollbar { display: none; }
    }
    li[role='option'] {
      display: grid; grid-template-columns: auto 1fr auto; gap: 10px; align-items: baseline; padding: 9px 12px; border-radius: 8px; cursor: pointer;
      &.activa { background: #fdeee8; }
    }
    .codigo { font-weight: 700; font-size: 13px; }
    .nombre { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .unidad { font-size: 12px; color: var(--sc-texto-2); }
    .vacio { padding: 10px 12px; color: var(--sc-texto-2); font-size: 13px; }
  `,
})
export class BuscadorProductoComponent {
  private readonly servicio = inject(InventarioService);
  private readonly anfitrion = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Producto elegido, para mostrarlo al editar; {@code null} = nada elegido. */
  readonly producto = input<Producto | null>(null);
  /** Texto de ayuda del campo. */
  readonly placeholder = input('Escribe código o nombre');
  /** Nombre accesible del campo. */
  readonly etiqueta = input('Producto');
  /** Id del campo, para enlazar una etiqueta externa. */
  readonly idCampo = input<string | null>(null);
  readonly deshabilitado = input(false);
  /** Se emite el producto elegido, o {@code null} al limpiar. */
  readonly elegido = output<Producto | null>();

  protected readonly texto = signal('');
  protected readonly opciones = signal<Producto[]>([]);
  protected readonly abierta = signal(false);
  protected readonly activa = signal(-1);
  protected readonly buscando = signal(false);
  protected readonly idLista = `sc-bp-lista-${++secuencia}`;
  private readonly idBase = `sc-bp-${secuencia}`;
  private espera: ReturnType<typeof setTimeout> | null = null;
  private consulta = 0;
  /** {@code true} mientras la persona corrige un producto ya elegido: el campo no se vacía solo. */
  private escribiendo = false;

  constructor() {
    effect(() => {
      const p = this.producto();
      if (p) {
        this.texto.set(this.rotulo(p));
      } else if (this.escribiendo) {
        this.escribiendo = false;
      } else {
        this.texto.set('');
      }
    });
  }

  /** @returns id del input */
  protected idEntrada(): string {
    return this.idCampo() ?? this.idBase;
  }

  /** @param i posición; id de la opción para {@code aria-activedescendant} */
  protected idOpcion(i: number): string {
    return `${this.idBase}-op-${i}`;
  }

  /** @param p producto; texto que queda en el campo al elegirlo */
  private rotulo(p: Producto): string {
    return `${p.codigo} · ${p.nombre}`;
  }

  /** @returns lo que se dice cuando no hay sugerencias */
  protected mensajeVacio(): string {
    if (this.buscando()) {
      return 'Buscando…';
    }
    return this.texto().trim() ? 'No hay productos con ese texto.' : 'No hay productos en el catálogo.';
  }

  /** Abre la lista (al enfocar o hacer clic). */
  protected abrir(): void {
    if (this.deshabilitado()) {
      return;
    }
    this.abierta.set(true);
    if (!this.opciones().length && !this.texto().trim()) {
      this.buscar('');
    }
  }

  /** @param texto lo escrito; pide sugerencias desde el primer carácter, con 250 ms de espera entre teclas */
  protected escribir(texto: string): void {
    this.texto.set(texto);
    if (this.producto()) {
      this.escribiendo = true;
      this.elegido.emit(null);
    }
    this.abierta.set(true);
    if (this.espera) {
      clearTimeout(this.espera);
    }
    if (!texto.trim()) {
      this.buscar('');
      return;
    }
    this.espera = setTimeout(() => this.buscar(texto.trim()), 250);
  }

  /** @param texto texto a buscar (vacío = primeros del catálogo) */
  private buscar(texto: string): void {
    const turno = ++this.consulta;
    this.buscando.set(true);
    this.servicio.productos({ texto: texto || null, tamano: 15, agrupadores: false }).subscribe({
      next: p => {
        if (turno !== this.consulta) {
          return;
        }
        this.buscando.set(false);
        this.opciones.set(p.contenido ?? []);
        this.activa.set(p.contenido?.length ? 0 : -1);
      },
      error: () => {
        if (turno === this.consulta) {
          this.buscando.set(false);
        }
      },
    });
  }

  /** @param e tecla: flechas mueven, Enter elige, Escape cierra */
  protected teclado(e: KeyboardEvent): void {
    const n = this.opciones().length;
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      if (!this.abierta()) {
        this.abierta.set(true);
        return;
      }
      if (n) {
        const paso = e.key === 'ArrowDown' ? 1 : -1;
        this.activa.set((this.activa() + paso + n) % n);
        this.anfitrion.nativeElement.querySelector(`#${this.idOpcion(this.activa())}`)?.scrollIntoView?.({ block: 'nearest' });
      }
    } else if (e.key === 'Enter') {
      if (this.abierta() && this.activa() >= 0 && this.opciones()[this.activa()]) {
        e.preventDefault();
        this.elegir(this.opciones()[this.activa()]);
      }
    } else if (e.key === 'Escape') {
      if (this.abierta()) {
        e.preventDefault();
        this.abierta.set(false);
      }
    }
  }

  /** @param p producto elegido de la lista */
  protected elegir(p: Producto): void {
    this.texto.set(this.rotulo(p));
    this.abierta.set(false);
    this.elegido.emit(p);
  }

  /** Quita el producto elegido y deja el campo vacío. */
  protected limpiar(): void {
    if (this.espera) {
      clearTimeout(this.espera);
    }
    this.texto.set('');
    this.opciones.set([]);
    this.activa.set(-1);
    this.elegido.emit(null);
  }

  /** @param e clic en cualquier parte; cierra la lista si fue fuera del buscador */
  @HostListener('document:click', ['$event'])
  protected clicFuera(e: Event): void {
    if (this.abierta() && !this.anfitrion.nativeElement.contains(e.target as Node)) {
      this.abierta.set(false);
    }
  }
}
