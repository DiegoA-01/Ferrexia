import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { EstadoPedidoInterno, LineaPedido, Pagina, PedidoInterno, Producto } from '../../core/api/modelos';
import { FechaPipe, NumeroPipe } from '../../core/formato/formato';
import { InventarioService } from '../../core/servicios/inventario.service';
import { LineaPedidoNueva, PedidosService } from '../../core/servicios/pedidos.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { BuscadorProductoComponent } from '../../core/ui/buscador-producto.component';
import { SelectorSede } from '../../core/ui/selector-sede';

import { Cifra } from '../../core/ui/cifra';
/** Máximo de líneas de un pedido (spec 039). */
const MAXIMO_LINEAS = 20;
let secuenciaLinea = 0;

/** Línea del formulario: un producto del catálogo o una descripción libre, con su cantidad. */
interface LineaForm {
  uid: number;
  producto: Producto | null;
  descripcion: string;
  cantidad: number | null;
  /** {@code true} si se describe algo que no está en el catálogo. */
  libre: boolean;
  /** Cambia para volver a crear el buscador y vaciarlo. */
  clave: number;
}

/** @returns una línea vacía */
const nuevaLinea = (): LineaForm => ({ uid: ++secuenciaLinea, producto: null, descripcion: '', cantidad: null, libre: false, clave: 0 });

/** Texto y color de cada estado. */
const ESTADOS: Record<EstadoPedidoInterno, { texto: string; tono: string }> = {
  PENDIENTE: { texto: 'Pendiente', tono: 'ambar' },
  EN_GESTION: { texto: 'En gestión', tono: 'naranja' },
  ATENDIDO: { texto: 'Atendido', tono: 'verde' },
  DESCARTADO: { texto: 'Descartado', tono: 'gris' },
};

/** Respuesta de compras en edición. */
interface Respuesta {
  id: number;
  estado: EstadoPedidoInterno;
  texto: string;
}

/**
 * Pedidos internos ("Necesito este producto"): cualquier persona de la empresa avisa a compras de algo que hace falta;
 * compras lo toma, lo atiende o lo descarta con una respuesta. Los proveedores nunca ven estos pedidos.
 */
@Component({
  selector: 'sc-pedidos',
  imports: [BuscadorProductoComponent, Cifra, FormsModule, RouterLink, FechaPipe, NumeroPipe, SelectorSede],
  templateUrl: './pedidos.html',
  styleUrl: './pedidos.scss',
})
export class PedidosInternos implements OnInit {
  private readonly pedidos = inject(PedidosService);
  private readonly inventario = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  /** Producto con el que se abre el formulario (query param {@code ?productoId=}). */
  readonly productoInicial = input<string>('', { alias: 'productoId' });

  protected readonly lineas = signal<LineaForm[]>([nuevaLinea()]);
  protected readonly maximoLineas = MAXIMO_LINEAS;
  protected readonly sede = signal<number | null>(null);
  protected readonly nota = signal('');
  protected readonly enviando = signal(false);

  protected readonly pagina = signal<Pagina<PedidoInterno> | null>(null);
  protected readonly vista = signal<'mios' | 'todos'>('mios');
  protected readonly filtro = signal<EstadoPedidoInterno | null>(null);
  protected readonly respuesta = signal<Respuesta | null>(null);
  protected readonly estados = Object.keys(ESTADOS) as EstadoPedidoInterno[];

  /** Quien tiene el permiso de ver todos los pedidos (compras, auditoría, el Dueño). */
  protected readonly veTodo = computed(() => this.sesion.tienePermiso('PEDIDO_INTERNO_VER_TODOS'));
  /** Responde quien tiene el permiso de gestionar pedidos internos (compras y el Dueño). */
  protected readonly responde = computed(() => this.sesion.tienePermiso('PEDIDO_INTERNO_GESTIONAR') && !this.sesion.soloLectura());

  ngOnInit(): void {
    if (this.veTodo()) {
      this.vista.set('todos');
    }
    const id = Number(this.productoInicial());
    if (id) {
      this.inventario.producto(id).subscribe({ next: p => this.cambiarLinea(this.lineas()[0].uid, { producto: p, clave: 1 }), error: () => undefined });
    }
    this.cargar();
  }

  protected cargar(): void {
    this.pedidos.listar(this.vista() === 'mios', this.filtro()).subscribe({
      next: p => this.pagina.set(p),
      error: e => this.avisos.error(e),
    });
  }

  /** @param v qué pedidos ver */
  protected cambiarVista(v: 'mios' | 'todos'): void {
    this.vista.set(v);
    this.cargar();
  }

  /** Suma una línea al formulario (hasta {@link MAXIMO_LINEAS}). */
  protected agregarLinea(): void {
    if (this.lineas().length >= MAXIMO_LINEAS) {
      this.avisos.ok(`Un pedido lleva máximo ${MAXIMO_LINEAS} productos.`);
      return;
    }
    this.lineas.update(l => [...l, nuevaLinea()]);
  }

