import { Component, OnInit, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable, Subject, catchError, debounceTime, expand, filter, forkJoin, map, of, switchMap, take } from 'rxjs';

import { Categoria, LineaPedido, PedidoInterno, Presentacion, Producto, ProveedorElegido, Solicitud, UnidadMedida } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { codigoError, mensajeError } from '../../core/http/api';
import { ComprasService } from '../../core/servicios/compras.service';
import { InventarioService } from '../../core/servicios/inventario.service';
import { PedidosService } from '../../core/servicios/pedidos.service';
import { iso } from '../../core/servicios/reportes.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';

import { Cifra } from '../../core/ui/cifra';
import { EtiquetaCuadranteComponente, EtiquetasCuadrante } from '../../core/ui/etiqueta-cuadrante';
import { conPermiso } from '../../core/sesion/acceso';
/** Producto pedido en la solicitud. */
interface LineaPedida {
  producto: Producto;
  /** Con presentación son presentaciones (cajas); sin ella, la unidad del producto. */
  cantidad: number | null;
  /** Spec 045: presentación elegida; {@code null} = comprar por la unidad del producto. */
  presentacionId: number | null;
  /** Presentaciones activas del producto, para el selector (el servidor decide qué vale). */
  presentaciones: Presentacion[];
}

/**
 * Crear o editar una solicitud de compra (UC-04). Se guarda en borrador; el monto estimado lo calcula el backend
 * con el costo de referencia, y al enviarla valida presupuesto y duplicados.
 */
@Component({
  selector: 'sc-solicitud-form',
  imports: [Cifra, FormsModule, RouterLink, Estado, PesosPipe, NumeroPipe, EtiquetaCuadranteComponente],
  templateUrl: './solicitud-form.html',
  styleUrl: './solicitud-form.scss',
})
export class SolicitudForm implements OnInit {
  private readonly compras = inject(ComprasService);
  private readonly inventario = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  private readonly router = inject(Router);
  private readonly sesion = inject(SesionService);
  private readonly pedidos = inject(PedidosService);
  private readonly etiquetas = inject(EtiquetasCuadrante);
  /** Pide en una sola llamada la etiqueta de cuadrante de los productos de la solicitud (sin KRALJIC_VER no hace nada). */
  private readonly pedirEtiquetas = effect(() => this.etiquetas.cargar(this.lineas().map(l => l.producto.id)));

  /** Id de la solicitud a editar (de la ruta); vacío al crear. */
  readonly id = input<string>();
  /** Spec 038: id del pedido interno desde el que se crea la solicitud (query param {@code ?pedido=}); vacío si no viene de uno. */
  readonly pedido = input<string>();
  /** Pedido interno de origen, cargado al abrir la pantalla. */
  protected readonly desdePedido = signal<PedidoInterno | null>(null);

