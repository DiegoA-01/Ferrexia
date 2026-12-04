import { Component, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, debounceTime } from 'rxjs';

import {
  Categoria, InventarioItem, InventarioResumen, Producto, Proveedor, SugerenciaReorden, TarifaImpuesto, UnidadMedida,
} from '../../core/api/modelos';
import { FechaPipe, NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { mensajeError } from '../../core/http/api';
import { InventarioService } from '../../core/servicios/inventario.service';
import { VentasService } from '../../core/servicios/ventas.service';
import { iso } from '../../core/servicios/reportes.service';
import { Avisos, descargar } from '../../core/ui/avisos';
import { SesionService } from '../../core/sesion/sesion.service';

import { Cifra } from '../../core/ui/cifra';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { PresentacionesProducto } from './presentaciones-producto';
import { ProductoVariantes } from './producto-variantes';
import { conPermiso } from '../../core/sesion/acceso';
/** Fila de la tabla: viene del reporte de inventario o, si el rol no lo ve, del listado de productos. */
type Fila = Pick<InventarioItem, 'productoId' | 'codigo' | 'nombre' | 'categoria' | 'unidad' | 'stock' | 'stockMinimo' | 'stockMaximo' | 'valor' | 'bajoMinimo' | 'esAgrupador' | 'agrupadorId'>;

/**
 * Vista 7 · Productos y stock. El stock no se edita aquí: solo cambia con recepciones, ajustes con motivo y
 * traslados. La reorden la calcula el backend y solo deja un borrador.
 */
@Component({
  selector: 'sc-inventario',
  imports: [Cifra, FormsModule, ReactiveFormsModule, RouterLink, PesosPipe, NumeroPipe, FechaPipe, ProductoVariantes, PresentacionesProducto, VentanaVidrio],
  templateUrl: './inventario.html',
  styleUrl: './inventario.scss',
})
export class Inventario implements OnInit {
  private readonly servicio = inject(InventarioService);
  private readonly ventas = inject(VentasService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  protected readonly resumen = signal<InventarioResumen | null>(null);
  protected readonly filas = signal<Fila[] | null>(null);
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly unidades = signal<UnidadMedida[]>([]);
  protected readonly sugerencias = signal<SugerenciaReorden[]>([]);
  protected readonly categoriaId = signal<number | null>(null);
  protected readonly soloBajo = signal(false);
  protected readonly panel = signal<'ninguno' | 'nuevo' | 'reorden' | 'inactivos' | 'eliminados'>('ninguno');
  /** Spec 046: producto que se pide eliminar (la ventana de confirmación) y el mensaje del servidor si lo rechaza (409). */
  protected readonly porEliminar = signal<Fila | null>(null);
  protected readonly errorEliminar = signal('');
  protected readonly eliminados = signal<Producto[] | null>(null);
  protected readonly trabajando = signal(false);
  /** Producto que se está editando ({@code null} = el formulario crea uno nuevo). */
  protected readonly editandoId = signal<number | null>(null);
  protected readonly inactivos = signal<Producto[] | null>(null);

  protected readonly conReporte = computed(() => this.sesion.tieneRol(conPermiso(['AUDITOR', 'ADMIN_COMPRAS', 'COMPRADOR', 'APROBADOR', 'ADMINISTRATIVO', 'ALMACENISTA'], 'REPORTE_INVENTARIO')) && this.sesion.tieneModulo('REPORTES'));
  protected readonly puedeGestionar = computed(() => this.sesion.tienePermiso('PRODUCTO_GESTIONAR') && !this.sesion.soloLectura());
  protected readonly esSolicitante = computed(() => this.sesion.tieneRol(conPermiso(['SOLICITANTE'], 'SOLICITUD_GESTIONAR')) && !this.sesion.soloLectura());
  protected readonly porReponer = computed(() => this.sugerencias().filter(s => !s.yaCubierto && (s.cantidadSugerida ?? 0) > 0));
  protected readonly totalBajo = computed(() => this.resumen()?.bajoMinimo ?? this.filas()?.filter(f => f.bajoMinimo && !f.esAgrupador).length ?? 0);
  /** Productos con stock propio (sin contar los generales que agrupan variantes). */
  protected readonly totalProductos = computed(() => this.resumen()?.productos ?? (this.filas() ? this.totalElementos() : undefined));
  protected readonly sinExistencias = computed(() => (this.filas() ?? []).filter(f => !f.esAgrupador && (f.stock ?? 0) <= 0).length);
  protected readonly ejemplo = computed(() => this.porReponer()[0] ?? null);

  /** Spec 043: la lista pide al servidor 20 productos por página. */
  protected readonly tamanoPagina = 20;
  /** Texto del buscador (código, nombre o código de barras). */
  protected readonly texto = signal('');
  /** Página que se muestra (desde 0) y lo que dijo el servidor del total. */
  protected readonly pagina = signal(0);
  protected readonly totalElementos = signal(0);
  protected readonly totalPaginas = signal(0);
  /** Valor del inventario por producto, del reporte (solo roles que lo ven). */
  private readonly valores = signal<Map<number, number>>(new Map());
  /** Cada tecla del buscador pasa por aquí; se busca en el servidor cuando hay una pausa corta. */
  private readonly escritura = new Subject<string>();
  /** Spec 043: ya se oprimió Guardar (desde ahí la ventana lista lo que impide guardar). */
  protected readonly intentoGuardar = signal(false);

  /** Límites iguales a los del servidor (código 50, nombre 200) para no bloquear en silencio un producto válido. */
  protected readonly nuevo = inject(FormBuilder).nonNullable.group({
    codigo: ['', [Validators.maxLength(50), Validators.pattern(/^[A-Za-z0-9._-]*$/)]],
    nombre: ['', [Validators.required, Validators.maxLength(200)]],
    categoriaId: [0, [Validators.required, Validators.min(1)]],
    unidadMedidaId: [0, [Validators.required, Validators.min(1)]],
    stockMinimo: [0, [Validators.required, Validators.min(0)]],
    stockMaximo: [null as number | null],
    costoReferencia: [null as number | null],
    // spec 026: impuesto, proveedor y fecha del costo de referencia
    tarifaImpuestoId: [null as number | null],
    proveedorReferenciaId: [null as number | null],
    costoReferenciaFecha: [null as string | null],
    // spec 058: sin sustituto o importado (suma 10 puntos al riesgo de suministro)
    sinSustituto: [false],
  });

  /** Spec 026: impuestos de venta y proveedores para el formulario, y el alta corta "Nueva" encima del formulario. */
  protected readonly impuestos = signal<TarifaImpuesto[]>([]);
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly alVuelo = signal<'categoria' | 'proveedor' | null>(null);
  protected readonly nombreNuevo = signal('');
  protected readonly nitNuevo = signal('');
  /** Spec 026 (D17): filtro de productos por encima del máximo. */
  protected readonly soloSobreMaximo = signal(false);
  protected readonly totalSobreMaximo = computed(() => (this.filas() ?? []).filter(f => this.sobreMaximo(f)).length);
  /**
   * Spec 028: cada producto general sale con sus variantes debajo, que se despliegan con un clic. Con "sobre el máximo"
   * el general queda si alguna de sus variantes lo pasa.
   */
  protected readonly filasVisibles = computed(() => {
    const todas = this.filas() ?? [];
    const pasa = (f: Fila) => !this.soloSobreMaximo() || this.sobreMaximo(f);
    const generales = new Set(todas.filter(f => f.esAgrupador).map(f => f.productoId));
    const visibles: Fila[] = [];
    for (const f of todas) {
      if (f.agrupadorId && generales.has(f.agrupadorId)) {
        continue;
      }
      if (f.esAgrupador) {
        const hijas = todas.filter(v => v.agrupadorId === f.productoId && pasa(v));
        if (hijas.length || !this.soloSobreMaximo()) {
          visibles.push(f);
          if (this.abiertos().has(f.productoId!)) {
            visibles.push(...hijas);
          }
        }
      } else if (pasa(f)) {
        visibles.push(f);
      }
    }
    return visibles;
  });
  /** Productos generales desplegados (spec 028). */
  protected readonly abiertos = signal<Set<number>>(new Set());
  /** Cuántas variantes tiene cada producto general en la tabla. */
  protected readonly variantesPorGeneral = computed(() => {
    const cuenta = new Map<number, number>();
    for (const f of this.filas() ?? []) {
      if (f.agrupadorId) {
        cuenta.set(f.agrupadorId, (cuenta.get(f.agrupadorId) ?? 0) + 1);
      }
    }
    return cuenta;
  });
  /** Spec 028: el producto nuevo tiene variantes (se arma con atributos y combinaciones). */
  protected readonly conVariantes = signal(false);
  /** Producto que se está editando, para saber si es un producto general o una variante. */
  protected readonly editando = signal<Producto | null>(null);
  protected readonly variantes = viewChild(ProductoVariantes);
  /** El formulario no pide stock ni costo para un producto general (nuevo con variantes o ya existente). */
  protected readonly sinStockPropio = computed(() => (this.conVariantes() && !this.editandoId()) || !!this.editando()?.esAgrupador);
  protected readonly hoy = iso(new Date());
  /** Código escrito, para proponer el de cada variante. */
  protected readonly codigoActual = toSignal(this.nuevo.controls.codigo.valueChanges, { initialValue: '' });

  /**
   * Categorías para el formulario: si la del producto que se edita ya está inactiva no viene en la lista, se suma
   * (marcada) para que el campo no quede en blanco y el producto se pueda seguir corrigiendo.
   */
  protected readonly categoriasForm = computed(() => {
    const propia = this.editando()?.categoria;
    const lista = this.categorias();
    return propia?.id && !lista.some(c => c.id === propia.id) ? [...lista, { ...propia, nombre: `${propia.nombre} (inactiva)` }] : lista;
  });
  /** Unidades para el formulario, con la misma regla que {@link categoriasForm}. */
  protected readonly unidadesForm = computed(() => {
    const propia = this.editando()?.unidadMedida;
    const lista = this.unidades();
    return propia?.id && !lista.some(u => u.id === propia.id) ? [...lista, { ...propia, nombre: `${propia.nombre} (inactiva)` }] : lista;
  });
  /** Hay filtro de texto, categoría o "bajo el mínimo" (cambia el mensaje cuando no hay resultados). */
  protected readonly hayFiltro = computed(() => !!this.texto().trim() || this.categoriaId() !== null || this.soloBajo());

  constructor() {
    this.escritura.pipe(debounceTime(300), takeUntilDestroyed()).subscribe(() => {
      this.pagina.set(0);
      this.cargar(false);
    });
  }

  ngOnInit(): void {
    this.servicio.categorias().subscribe({ next: l => this.categorias.set(l), error: () => undefined });
    this.servicio.sugerencias().subscribe({ next: l => this.sugerencias.set(l), error: () => undefined });
    this.cargar();
  }

  /** @param t lo escrito en el buscador; busca en el servidor tras una pausa corta y vuelve a la página 1 */
  protected escribir(t: string): void {
    this.texto.set(t);
    this.escritura.next(t);
  }

  /** @param p página a mostrar (desde 0) */
  protected irA(p: number): void {
    this.pagina.set(p);
    this.cargar(false);
  }

  /** @param bajo solo los que están bajo el mínimo */
  protected filtrarBajo(bajo: boolean): void {
    this.soloBajo.set(bajo);
    this.pagina.set(0);
    this.cargar();
  }

  /** @param id categoría ({@code null} = todas) */
  protected filtrarCategoria(id: number | null): void {
    this.categoriaId.set(id);
    this.pagina.set(0);
    this.cargar();
  }

  /** @param f fila @returns valor del inventario del producto según el reporte ({@code undefined} si el rol no lo ve) */
  protected valorDe(f: Fila): number | undefined {
    return this.valores().get(f.productoId!);
  }

  /** @param f fila; ancho de la barra de stock frente al máximo (solo dibujo) */
  protected ancho(f: Fila): number {
    const tope = f.stockMaximo || (f.stockMinimo ?? 0) * 2 || 1;
    return Math.min(100, Math.round(((f.stock ?? 0) / tope) * 100));
  }

  /** @param f fila @returns si tiene máximo y su stock lo pasa (D17: se permite, se avisa) */
  protected sobreMaximo(f: Fila): boolean {
    return f.stockMaximo != null && (f.stock ?? 0) > f.stockMaximo;
  }

  /** @param f producto general; despliega o recoge sus variantes */
  protected alternar(f: Fila): void {
    const id = f.productoId!;
    this.abiertos.update(s => {
      const nuevo = new Set(s);
      if (!nuevo.delete(id)) {
        nuevo.add(id);
      }
      return nuevo;
    });
  }

  /** @param f fila */
  protected estado(f: Fila): { texto: string; tono: string } {
    if (f.esAgrupador) {
      return { texto: `${this.variantesPorGeneral().get(f.productoId!) ?? 0} variantes`, tono: 'gris' };
    }
    if ((f.stock ?? 0) <= 0) {
      return { texto: 'Sin existencias', tono: 'rojo' };
    }
    if (this.sobreMaximo(f)) {
      return { texto: 'Sobre el máximo', tono: 'azul' };
    }
    return f.bajoMinimo ? { texto: 'Bajo el mínimo', tono: 'ambar' } : { texto: 'Normal', tono: 'verde' };
  }

  /** @param tipo abre el alta corta de una categoría o un proveedor, sin perder lo escrito en el producto */
  protected abrirAlVuelo(tipo: 'categoria' | 'proveedor'): void {
    this.alVuelo.set(tipo);
    this.nombreNuevo.set('');
    this.nitNuevo.set('');
  }

  /** Guarda la categoría o el proveedor nuevo y lo deja elegido en el formulario del producto (spec 026). */
  protected guardarAlVuelo(): void {
    const nombre = this.nombreNuevo().trim();
    if (!nombre) {
      this.avisos.ok('Escribe el nombre.');
      return;
    }
    if (this.alVuelo() === 'categoria') {
      this.servicio.crearCategoria(nombre).subscribe({
        next: c => {
          this.categorias.update(l => [...l, c].sort((a, b) => (a.nombre ?? '').localeCompare(b.nombre ?? '')));
          this.nuevo.controls.categoriaId.setValue(c.id!);
          this.alVuelo.set(null);
          this.avisos.ok(`Categoría ${c.nombre} creada y elegida.`);
        },
        error: e => this.avisos.error(e),
      });
      return;
    }
    const nit = this.nitNuevo().trim();
    this.servicio.crearProveedor({ razonSocial: nombre, nit: nit || undefined }).subscribe({
      next: p => {
        this.proveedores.update(l => [...l, p].sort((a, b) => (a.razonSocial ?? '').localeCompare(b.razonSocial ?? '')));
        this.nuevo.controls.proveedorReferenciaId.setValue(p.id!);
        this.alVuelo.set(null);
        this.avisos.ok(`Proveedor ${p.razonSocial} creado y elegido.`);
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param p panel que se abre (o se cierra si ya estaba abierto) */
  protected abrir(p: 'nuevo' | 'reorden' | 'inactivos' | 'eliminados'): void {
    // "Nuevo producto" siempre abre la ventana; los otros paneles se alternan
    this.panel.set(p !== 'nuevo' && this.panel() === p ? 'ninguno' : p);
    if (p === 'nuevo') {
      this.intentoGuardar.set(false);
      this.editandoId.set(null);
      this.editando.set(null);
      this.conVariantes.set(false);
      this.heredados(false);
      this.nuevo.reset({ codigo: '', nombre: '', categoriaId: 0, unidadMedidaId: 0, stockMinimo: 0, stockMaximo: null, costoReferencia: null,
        tarifaImpuestoId: null, proveedorReferenciaId: null, costoReferenciaFecha: null, sinSustituto: false });
      this.alVuelo.set(null);
      this.cargarUnidades();
    }
    if (p === 'inactivos' && this.panel() === 'inactivos') {
      this.cargarInactivos();
    }
    if (p === 'eliminados' && this.panel() === 'eliminados') {
      this.cargarEliminados();
    }
  }

  /** @param f fila; abre la ventana de confirmación para eliminar el producto (spec 046) */
  protected pedirEliminar(f: Fila): void {
    this.errorEliminar.set('');
    this.porEliminar.set(f);
  }

  /** Cierra la ventana de confirmación (no mientras elimina). */
  protected cancelarEliminar(): void {
    if (!this.trabajando()) {
      this.porEliminar.set(null);
    }
  }

  /** Elimina el producto confirmado; si el servidor lo rechaza (409) deja su mensaje en la ventana, abierta. */
  protected confirmarEliminar(): void {
    const f = this.porEliminar();
    if (!f?.productoId) {
      return;
    }
    this.trabajando.set(true);
    this.errorEliminar.set('');
    this.servicio.eliminarProducto(f.productoId).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.porEliminar.set(null);
        this.avisos.ok(`${f.nombre} quedó eliminado. Puedes restaurarlo desde "Eliminados".`);
        this.cargar();
        if (this.panel() === 'eliminados') {
          this.cargarEliminados();
        }
      },
      error: e => {
        this.trabajando.set(false);
        this.errorEliminar.set(mensajeError(e));
      },
    });
  }

  /** @param p producto eliminado; lo restaura (si el servidor dice 409 se avisa el motivo) */
  protected restaurar(p: Producto): void {
    if (!p.id) {
      return;
    }
    this.servicio.restaurarProducto(p.id).subscribe({
      next: () => {
        this.avisos.ok(`${p.nombre} quedó restaurado.`);
        this.cargarEliminados();
        this.cargar();
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param f fila; abre el formulario con los datos del producto para corregirlos (el stock no se edita aquí) */
  protected editar(f: Fila): void {
    if (!f.productoId) {
      return;
    }
    this.cargarUnidades();
    this.servicio.producto(f.productoId).subscribe({
      next: p => {
        this.intentoGuardar.set(false);
        this.editandoId.set(p.id ?? null);
        this.editando.set(p);
        this.conVariantes.set(false);
        this.nuevo.reset({
          codigo: p.codigo ?? '', nombre: p.nombre ?? '', categoriaId: p.categoria?.id ?? 0, unidadMedidaId: p.unidadMedida?.id ?? 0,
          stockMinimo: p.stockMinimo ?? 0, stockMaximo: p.stockMaximo ?? null, costoReferencia: p.costoReferencia ?? null,
          tarifaImpuestoId: p.tarifaImpuestoId ?? null, proveedorReferenciaId: p.proveedorReferenciaId ?? null,
          costoReferenciaFecha: p.costoReferenciaFecha ?? null, sinSustituto: p.sinSustituto ?? false,
        });
        // spec 028: una variante hereda nombre, categoría, unidad e impuesto de su producto general
        this.heredados(!!p.agrupadorId);
        this.alVuelo.set(null);
        this.panel.set('nuevo');
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param f fila; desactiva el producto (deja de ofrecerse; su historial y stock se conservan) */
  protected desactivar(f: Fila): void {
    const aviso = f.esAgrupador ? ' También se desactivan todas sus variantes.' : '';
    if (!f.productoId || !window.confirm(`¿Desactivar "${f.nombre}"? Deja de ofrecerse en solicitudes y cotizaciones; su historial se conserva.${aviso}`)) {
      return;
    }
    this.servicio.cambiarEstadoProducto(f.productoId, false).subscribe({
      next: () => {
        this.avisos.ok(`${f.nombre} quedó inactivo.`);
        this.cargar();
        if (this.panel() === 'inactivos') {
          this.cargarInactivos();
        }
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param p producto inactivo; lo vuelve a activar */
  protected activar(p: Producto): void {
    if (!p.id) {
      return;
    }
    this.servicio.cambiarEstadoProducto(p.id, true).subscribe({
      next: () => {
        this.avisos.ok(`${p.nombre} quedó activo.`);
        this.cargarInactivos();
        this.cargar();
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param bloquear {@code true} deja fijos los datos que una variante hereda de su producto general */
  private heredados(bloquear: boolean): void {
    for (const c of [this.nuevo.controls.nombre, this.nuevo.controls.categoriaId, this.nuevo.controls.unidadMedidaId, this.nuevo.controls.tarifaImpuestoId]) {
      if (bloquear) {
        c.disable();
      } else {
        c.enable();
      }
    }
  }

  /** Crea el producto general con sus variantes (spec 028): datos comunes del formulario y combinaciones de la tabla. */
  protected crearConVariantes(): void {
    const tabla = this.variantes();
    const v = this.nuevo.getRawValue();
    // con variantes el código del producto general sí es obligatorio: de él salen los códigos propuestos de cada variante
    const faltan = this.pendientes();
    if (!v.codigo.trim()) {
      faltan.unshift('Código: escríbelo (de él salen los de las variantes)');
    }
    if (faltan.length) {
      this.intentoGuardar.set(true);
      this.nuevo.markAllAsTouched();
      this.avisos.ok(`No se puede guardar. Corrige: ${faltan.join(' · ')}`);
      return;
    }
    if (!tabla?.valido()) {
      this.avisos.ok('Revisa las variantes: cada una necesita su código y su mínimo.');
      return;
    }
    this.trabajando.set(true);
    this.servicio.crearConVariantes({ codigo: v.codigo, nombre: v.nombre, categoriaId: v.categoriaId, unidadMedidaId: v.unidadMedidaId,
      tarifaImpuestoId: v.tarifaImpuestoId ?? undefined, ...tabla.datos() }).subscribe({
      next: r => {
        this.trabajando.set(false);
        this.avisos.ok(`Producto ${r.agrupador?.codigo} creado con ${r.variantes?.length ?? 0} variantes.`);
        this.conVariantes.set(false);
        this.nuevo.reset();
        this.panel.set('ninguno');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Tras guardar las variantes de un producto general, recarga la tabla. */
  protected alGuardarVariantes(): void {
    this.cargar();
  }

  private cargarUnidades(): void {
    if (!this.unidades().length) {
      this.servicio.unidades().subscribe({ next: l => this.unidades.set(l), error: () => undefined });
    }
    // spec 026: impuestos y proveedores para el formulario (si el rol no los ve, quedan vacíos y no se muestran)
    if (!this.impuestos().length) {
      this.ventas.impuestos().subscribe({ next: l => this.impuestos.set(l.filter(t => t.activo !== false)), error: () => undefined });
    }
    if (!this.proveedores().length) {
      this.servicio.proveedoresHabilitados().subscribe({ next: p => this.proveedores.set(p.contenido ?? []), error: () => undefined });
    }
  }

  private cargarInactivos(): void {
    this.inactivos.set(null);
    this.servicio.productos({ activo: false }).subscribe({ next: p => this.inactivos.set(p.contenido ?? []), error: e => { this.inactivos.set([]); this.avisos.error(e); } });
  }

  private cargarEliminados(): void {
    this.eliminados.set(null);
    this.servicio.productosEliminados().subscribe({ next: p => this.eliminados.set(p.contenido ?? []), error: e => { this.eliminados.set([]); this.avisos.error(e); } });
  }

  protected exportarPorCorreo(): void {
    this.servicio.stockPorCorreo().subscribe({
      next: r => this.avisos.ok(`Enviamos ${r.archivo ?? 'el Excel'} a ${r.para}.`),
      error: e => this.avisos.error(e),
    });
  }

  protected exportar(): void {
    this.servicio.exportarStock().subscribe({ next: b => descargar(b, 'inventario-stock.xlsx'), error: e => this.avisos.error(e) });
  }

  /**
   * @returns lo que impide guardar el producto, en el orden del formulario (como {@code pendientes()} de crear empresa,
   *          spec 036); vacío si se puede guardar. Los campos que una variante hereda están deshabilitados y no cuentan.
   */
  protected pendientes(): string[] {
    const c = this.nuevo.controls;
    const lista: string[] = [];
    if (this.editandoId() && !c.codigo.value.trim()) {
      lista.push('Código: no puede quedar vacío al editar');
    }
    if (c.codigo.invalid) {
      lista.push(`Código: ${c.codigo.errors?.['maxlength'] ? 'máximo 50 caracteres' : "solo letras, números, '.', '-' o '_' (sin espacios)"}`);
    }
    if (c.nombre.invalid) {
      lista.push(`Nombre: ${c.nombre.errors?.['maxlength'] ? 'máximo 200 caracteres' : 'escríbelo'}`);
    }
    if (c.categoriaId.invalid) {
      lista.push('Categoría: elige una');
    }
    if (c.unidadMedidaId.invalid) {
      lista.push('Unidad: elige una');
    }
    if (!this.sinStockPropio()) {
      const minimo = c.stockMinimo.value;
      const maximo = c.stockMaximo.value;
      if (c.stockMinimo.invalid || minimo === null) {
        lista.push('Stock mínimo: escribe 0 o más');
      }
      if (maximo !== null && maximo !== undefined && (maximo <= 0 || (minimo !== null && maximo < minimo))) {
        lista.push('Stock máximo: debe ser mayor que cero y no menor que el mínimo');
      }
      const costo = c.costoReferencia.value;
      if (costo !== null && costo !== undefined && costo < 0) {
        lista.push('Costo de referencia: no puede ser negativo');
      }
    }
    return lista;
  }

  /** Guarda lo de la ventana: un producto con variantes nuevo, o un producto (alta o edición). */
  protected guardar(): void {
    if (this.conVariantes() && !this.editandoId()) {
      this.crearConVariantes();
    } else {
      this.crearProducto();
    }
  }

  /** Cierra la ventana de crear o editar (no mientras guarda). */
  protected cerrarFormulario(): void {
    if (!this.trabajando()) {
      this.panel.set('ninguno');
    }
  }

  protected crearProducto(): void {
    // spec 043: si algo impide guardar, la ventana lo dice en vez de no hacer nada
    this.intentoGuardar.set(true);
    const faltan = this.pendientes();
    if (faltan.length) {
      this.nuevo.markAllAsTouched();
      return;
    }
    const v = this.nuevo.getRawValue();
    // sin código no se envía (el servidor lo arma); la fecha del costo no se envía: la fija el servidor y las recepciones
    const { costoReferenciaFecha: _fecha, ...resto } = v;
    const datos = { ...resto, codigo: v.codigo.trim() || undefined, stockMaximo: v.stockMaximo ?? undefined,
      costoReferencia: v.costoReferencia ?? undefined, tarifaImpuestoId: v.tarifaImpuestoId ?? undefined,
      proveedorReferenciaId: v.proveedorReferenciaId ?? undefined };
    const id = this.editandoId();
    this.trabajando.set(true);
    (id ? this.servicio.actualizarProducto(id, datos) : this.servicio.crear(datos)).subscribe({
      next: p => {
        this.trabajando.set(false);
        this.avisos.ok(`Producto ${p.codigo} ${id ? 'actualizado' : 'creado'}.`);
        this.editandoId.set(null);
        this.nuevo.reset();
        this.panel.set('ninguno');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  protected crearBorrador(): void {
    const fecha = new Date();
    fecha.setDate(fecha.getDate() + 7);
    this.trabajando.set(true);
    this.servicio.borradorReorden(iso(fecha), this.porReponer().map(s => s.productoId!)).subscribe({
      next: s => {
        this.trabajando.set(false);
        this.avisos.ok(`Borrador ${s.consecutivo} creado. Revísalo y envíalo cuando quieras.`);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /**
   * Carga la lista de la página actual (siempre del servidor, 20 por página) y, si el rol ve reportes, el resumen con
   * los totales y el valor de cada producto.
   *
   * @param conResumen {@code false} cuando solo cambió el texto o la página (el resumen no cambia)
   */
  private cargar(conResumen = true): void {
    this.filas.set(null);
    if (conResumen && this.conReporte()) {
      this.servicio.resumen(this.categoriaId(), this.soloBajo()).subscribe({
        next: r => {
          this.resumen.set(r);
          this.valores.set(new Map((r.items ?? []).filter(i => i.productoId != null).map(i => [i.productoId!, i.valor ?? 0])));
        },
        error: e => this.avisos.error(e),
      });
    }
    this.servicio.productos({ texto: this.texto().trim() || null, categoriaId: this.categoriaId(), bajoMinimo: this.soloBajo(),
      pagina: this.pagina(), tamano: this.tamanoPagina }).subscribe({
      next: p => {
        this.totalElementos.set(p.totalElementos ?? 0);
        this.totalPaginas.set(p.totalPaginas ?? 0);
        this.filas.set((p.contenido ?? []).map(x => ({
          productoId: x.id, codigo: x.codigo, nombre: x.nombre, categoria: x.categoria?.nombre, unidad: x.unidadMedida?.codigo,
          stock: x.stockTotal, stockMinimo: x.stockMinimo, stockMaximo: x.stockMaximo, bajoMinimo: x.bajoStockMinimo && !x.esAgrupador,
          esAgrupador: x.esAgrupador, agrupadorId: x.agrupadorId,
        })));
      },
      error: e => {
        this.filas.set([]);
        this.avisos.error(e);
      },
    });
  }
}