  /** @param uid línea que se quita; siempre queda al menos una */
  protected quitarLinea(uid: number): void {
    this.lineas.update(l => (l.length > 1 ? l.filter(x => x.uid !== uid) : [nuevaLinea()]));
  }

  /**
   * @param linea   línea del formulario
   * @param producto producto elegido en el buscador, o {@code null} al limpiarlo; no se admite el mismo producto dos veces
   */
  protected elegirProducto(linea: LineaForm, producto: Producto | null): void {
    if (producto && this.lineas().some(l => l.uid !== linea.uid && l.producto?.id === producto.id)) {
      this.avisos.ok(`${producto.codigo} ya está en el pedido; cambia su cantidad en esa línea.`);
      this.cambiarLinea(linea.uid, { producto: null, clave: linea.clave + 1 });
      return;
    }
    this.cambiarLinea(linea.uid, { producto });
  }

  /** @param uid línea; @param cambio campos que cambian */
  protected cambiarLinea(uid: number, cambio: Partial<LineaForm>): void {
    this.lineas.update(l => l.map(x => (x.uid === uid ? { ...x, ...cambio } : x)));
  }

  /** @param linea línea; alterna entre elegir del catálogo y describir algo que no está */
  protected alternarLibre(linea: LineaForm): void {
    this.cambiarLinea(linea.uid, { libre: !linea.libre, producto: null, descripcion: '', clave: linea.clave + 1 });
  }

  /**
   * Resumen de lo pedido para la tabla: las primeras 3 líneas y cuántas más hay.
   *
   * @param p pedido
   * @returns primeras líneas y el número de las que faltan
   */
  protected resumen(p: PedidoInterno): { primeras: LineaPedido[]; mas: number } {
    const lineas = p.lineas ?? [];
    return { primeras: lineas.slice(0, 3), mas: Math.max(0, lineas.length - 3) };
  }

  protected pedir(): void {
    const lineas: LineaPedidoNueva[] = [];
    for (const l of this.lineas()) {
      const productoId = l.producto?.id ?? null;
      const descripcion = l.descripcion.trim();
      if (!productoId && !descripcion) {
        this.avisos.ok('Cada línea necesita un producto de la lista o una descripción de lo que hace falta.');
        return;
      }
      if (l.cantidad !== null && !(l.cantidad > 0)) {
        this.avisos.ok('La cantidad debe ser mayor que cero, o déjala vacía.');
        return;
      }
      lineas.push({ productoId, descripcion: productoId ? null : descripcion, cantidad: l.cantidad });
    }
    this.enviando.set(true);
    this.pedidos.crear({ lineas, sedeId: this.sede(), nota: this.nota().trim() || null }).subscribe({
      next: p => {
        this.enviando.set(false);
        this.avisos.ok(`${p.consecutivo} enviado a compras. Te avisaremos cuando lo respondan.`);
        this.lineas.set([nuevaLinea()]);
        this.nota.set('');
        this.cargar();
      },
      error: e => {
        this.enviando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param p pedido; @param estado respuesta que se va a dar */
  protected responder(p: PedidoInterno, estado: EstadoPedidoInterno): void {
    if (estado === 'EN_GESTION') {
      this.guardarRespuesta({ id: p.id!, estado, texto: '' });
      return;
    }
    this.respuesta.set({ id: p.id!, estado, texto: '' });
  }

  /** @param r respuesta a enviar */
  protected guardarRespuesta(r: Respuesta): void {
    if (r.estado === 'DESCARTADO' && !r.texto.trim()) {
      this.avisos.ok('Explica por qué no se hará el pedido.');
      return;
    }
    this.pedidos.gestionar(r.id, r.estado, r.texto.trim() || null).subscribe({
      next: p => {
        this.respuesta.set(null);
        this.avisos.ok(`${p.consecutivo}: ${this.etiqueta(p.estado).toLowerCase()}.`);
        this.cargar();
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param texto respuesta escrita */
  protected escribirRespuesta(texto: string): void {
    this.respuesta.update(r => (r ? { ...r, texto } : r));
  }

  /** @param e estado; texto */
  protected etiqueta(e: EstadoPedidoInterno | undefined): string {
    return e ? ESTADOS[e].texto : '—';
  }

  /** @param e estado; color */
  protected tono(e: EstadoPedidoInterno | undefined): string {
    return e ? ESTADOS[e].tono : 'gris';
  }

  /** @param e estado; {@code true} si ya no se puede responder */
  protected cerrado(e: EstadoPedidoInterno | undefined): boolean {
    return e === 'ATENDIDO' || e === 'DESCARTADO';
  }
}