  protected readonly guardada = signal<Solicitud | null>(null);
  protected readonly motivo = signal('');
  protected readonly fecha = signal(iso(new Date(Date.now() + 7 * 86_400_000)));
  protected readonly lineas = signal<LineaPedida[]>([]);
  protected readonly busqueda = signal('');
  protected readonly resultados = signal<Producto[]>([]);
  protected readonly trabajando = signal(false);
  protected readonly listaAbierta = signal(false);
  protected readonly cargandoLista = signal(false);
  /** La lista no es la coincidencia exacta sino productos parecidos (primera palabra). */
  protected readonly parecidos = signal(false);
  // Alta de un producto nuevo desde la misma pantalla (solo quien administra compras)
  protected readonly creando = signal(false);
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly unidades = signal<UnidadMedida[]>([]);
  protected readonly nuevoCodigo = signal('');
  protected readonly nuevoNombre = signal('');
  protected readonly nuevaCategoria = signal<number | null>(null);
  protected readonly nuevaUnidad = signal<number | null>(null);
  protected readonly nuevoCosto = signal<number | null>(null);
  protected readonly puedeCrear = computed(() => this.sesion.tieneRol(conPermiso(['ADMIN_COMPRAS'], 'PRODUCTO_GESTIONAR')));
  protected readonly sinGuardar = signal(false);
  /** El envío respondió que excede el presupuesto o que está duplicada: se puede reenviar con justificación. */
  protected readonly excede = signal<string | null>(null);
  protected readonly justificacion = signal('');
  protected readonly hoy = iso(new Date());
  /** Spec 033: a quién se le pide y los proveedores elegidos. */
  protected readonly modo = signal<'ABIERTA' | 'ESPECIFICA'>('ABIERTA');
  protected readonly elegidos = signal<number[]>([]);
  protected readonly proveedores = signal<ProveedorElegido[]>([]);
  protected readonly filtroProveedor = signal('');
  protected readonly proveedoresFiltrados = computed(() => {
    const t = this.filtroProveedor().trim().toLowerCase();
    return this.proveedores().filter(p => !t || (p.razonSocial ?? '').toLowerCase().includes(t));
  });
  /** Nombres de los elegidos (del catálogo o de la solicitud guardada). */
  protected readonly nombresElegidos = computed(() => {
    const nombres = new Map<number, string>();
    (this.guardada()?.proveedores ?? []).forEach(p => nombres.set(p.id!, p.razonSocial ?? ''));
    this.proveedores().forEach(p => nombres.set(p.id!, p.razonSocial ?? ''));
    return this.elegidos().map(id => nombres.get(id) ?? `Proveedor ${id}`);
  });
  /** Spec 033 (D21): solo quien tiene el permiso puede enviar con justificación una solicitud con alerta. */
  protected readonly puedeExceptuar = computed(() => this.sesion.tienePermiso('SOLICITUD_EXCEPCION'));
  /** La alerta bloquea: quien no tiene el permiso no puede seguir. */
  /** Quien tiene SOLICITUD_GESTIONAR puede enviar la solicitud a aprobación; sin él solo queda el borrador (spec 038). */
  protected readonly puedeEnviar = computed(() => this.sesion.tienePermiso('SOLICITUD_GESTIONAR'));
  protected readonly bloqueada = computed(() => !!this.excede() && !this.puedeExceptuar());

  protected readonly editable = computed(() => {
    const e = this.guardada()?.estado;
    return !e || e === 'BORRADOR' || e === 'DEVUELTA';
  });
  protected readonly devueltaCon = computed(() =>
    this.guardada()?.estado === 'DEVUELTA'
      ? [...(this.guardada()?.aprobaciones ?? [])].reverse().find(a => a.decision === 'DEVUELTA')?.observaciones ?? null
      : null);

  private readonly buscar$ = new Subject<string>();

  ngOnInit(): void {
    this.buscar$.pipe(debounceTime(200), switchMap(t => this.consultar(t)))
      .subscribe(r => {
        this.resultados.set(r.lista);
        this.parecidos.set(r.parecidos);
        this.cargandoLista.set(false);
      });
    this.compras.proveedoresElegibles().subscribe({ next: l => this.proveedores.set(l), error: () => undefined });
    const id = Number(this.id());
    if (id) {
      this.compras.obtener(id).subscribe({ next: s => this.aplicar(s), error: e => this.avisos.error(e) });
    } else if (Number(this.pedido())) {
      this.cargarPedido(Number(this.pedido()));
    }
  }

