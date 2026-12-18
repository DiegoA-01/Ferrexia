import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Bodega, DestinoTraslado, Pagina, TrasladoDetalle, TrasladoResumen } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { FechaPipe, NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { mensajeError } from '../../core/http/api';
import { InventarioService } from '../../core/servicios/inventario.service';
import { TrasladosGrupoService } from '../../core/servicios/traslados-grupo.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { BuscadorProducto } from '../../core/ui/buscador-producto';
import { Cifra } from '../../core/ui/cifra';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/** Línea del envío que se está armando: el producto es de la empresa que envía. */
interface LineaEnvio {
  productoId: number;
  codigo: string;
  nombre: string;
  cantidad: number;
}

/**
 * Inventario › Traslados entre empresas (spec 035): lo enviado y lo recibido por la empresa, "Nuevo traslado" con los
 * productos que salen (la empresa destino los empareja por código), "Recibir" con la cantidad que llegó de cada línea y
 * "Anular" mientras esté en tránsito. El stock y el costo los mueve el backend; aquí nunca se calculan.
 */
@Component({
  selector: 'sc-traslados-grupo',
  imports: [Cifra, VentanaVidrio, FormsModule, RouterLink, Estado, FechaPipe, NumeroPipe, PesosPipe],
  template: `
    <div class="pagina">
      <div>
        <p class="migas"><a routerLink="/app/inicio">Inicio</a> / <a routerLink="/app/inventario">Inventario</a> / Traslados entre empresas</p>
        <div class="encabezado">
          <div><h1>Traslados entre empresas</h1>
            <p>Mercancía que sale hacia otra empresa de tu grupo y la que te llega. El stock baja al enviar y sube cuando la empresa destino la recibe.</p></div>
          <div class="acciones">
            @if (puedeEnviar()) {
              <button type="button" class="boton primario" (click)="abrirNuevo()"><span class="material-symbols-outlined">add</span> Nuevo traslado</button>
            }
          </div>
        </div>
      </div>

      @if (nuevo()) {
        <sc-ventana-vidrio [abierta]="true" idTitulo="t-traslado-form" titulo="Nuevo traslado"
          [bloquearCierre]="true" [bloquearEscape]="trabajando()" (cerrar)="cerrarNuevo()">
          <span subtitulo>Envía productos de una de tus bodegas a otra empresa del grupo.</span>
          @if (errorEnvio()) { <div class="aviso ambar" role="alert"><span class="material-symbols-outlined">warning</span><div>{{ errorEnvio() }}</div></div> }
          <form id="form-traslado" class="formulario form-traslado" (ngSubmit)="enviar()">
            <section class="seccion-vidrio">
              <h3>Origen y destino</h3>
              <div class="rejilla-form">
                <div class="campo"><label for="destino">Empresa destino</label>
                  <select id="destino" name="destino" class="entrada" [ngModel]="destinoId()" (ngModelChange)="destinoId.set($event)">
                    <option [ngValue]="null" disabled>Elige</option>
                    @for (d of destinos(); track d.id) { <option [ngValue]="d.id">{{ d.nombre }}</option> }
                  </select></div>
                <div class="campo"><label for="borigen">Bodega de origen</label>
                  <select id="borigen" name="borigen" class="entrada" [ngModel]="bodegaOrigen()" (ngModelChange)="bodegaOrigen.set($event)">
                    <option [ngValue]="null" disabled>Elige</option>
                    @for (b of bodegas(); track b.id) { <option [ngValue]="b.id">{{ b.nombre }}</option> }
                  </select></div>
                <div class="campo ancho"><label for="nota">Nota (opcional)</label>
                  <input id="nota" name="nota" class="entrada" maxlength="300" [ngModel]="nota()" (ngModelChange)="nota.set($event)"></div>
              </div>
            </section>

            <section class="seccion-vidrio">
              <h3>Productos que salen</h3>
              <div class="productos">
                <div class="agregar-linea">
                  <div class="campo"><label for="prod">Producto</label>
                    <input id="prod" name="prod" class="entrada" list="productos-traslado" autocomplete="off" placeholder="Escribe código o nombre"
                           [ngModel]="buscador.texto()" (ngModelChange)="buscador.escribir($event)">
                    <datalist id="productos-traslado">
                      @for (p of buscador.opciones(); track p.id) { <option [value]="buscador.etiqueta(p)"></option> }
                    </datalist></div>
                  <div class="campo"><label for="cant">Cantidad</label>
                    <input scCifra [decimales]="4" id="cant" name="cant" class="entrada num" [ngModel]="cantidad()" (ngModelChange)="cantidad.set($event)"></div>
                  <button type="button" class="boton" (click)="agregarLinea()"><span class="material-symbols-outlined">add</span> Agregar a la lista</button>
                </div>

                @for (l of lineas(); track l.productoId; let i = $index) {
                  <div class="linea">
                    <span class="numero" aria-hidden="true">{{ i + 1 }}</span>
                    <span class="producto-linea"><strong>{{ l.codigo }}</strong> <span class="texto-2">{{ l.nombre }}</span></span>
                    <span class="num">{{ l.cantidad | numero }}</span>
                    <button type="button" class="boton chico" [attr.aria-label]="'Quitar ' + l.codigo" (click)="quitarLinea(l.productoId)">Quitar</button>
                  </div>
                } @empty {
                  <p class="texto-chico texto-2 vacio-lista">Todavía no hay productos en la lista.</p>
                }
              </div>
            </section>
          </form>
          <button pie type="button" class="boton" [disabled]="trabajando()" (click)="cerrarNuevo()">Cancelar</button>
          <button pie type="submit" form="form-traslado" class="boton primario" [disabled]="trabajando()">{{ trabajando() ? 'Enviando…' : 'Enviar traslado' }}</button>
        </sc-ventana-vidrio>
      }

      @if (detalle(); as d) {
        <sc-ventana-vidrio [abierta]="true" idTitulo="t-traslado-detalle" [titulo]="'Traslado ' + (d.resumen?.consecutivo ?? '')"
          [bloquearEscape]="trabajando()" (cerrar)="cerrarDetalle()">
          <sc-estado etiqueta [valor]="d.resumen?.estado" />
          <span subtitulo>Enviado el {{ d.resumen?.enviadoEn | fecha: 'hora' }}</span>

          <div franja class="franja-datos">
            <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">outbox</span><span class="etq">Empresa origen</span><strong>{{ d.resumen?.empresaOrigenNombre }}</strong></div>
            <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">move_to_inbox</span><span class="etq">Empresa destino</span><strong>{{ d.resumen?.empresaDestinoNombre }}</strong></div>
            <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event</span><span class="etq">Enviado</span><strong>{{ d.resumen?.enviadoEn | fecha: 'hora' }}</strong></div>
            @if (d.resumen?.recibidoEn) {
              <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event_available</span><span class="etq">Recibido</span><strong>{{ d.resumen?.recibidoEn | fecha: 'hora' }}</strong></div>
            }
            @if (d.resumen?.anuladoEn) {
              <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event_busy</span><span class="etq">Anulado</span><strong>{{ d.resumen?.anuladoEn | fecha: 'hora' }}</strong></div>
            }
          </div>

          @if (d.resumen?.nota) { <section class="seccion-vidrio"><h3>Nota</h3><p class="nota-vidrio">{{ d.resumen?.nota }}</p></section> }
          @if (d.notaRecepcion) { <section class="seccion-vidrio"><h3>Nota de la recepción</h3><p class="nota-vidrio">{{ d.notaRecepcion }}</p></section> }
          @if (d.motivoAnulacion) { <section class="seccion-vidrio"><h3>Motivo de la anulación</h3><p class="nota-vidrio">{{ d.motivoAnulacion }}</p></section> }

          <section class="seccion-vidrio">
            <h3>Productos</h3>
            <div class="tabla-contenedor tabla-vidrio">
              <table class="tabla">
                <thead><tr><th>Producto</th><th class="num">Enviado</th><th class="num">Recibido</th><th class="num">Faltante</th><th class="num">Costo unitario</th></tr></thead>
                <tbody>
                  @for (l of d.lineas ?? []; track l.id) {
                    <tr><td><strong>{{ l.codigo }}</strong> <span class="texto-2">{{ l.nombre }}</span></td>
                      <td class="num">{{ l.cantidad | numero }}</td>
                      <td class="num">@if (puedeRecibirEste()) {
                          <input scCifra [decimales]="4" class="entrada num corta" [attr.aria-label]="'Recibido de ' + l.codigo"
                                 [ngModel]="recibidas()[l.id!]" (ngModelChange)="fijarRecibida(l.id!, $event)" [name]="'rec' + l.id">
                        } @else { {{ l.cantidadRecibida == null ? '—' : (l.cantidadRecibida | numero) }} }</td>
                      <td class="num">{{ l.faltante == null ? '—' : (l.faltante | numero) }}</td>
                      <td class="num">{{ l.costoUnitario | pesos }}</td></tr>
                  }
                </tbody>
              </table>
            </div>
          </section>

          @if (puedeRecibirEste()) {
            <section class="seccion-vidrio">
              <h3>Recepción</h3>
              <div class="rejilla-form">
                <div class="campo"><label for="bdest">Bodega a la que entra</label>
                  <select id="bdest" class="entrada" [ngModel]="bodegaDestino()" (ngModelChange)="bodegaDestino.set($event)">
                    <option [ngValue]="null" disabled>Elige</option>
                    @for (b of bodegas(); track b.id) { <option [ngValue]="b.id">{{ b.nombre }}</option> }
                  </select></div>
                <div class="campo"><label for="notarec">Nota (opcional)</label>
                  <input id="notarec" class="entrada" maxlength="300" [ngModel]="notaRecepcion()" (ngModelChange)="notaRecepcion.set($event)"></div>
                <p class="texto-chico texto-2 ancho sin-margen">Lo que no llegue queda como faltante del traslado.</p>
              </div>
            </section>
          }
          @if (puedeAnularEste()) {
            <section class="seccion-vidrio">
              <h3>Anulación</h3>
              <div class="rejilla-form">
                <div class="campo ancho"><label for="motivo">Motivo de la anulación</label>
                  <input id="motivo" class="entrada" maxlength="300" [ngModel]="motivo()" (ngModelChange)="motivo.set($event)"></div>
                <p class="texto-chico texto-2 ancho sin-margen">Al anular, el stock vuelve a tu bodega.</p>
              </div>
            </section>
          }
          @if (errorAccion()) { <div class="aviso rojo" role="alert">{{ errorAccion() }}</div> }

          @if (puedeAnularEste()) {
            <button pie type="button" class="boton peligro" [disabled]="trabajando()" (click)="anular()">Anular traslado</button>
          }
          <button pie type="button" class="boton" [disabled]="trabajando()" (click)="cerrarDetalle()">Cerrar</button>
          @if (puedeRecibirEste()) {
            <button pie type="button" class="boton primario" [disabled]="trabajando()" (click)="recibir()">Recibir</button>
          }
        </sc-ventana-vidrio>
      }

      <section class="tarjeta">
        <h2>Enviados y recibidos</h2>
        <div class="tabla-contenedor">
          <table class="tabla">
            <thead><tr><th>Traslado</th><th>Tipo</th><th>Con</th><th>Estado</th><th class="num">Líneas</th><th>Enviado</th><th></th></tr></thead>
            <tbody>
              @for (t of pagina()?.contenido ?? []; track t.id) {
                <tr>
                  <td><strong>{{ t.consecutivo }}</strong></td>
                  <td>{{ t.sentido === 'ENVIADO' ? 'Enviado' : 'Recibido' }}</td>
                  <td>{{ t.sentido === 'ENVIADO' ? t.empresaDestinoNombre : t.empresaOrigenNombre }}</td>
                  <td><sc-estado [valor]="t.estado" /></td>
                  <td class="num">{{ t.lineas | numero }}</td>
                  <td class="nowrap">{{ t.enviadoEn | fecha: 'hora' }}</td>
                  <td><button type="button" class="boton chico" (click)="abrir(t)">Ver</button></td>
                </tr>
              } @empty {
                <tr><td colspan="7" class="vacio">{{ pagina() ? 'Todavía no hay traslados.' : 'Cargando…' }}</td></tr>
              }
            </tbody>
          </table>
        </div>
        @if (pagina(); as p) {
          @if ((p.totalPaginas ?? 0) > 1) {
            <div class="fila paginacion">
              <button type="button" class="boton chico" [disabled]="numeroPagina() === 0" (click)="cargar(numeroPagina() - 1)">Anterior</button>
              <span class="texto-chico texto-2">Página {{ numeroPagina() + 1 }} de {{ p.totalPaginas }}</span>
              <button type="button" class="boton chico" [disabled]="numeroPagina() + 1 >= (p.totalPaginas ?? 0)" (click)="cargar(numeroPagina() + 1)">Siguiente</button>
            </div>
          }
        }
      </section>
    </div>
  `,
  styles: `
    .campo.ancho, .ancho { grid-column: 1 / -1; }
    .espacio { flex: 1; }
    .titulo h2 { margin: 0; }
    .margen { margin-top: 14px; }
    .corta { width: 110px; }
    .nowrap { white-space: nowrap; }
    .paginacion { justify-content: center; margin-top: 14px; }
    .sin-margen { margin: 0; }
    .form-traslado { min-width: min(640px, 100%); }
    .productos { display: flex; flex-direction: column; gap: 10px; padding: 14px; border-radius: 18px;
      background: rgba(255, 255, 255, .45); border: 1px solid rgba(255, 255, 255, .75); box-shadow: inset 0 1px 0 rgba(255, 255, 255, .9); }
    .etiqueta-seccion { font-weight: 600; }
    .agregar-linea { display: grid; grid-template-columns: minmax(180px, 2fr) minmax(100px, 1fr) auto; gap: 10px; align-items: end; }
    .linea { display: grid; grid-template-columns: auto 1fr auto auto; gap: 12px; align-items: center; padding: 10px 12px; border-radius: 14px;
      background: rgba(255, 255, 255, .7); border: 1px solid rgba(255, 255, 255, .85); box-shadow: 0 1px 3px rgba(15, 23, 42, .06); }
    .numero { display: grid; place-items: center; width: 26px; height: 26px; border-radius: 50%;
      font-size: 12px; font-weight: 700; color: var(--sc-primario); background: var(--sc-primario-suave); }
    .vacio-lista { margin: 0; text-align: center; }
    @media (max-width: 720px) { .agregar-linea { grid-template-columns: 1fr; } }
  `,
})
export class TrasladosGrupo implements OnInit {
  private readonly servicio = inject(TrasladosGrupoService);
  private readonly inventario = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  protected readonly pagina = signal<Pagina<TrasladoResumen> | null>(null);
  protected readonly numeroPagina = signal(0);
  protected readonly bodegas = signal<Bodega[]>([]);
  protected readonly destinos = signal<DestinoTraslado[]>([]);
  protected readonly trabajando = signal(false);

  // Nuevo traslado
  protected readonly nuevo = signal(false);
  protected readonly buscador = new BuscadorProducto(this.inventario);
  protected readonly destinoId = signal<number | null>(null);
  protected readonly bodegaOrigen = signal<number | null>(null);
  protected readonly nota = signal('');
  protected readonly cantidad = signal<number | null>(null);
  protected readonly lineas = signal<LineaEnvio[]>([]);
  /** Error del envío (p. ej. {@code PRODUCTOS_SIN_PAREJA} con la lista de códigos), visible hasta el siguiente intento. */
  protected readonly errorEnvio = signal<string | null>(null);

  // Detalle, recepción y anulación
  protected readonly detalle = signal<TrasladoDetalle | null>(null);
  protected readonly recibidas = signal<Record<number, number | null>>({});
  protected readonly bodegaDestino = signal<number | null>(null);
  protected readonly notaRecepcion = signal('');
  protected readonly motivo = signal('');
  protected readonly errorAccion = signal<string | null>(null);

  protected readonly puedeEnviar = computed(() => this.sesion.tienePermiso('TRASLADO_GRUPO_ENVIAR') && !this.sesion.soloLectura());
  protected readonly puedeRecibir = computed(() => this.sesion.tienePermiso('TRASLADO_GRUPO_RECIBIR') && !this.sesion.soloLectura());
  /** Solo la empresa destino recibe, y solo mientras el traslado está en tránsito. */
  protected readonly puedeRecibirEste = computed(() => {
    const r = this.detalle()?.resumen;
    return this.puedeRecibir() && r?.sentido === 'RECIBIDO' && r.estado === 'EN_TRANSITO';
  });
  /** Solo la empresa origen anula, y solo mientras el traslado está en tránsito. */
  protected readonly puedeAnularEste = computed(() => {
    const r = this.detalle()?.resumen;
    return this.puedeEnviar() && r?.sentido === 'ENVIADO' && r.estado === 'EN_TRANSITO';
  });

  ngOnInit(): void {
    this.cargar(0);
    this.inventario.bodegas().subscribe({ next: l => this.bodegas.set(l), error: () => undefined });
  }

  /** @param p número de página desde 0 */
  protected cargar(p: number): void {
    this.numeroPagina.set(p);
    this.servicio.listar(p).subscribe({
      next: r => this.pagina.set(r),
      error: e => {
        this.pagina.set({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
        this.avisos.error(e);
      },
    });
  }

  /** Abre el formulario del envío y trae las empresas destino. */
  protected abrirNuevo(): void {
    this.nuevo.set(true);
    this.errorEnvio.set(null);
    this.destinoId.set(null);
    this.bodegaOrigen.set(null);
    this.nota.set('');
    this.cantidad.set(null);
    this.lineas.set([]);
    this.buscador.limpiar();
    this.servicio.destinos().subscribe({ next: l => this.destinos.set(l), error: e => this.avisos.error(e) });
  }

  /** Suma el producto y la cantidad escritos a la lista (si el producto ya está, reemplaza su cantidad). */
  protected agregarLinea(): void {
    const p = this.buscador.producto();
    const c = this.cantidad();
    if (!p?.id) {
      this.avisos.ok('Elige un producto de la lista.');
      return;
    }
    if (!c || c <= 0) {
      this.avisos.ok('Escribe una cantidad mayor que cero.');
      return;
    }
    const linea: LineaEnvio = { productoId: p.id, codigo: p.codigo ?? '', nombre: p.nombre ?? '', cantidad: c };
    this.lineas.update(l => [...l.filter(x => x.productoId !== p.id), linea]);
    this.buscador.limpiar();
    this.cantidad.set(null);
  }

  /** @param id producto que sale de la lista */
  protected quitarLinea(id: number): void {
    this.lineas.update(l => l.filter(x => x.productoId !== id));
  }

  /** Envía el traslado. Un 409 (sin pareja, sin stock) se muestra completo para poder corregirlo. */
  protected enviar(): void {
    this.errorEnvio.set(null);
    if (!this.destinoId() || !this.bodegaOrigen()) {
      this.errorEnvio.set('Elige la empresa destino y la bodega de origen.');
      return;
    }
    if (!this.lineas().length) {
      this.errorEnvio.set('Agrega al menos un producto.');
      return;
    }
    this.trabajando.set(true);
    this.servicio.enviar({
      empresaDestinoId: this.destinoId()!,
      bodegaOrigenId: this.bodegaOrigen()!,
      lineas: this.lineas().map(l => ({ productoId: l.productoId, cantidad: l.cantidad })),
      nota: this.nota().trim() || undefined,
    }).subscribe({
      next: d => {
        this.trabajando.set(false);
        this.nuevo.set(false);
        this.avisos.ok(`Traslado ${d.resumen?.consecutivo} enviado.`);
        this.cargar(0);
        this.mostrar(d);
      },
      error: e => {
        this.trabajando.set(false);
        this.errorEnvio.set(mensajeError(e));
      },
    });
  }

  /** @param t traslado de la lista que se abre */
  protected abrir(t: TrasladoResumen): void {
    this.servicio.obtener(t.id!).subscribe({ next: d => this.mostrar(d), error: e => this.avisos.error(e) });
  }

  /** Cierra la ventana del detalle (no se cierra mientras se guarda una acción). */
  protected cerrarDetalle(): void {
    if (!this.trabajando()) {
      this.detalle.set(null);
    }
  }

  /** Cierra la ventana del nuevo traslado sin enviar (no se cierra mientras se envía). */
  protected cerrarNuevo(): void {
    if (!this.trabajando()) {
      this.nuevo.set(false);
    }
  }

  /** @param id línea; @param valor cantidad que llegó */
  protected fijarRecibida(id: number, valor: number | null): void {
    this.recibidas.update(m => ({ ...m, [id]: valor }));
  }

  /** Recibe el traslado con lo escrito por línea (por defecto, todo lo enviado). */
  protected recibir(): void {
    const d = this.detalle();
    if (!d) {
      return;
    }
    if (!this.bodegaDestino()) {
      this.errorAccion.set('Elige la bodega a la que entra la mercancía.');
      return;
    }
    const lineas = (d.lineas ?? []).map(l => ({ lineaId: l.id!, cantidadRecibida: this.recibidas()[l.id!] ?? 0 }));
    this.accion(this.servicio.recibir(d.resumen!.id!, { bodegaDestinoId: this.bodegaDestino()!, lineas, nota: this.notaRecepcion().trim() || undefined }),
      'Traslado recibido.');
  }

  /** Anula el traslado en tránsito; el motivo es obligatorio. */
  protected anular(): void {
    const d = this.detalle();
    if (!d) {
      return;
    }
    if (!this.motivo().trim()) {
      this.errorAccion.set('Escribe el motivo de la anulación.');
      return;
    }
    this.accion(this.servicio.anular(d.resumen!.id!, this.motivo().trim()), 'Traslado anulado.');
  }

  private accion(llamada: ReturnType<TrasladosGrupoService['recibir']>, ok: string): void {
    this.trabajando.set(true);
    this.errorAccion.set(null);
    llamada.subscribe({
      next: d => {
        this.trabajando.set(false);
        this.avisos.ok(ok);
        this.mostrar(d);
        this.cargar(this.numeroPagina());
      },
      error: e => {
        this.trabajando.set(false);
        this.errorAccion.set(mensajeError(e));
      },
    });
  }

  /** Deja el detalle a la vista y prepara los campos de recepción con lo enviado como valor por defecto. */
  private mostrar(d: TrasladoDetalle): void {
    this.errorAccion.set(null);
    this.motivo.set('');
    this.notaRecepcion.set('');
    this.bodegaDestino.set(null);
    this.recibidas.set(Object.fromEntries((d.lineas ?? []).map(l => [l.id!, l.cantidad ?? 0])));
    this.detalle.set(d);
  }
}