  /**
   * Spec 038: trae el pedido (del estado de la navegación si viene de Pedidos internos; si no, de la lista) y prellena
   * producto, cantidad y justificación. La fecha queda vacía para que compras la ponga.
   *
   * @param id pedido interno
   */
  private cargarPedido(id: number): void {
    const enEstado = (history.state as { pedido?: PedidoInterno } | null)?.pedido;
    const origen: Observable<PedidoInterno | undefined> = enEstado?.id === id ? of(enEstado)
      : this.pedidos.listar(false, null, 0).pipe(
        expand(p => ((p.contenido ?? []).some(x => x.id === id) || (p.pagina ?? 0) + 1 >= (p.totalPaginas ?? 0)
          ? of() : this.pedidos.listar(false, null, (p.pagina ?? 0) + 1))),
        map(p => (p.contenido ?? []).find(x => x.id === id)),
        filter((p): p is PedidoInterno => !!p), take(1));
    origen.subscribe({
      next: p => p ? this.prellenar(p) : this.avisos.ok('No se encontró el pedido; crea la solicitud a mano.'),
      error: e => this.avisos.error(e),
    });
  }

  /**
   * @param p pedido interno de origen
   * @returns qué pidió: los productos del catálogo con su cantidad y, aparte, las descripciones libres como referencia
   */
  protected resumenPedido(p: PedidoInterno): string {
    const lineas = p.lineas ?? [];
    const texto = (l: LineaPedido) => {
      const cantidad = l.cantidad != null ? `${l.cantidad} ${l.unidad ?? ''}`.trim() : '';
      return l.producto ? `${cantidad ? cantidad + ' de ' : ''}${l.producto}` : `«${l.descripcion}»${cantidad ? ' (' + cantidad + ')' : ''}`;
    };
    const conProducto = lineas.filter(l => l.productoId).map(texto);
    const libres = lineas.filter(l => !l.productoId).map(texto);
    const partes: string[] = [];
    if (conProducto.length) {
      partes.push(`Pidió ${conProducto.join(', ')}.`);
    }
    if (libres.length) {
      partes.push(`${conProducto.length ? 'También pidió ' : 'Pidió '}${libres.join(', ')}, que no está${libres.length > 1 ? 'n' : ''} en el catálogo: elige el producto equivalente abajo.`);
    }
    return partes.join(' ');
  }

  /** @param p pedido interno de origen; trae todos sus productos del catálogo con su cantidad, en el orden del pedido */
  private prellenar(p: PedidoInterno): void {
    this.desdePedido.set(p);
    this.fecha.set('');
    const nota = p.nota ? `: ${p.nota}` : '';
    this.motivo.set(`Pedido interno ${p.consecutivo} de ${p.solicitante}${nota}`.slice(0, 500));
    const conProducto = (p.lineas ?? []).filter(l => l.productoId);
    if (conProducto.length) {
      forkJoin(conProducto.map(l => this.inventario.producto(l.productoId!))).subscribe({
        next: productos => {
          this.lineas.set(productos.map((pr, i) => ({ producto: pr, cantidad: conProducto[i].cantidad ?? 1, presentacionId: null, presentaciones: [] })));
          productos.forEach(pr => this.traerPresentaciones(pr.id!));
        },
        error: e => this.avisos.error(e),
      });
    }
  }

  /** Busca por código o nombre; sin texto trae los primeros del catálogo. Si nada coincide con varias palabras, prueba con la primera. */
  private consultar(texto: string): Observable<{ lista: Producto[]; parecidos: boolean }> {
    this.cargandoLista.set(true);
    return this.inventario.productos({ texto: texto || null, tamano: 10, agrupadores: false }).pipe(
      switchMap(p => {
        const lista = p.contenido ?? [];
        const primera = texto.split(/\s+/)[0];
        if (!lista.length && primera && primera !== texto) {
          return this.inventario.productos({ texto: primera, tamano: 10, agrupadores: false }).pipe(map(q => ({ lista: q.contenido ?? [], parecidos: true })));
        }
        return of({ lista, parecidos: false });
      }),
      catchError(() => of({ lista: [] as Producto[], parecidos: false })));
  }

  /** @param texto lo que se busca (código o nombre) */
  protected buscar(texto: string): void {
    this.busqueda.set(texto);
    this.listaAbierta.set(true);
    this.cargandoLista.set(true);
    this.buscar$.next(texto.trim());
  }

  /** Al poner el cursor en el campo se abre el catálogo, aunque no se haya escrito nada. */
  protected abrirLista(): void {
    this.listaAbierta.set(true);
    this.cargandoLista.set(true);
    this.buscar$.next(this.busqueda().trim());
  }

  /** Cierra la lista cuando el foco sale del bloque de búsqueda. */
  protected alSalir(e: FocusEvent): void {
    const bloque = e.currentTarget as HTMLElement;
    if (!bloque.contains(e.relatedTarget as Node | null)) {
      this.listaAbierta.set(false);
    }
  }

  /** @param p producto elegido de la búsqueda */
  protected agregar(p: Producto): void {
    if (!this.lineas().some(l => l.producto.id === p.id)) {
      this.lineas.update(l => [...l, { producto: p, cantidad: 1, presentacionId: null, presentaciones: [] }]);
      this.sinGuardar.set(true);
      this.traerPresentaciones(p.id!);
      this.recargarProveedores();
    }
    this.busqueda.set('');
    this.resultados.set([]);
    this.listaAbierta.set(false);
  }

  /** Abre el formulario de producto nuevo (con el texto buscado como nombre) y trae categorías y unidades. */
  protected abrirCrear(): void {
    this.listaAbierta.set(false);
    this.creando.set(true);
    this.nuevoNombre.set(this.busqueda().trim());
    if (!this.categorias().length) {
      this.inventario.categorias().subscribe({ next: l => this.categorias.set(l), error: e => this.avisos.error(e) });
      this.inventario.unidades().subscribe({ next: l => this.unidades.set(l), error: e => this.avisos.error(e) });
    }
  }

  /** Crea el producto en el catálogo y lo deja agregado a la solicitud. */
  protected crearProducto(): void {
    if (!this.nuevoCodigo().trim() || !this.nuevoNombre().trim() || !this.nuevaCategoria() || !this.nuevaUnidad()) {
      this.avisos.ok('Completa código, nombre, categoría y unidad.');
      return;
    }
    this.trabajando.set(true);
    this.inventario.crear({
      codigo: this.nuevoCodigo().trim(), nombre: this.nuevoNombre().trim(), categoriaId: this.nuevaCategoria()!,
      unidadMedidaId: this.nuevaUnidad()!, stockMinimo: 0, costoReferencia: this.nuevoCosto() ?? undefined,
    }).subscribe({
      next: p => {
        this.trabajando.set(false);
        this.creando.set(false);
        this.nuevoCodigo.set('');
        this.nuevoNombre.set('');
        this.nuevoCosto.set(null);
        this.agregar(p);
        this.avisos.ok(`${p.nombre} creado y agregado.`);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param i posición; @param cantidad cantidad pedida */
  protected cambiarCantidad(i: number, cantidad: number | null): void {
    this.lineas.update(l => l.map((x, j) => (j === i ? { ...x, cantidad } : x)));
    this.sinGuardar.set(true);
  }

  /**
   * Spec 045: trae las presentaciones activas del producto para el selector de cada línea.
   *
   * @param productoId producto de la línea
   */
  private traerPresentaciones(productoId: number): void {
    this.inventario.presentaciones(productoId).subscribe({
      next: l => this.lineas.update(ls => ls.map(x => (x.producto.id === productoId ? { ...x, presentaciones: this.conLaElegida(x, l.filter(p => p.activo)) } : x))),
      error: () => undefined,
    });
  }

  /**
   * Si la línea guardada usa una presentación que ya no está activa, se conserva en la lista para no perderla de
   * vista; el servidor responde que está inactiva al guardar.
   *
   * @param linea línea de la solicitud
   * @param activas presentaciones activas del producto
   * @returns las activas, más la elegida si falta
   */
  private conLaElegida(linea: LineaPedida, activas: Presentacion[]): Presentacion[] {
    const elegida = linea.presentacionId;
    if (elegida == null || activas.some(p => p.id === elegida)) {
      return activas;
    }
    const guardada = (this.guardada()?.lineas ?? []).find(g => g.presentacionId === elegida);
    return [...activas, { id: elegida, nombre: guardada?.presentacionNombre ?? 'Presentación inactiva', cantidad: guardada?.presentacionUnidades, activo: false } as Presentacion];
  }

  /**
   * @param i posición de la línea
   * @param id presentación elegida, o {@code null} para la unidad del producto
   */
  protected cambiarPresentacion(i: number, id: number | null): void {
    this.lineas.update(l => l.map((x, j) => (j === i
      ? { ...x, presentacionId: id, cantidad: id != null && x.cantidad != null ? Math.max(1, Math.round(x.cantidad)) : x.cantidad }
      : x)));
    this.sinGuardar.set(true);
  }

  /**
   * Lo que el servidor guardó para la línea ("2 Caja de 100 (200 UND)"); solo se muestra si no hay cambios sin guardar.
   *
   * @param l línea de la pantalla
   * @returns la equivalencia que calculó el servidor, o cadena vacía
   */
  protected equivalencia(l: LineaPedida): string {
    if ((this.editable() && this.sinGuardar()) || l.presentacionId == null) {
      return '';
    }
    const g = (this.guardada()?.lineas ?? []).find(x => x.productoId === l.producto.id && x.presentacionId === l.presentacionId);
    return g?.presentacionNombre ? `${g.cantidadPresentaciones} ${g.presentacionNombre} (${g.cantidad} ${g.unidadCodigo})` : '';
  }

  /** @param modo a quién se le pide (spec 033) */
  protected cambiarModo(modo: 'ABIERTA' | 'ESPECIFICA'): void {
    this.modo.set(modo);
    this.sinGuardar.set(true);
    this.recargarProveedores();
  }

  /**
   * Spec 059: con proveedores específicos pide la lista con los productos de las líneas, para que el servidor diga quién
   * no se puede invitar (sin categoría del producto o en observación). Sin líneas la lista no cambia.
   */
  private recargarProveedores(): void {
    const ids = this.lineas().map(l => l.producto.id).filter((i): i is number => i != null);
    if (this.modo() === 'ESPECIFICA' && ids.length) {
      this.compras.proveedoresElegibles(ids).subscribe({ next: l => this.proveedores.set(l), error: () => undefined });
    }
  }

  /** @param p proveedor de la lista; {@code true} si el servidor dice que no se puede elegir (sin categoría del producto) */
  protected noElegible(p: ProveedorElegido): boolean {
    return p.razonNoInvitable === 'SIN_CATEGORIA';
  }

  /** @param id proveedor que se marca o desmarca */
  protected alternarProveedor(id: number): void {
    this.elegidos.update(l => (l.includes(id) ? l.filter(x => x !== id) : [...l, id]));
    this.sinGuardar.set(true);
  }

  /** @param i posición de la línea a quitar */
  protected quitar(i: number): void {
    this.lineas.update(l => l.filter((_, j) => j !== i));
    this.sinGuardar.set(true);
    this.recargarProveedores();
  }

  /** Guarda el borrador; si {@code luegoEnviar}, lo manda a aprobación. */
  protected guardar(luegoEnviar = false): void {
    if (!this.motivo().trim() || !this.fecha() || !this.lineas().length || this.lineas().some(l => !l.cantidad || l.cantidad <= 0)) {
      this.avisos.ok('Completa la justificación, la fecha y al menos un producto con cantidad mayor que cero.');
      return;
    }
    if (this.modo() === 'ESPECIFICA' && !this.elegidos().length) {
      this.avisos.ok('Elige al menos un proveedor o deja la solicitud abierta a todos.');
      return;
    }
    const datos = {
      motivo: this.motivo().trim(),
      fechaRequerida: this.fecha(),
      lineas: this.lineas().map(l => ({
        productoId: l.producto.id!, unidadMedidaId: l.producto.unidadMedida!.id!, cantidad: l.cantidad!,
        ...(l.presentacionId != null ? { presentacionId: l.presentacionId } : {}),
      })),
      modoProveedor: this.modo(),
      proveedorIds: this.modo() === 'ESPECIFICA' ? this.elegidos() : [],
    };
    const id = this.guardada()?.id;
    this.trabajando.set(true);
    const pedido = this.desdePedido();
    if (pedido?.id && !id) {
      this.pedidos.crearSolicitud(pedido.id, datos).subscribe({
        next: s => {
          if (luegoEnviar) {
            this.aplicar(s);
            this.sinGuardar.set(false);
            this.enviar();
            return;
          }
          this.trabajando.set(false);
          this.sinGuardar.set(false);
          this.avisos.ok(`${s.consecutivo} creada en borrador desde el pedido ${pedido.consecutivo}.`);
          void this.router.navigate(['/app/pedidos']);
        },
        error: e => {
          this.trabajando.set(false);
          this.avisos.error(e);
        },
      });
      return;
    }
    (id ? this.compras.actualizar(id, datos) : this.compras.crear(datos)).subscribe({
      next: s => {
        this.aplicar(s);
        this.sinGuardar.set(false);
        if (luegoEnviar) {
          this.enviar();
        } else {
          this.trabajando.set(false);
          this.avisos.ok(`${s.consecutivo} guardada como borrador.`);
          if (!id) {
            void this.router.navigate(['/app/solicitudes', s.id, 'editar'], { replaceUrl: true });
          }
        }
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Envía a aprobación; con justificación, como excepción al presupuesto. */
  protected enviar(): void {
    const s = this.guardada();
    if (!s?.id) {
      return;
    }
    if (this.bloqueada()) {
      return;
    }
    if (this.excede() && !this.justificacion().trim()) {
      this.avisos.ok('Escribe por qué se necesita aunque exceda el presupuesto.');
      return;
    }
    this.trabajando.set(true);
    this.compras.enviar(s.id, this.excede() ? this.justificacion().trim() : undefined).subscribe({
      next: r => {
        this.trabajando.set(false);
        this.avisos.ok(`${r.consecutivo} enviada a aprobación.`);
        void this.router.navigate(['/app/solicitudes'], { queryParams: { texto: r.consecutivo } });
      },
      error: e => {
        this.trabajando.set(false);
        const codigo = codigoError(e);
        if (codigo === 'PRESUPUESTO_EXCEDIDO' || codigo === 'SOLICITUD_DUPLICADA') {
          // Spec 033: el backend explica el motivo y qué hacer. Solo quien tiene el permiso la envía con justificación.
          this.excede.set(mensajeError(e));
          return;
        }
        this.avisos.error(e);
      },
    });
  }

  private aplicar(s: Solicitud): void {
    this.guardada.set(s);
    this.motivo.set(s.motivo ?? '');
    this.modo.set(s.modoProveedor ?? 'ABIERTA');
    this.elegidos.set((s.proveedores ?? []).map(p => p.id!));
    if (s.fechaRequerida) {
      this.fecha.set(s.fechaRequerida);
    }
    // Las líneas guardadas traen código, nombre y costo; se completan como producto para editarlas.
    this.lineas.set((s.lineas ?? []).map(l => ({
      producto: {
        id: l.productoId, codigo: l.productoCodigo, nombre: l.productoNombre, costoReferencia: l.costoReferencia,
        unidadMedida: { id: l.unidadMedidaId, codigo: l.unidadCodigo },
      },
      // con presentación se edita en presentaciones (cajas): el servidor manda cuántas son
      cantidad: l.presentacionId != null ? (l.cantidadPresentaciones ?? null) : (l.cantidad ?? null),
      presentacionId: l.presentacionId ?? null,
      presentaciones: [],
    })));
    (s.lineas ?? []).forEach(l => this.traerPresentaciones(l.productoId!));
    this.recargarProveedores();
  }
}
