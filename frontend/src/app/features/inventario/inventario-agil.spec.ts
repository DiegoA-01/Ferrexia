import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Inventario } from './inventario';

/** Spec 043: buscador, páginas del servidor, ventana de crear y editar, código opcional y editar arreglado. */
describe('Inventario: productos ágiles (spec 043)', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<Inventario>;

  /** @returns una página de productos como la manda el servidor */
  const pagina = (contenido: object[], p = 0, total = contenido.length) => ({ contenido, pagina: p, tamano: 20,
    totalElementos: total, totalPaginas: Math.max(1, Math.ceil(total / 20)) });

  /** @returns un producto como lo manda {@code GET /api/productos/{id}} */
  const producto = (extra: object = {}) => ({ id: 5, codigo: 'CAB-12', nombre: 'Cable 12', categoria: { id: 3, nombre: 'Cables' },
    unidadMedida: { id: 1, codigo: 'UND', nombre: 'Unidad' }, stockMinimo: 2, stockMaximo: 10, costoReferencia: 1500,
    tarifaImpuestoId: 5, proveedorReferenciaId: 7, costoReferenciaFecha: '2026-11-20', esAgrupador: false, activo: true, ...extra });

  /** @returns el componente sin rol de reportes (la lista sale solo de {@code /api/productos}) */
  const crear = () => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => false, tienePermiso: () => true, tieneModulo: () => true, soloLectura: () => false,
          empresa: signal(null) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Inventario);
    return fixture.componentInstance as unknown as Record<string, any>;
  };

  /** Arranca la pantalla y responde lo de siempre, devolviendo la petición de productos. */
  const iniciar = (c: Record<string, any>, contenido: object[] = [], total = contenido.length) => {
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/categorias').flush([{ id: 3, nombre: 'Cables', activo: true }]);
    backend.expectOne(r => r.url === '/api/reorden/sugerencias').flush([]);
    backend.expectOne(r => r.url === '/api/productos').flush(pagina(contenido, 0, total));
  };

  /** Responde unidades, impuestos y proveedores que pide el formulario. */
  const catalogos = () => {
    backend.match(r => r.url === '/api/unidades-medida').forEach(r => r.flush([{ id: 1, codigo: 'UND', nombre: 'Unidad' }]));
    backend.match('/api/ventas/impuestos').forEach(r => r.flush([{ id: 5, codigo: 'IVA5', nombre: 'IVA 5 %', activo: true }]));
    backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([{ id: 7, razonSocial: 'Electrosur' }])));
  };

  /** Abre "Editar" de un producto y responde su detalle. */
  const editar = (c: Record<string, any>, p: object) => {
    c['editar']({ productoId: 5 });
    catalogos();
    backend.expectOne('/api/productos/5').flush(p);
    fixture.detectChanges();
    // spec 045: la ventana de edición trae las presentaciones del producto (no en los productos generales)
    backend.match('/api/productos/5/presentaciones').forEach(r => r.flush([]));
  };

  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    vi.useRealTimers();
    backend.verify();
  });

  it('pide al servidor 20 productos por página, sin traerlos todos', () => {
    const c = crear();
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/categorias').flush([]);
    backend.expectOne(r => r.url === '/api/reorden/sugerencias').flush([]);
    const r = backend.expectOne(x => x.url === '/api/productos');
    expect(r.request.params.get('size')).toBe('20');
    expect(r.request.params.get('page')).toBe('0');
    expect(r.request.params.has('texto')).toBe(false);
    r.flush(pagina([], 0, 0));
    expect(c['totalElementos']()).toBe(0);
  });

  it('el buscador espera una pausa, manda texto y vuelve a la página 1', () => {
    const c = crear();
    iniciar(c, [], 45);
    c['irA'](2);
    backend.expectOne(r => r.url === '/api/productos' && r.params.get('page') === '2').flush(pagina([], 2, 45));
    c['escribir']('c');
    c['escribir']('cable');
    backend.expectNone(r => r.url === '/api/productos');
    vi.advanceTimersByTime(300);
    const r = backend.expectOne(x => x.url === '/api/productos');
    expect(r.request.params.get('texto')).toBe('cable');
    expect(r.request.params.get('page')).toBe('0');
    expect(r.request.params.get('size')).toBe('20');
    r.flush(pagina([], 0, 0));
  });

  it('la categoría y "bajo el mínimo" también mandan al servidor y vuelven a la página 1', () => {
    const c = crear();
    iniciar(c, [], 45);
    c['irA'](1);
    backend.expectOne(r => r.url === '/api/productos' && r.params.get('page') === '1').flush(pagina([], 1, 45));
    c['filtrarCategoria'](3);
    const a = backend.expectOne(r => r.url === '/api/productos');
    expect(a.request.params.get('categoriaId')).toBe('3');
    expect(a.request.params.get('page')).toBe('0');
    a.flush(pagina([], 0, 3));
    c['irA'](0);
    backend.expectOne(r => r.url === '/api/productos').flush(pagina([], 0, 3));
    c['filtrarBajo'](true);
    const b = backend.expectOne(r => r.url === '/api/productos');
    expect(b.request.params.get('bajoMinimo')).toBe('true');
    expect(b.request.params.get('page')).toBe('0');
    b.flush(pagina([], 0, 1));
  });

  it('muestra el total y la página actual con Anterior y Siguiente', () => {
    const c = crear();
    iniciar(c, [{ id: 1, codigo: 'A', nombre: 'Uno', stockTotal: 1, stockMinimo: 0, esAgrupador: false }], 45);
    fixture.detectChanges();
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Página 1 de 3');
    expect(texto).toContain('45 productos');
    expect(texto).toContain('Anterior');
    expect(texto).toContain('Siguiente');
  });

  it('crear sin código no lo envía y el servidor lo arma', () => {
    const c = crear();
    iniciar(c);
    c['abrir']('nuevo');
    catalogos();
    c['nuevo'].patchValue({ nombre: 'Breaker 30 A', categoriaId: 3, unidadMedidaId: 1, stockMinimo: 1 });
    c['crearProducto']();
    const r = backend.expectOne(x => x.url === '/api/productos' && x.method === 'POST');
    expect('codigo' in r.request.body && r.request.body.codigo !== undefined).toBe(false);
    expect('costoReferenciaFecha' in r.request.body).toBe(false);
    r.flush({ id: 9, codigo: 'CAB-0001' });
    backend.match(() => true).forEach(x => x.flush(pagina([])));
  });

  it('el alta no pide la fecha del costo, con el código dice que se genera solo; al editar se ve sin poder cambiarla', () => {
    const c = crear();
    iniciar(c);
    c['abrir']('nuevo');
    catalogos();
    fixture.detectChanges();
    const raiz = fixture.nativeElement as HTMLElement;
    expect(raiz.querySelector('#fcosto')).toBeNull();
    expect(raiz.querySelector<HTMLInputElement>('#codigo')?.placeholder).toBe('Se genera solo si lo dejas vacío');
    expect(raiz.querySelector('sc-ventana-vidrio')).not.toBeNull();
    editar(c, producto());
    const fecha = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('#fcosto');
    expect(fecha).not.toBeNull();
    expect(fecha!.readOnly).toBe(true);
    expect(fecha!.value).toBe('2026-11-20');
  });

  it('editar un producto ya guardado envía el PUT con sus datos', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto());
    expect(c['pendientes']()).toEqual([]);
    c['nuevo'].patchValue({ nombre: 'Cable 12 AWG' });
    c['crearProducto']();
    const r = backend.expectOne(x => x.url === '/api/productos/5' && x.method === 'PUT');
    expect(r.request.body.nombre).toBe('Cable 12 AWG');
    expect(r.request.body.codigo).toBe('CAB-12');
    expect(r.request.body.categoriaId).toBe(3);
    expect(r.request.body.unidadMedidaId).toBe(1);
    expect('costoReferenciaFecha' in r.request.body).toBe(false);
    r.flush(producto({ nombre: 'Cable 12 AWG' }));
    backend.match(() => true).forEach(x => x.flush(pagina([])));
    expect(c['panel']()).toBe('ninguno');
  });

  it('un producto con código de 50 caracteres o nombre de 200 (válidos en el servidor) se puede guardar', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto({ codigo: 'C'.repeat(50), nombre: 'N'.repeat(200) }));
    expect(c['pendientes']()).toEqual([]);
    c['crearProducto']();
    backend.expectOne(x => x.url === '/api/productos/5' && x.method === 'PUT').flush(producto());
    backend.match(() => true).forEach(x => x.flush(pagina([])));
  });

  it('si algo impide guardar, no envía y la ventana dice qué corregir', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto());
    c['nuevo'].patchValue({ nombre: '', stockMinimo: 5, stockMaximo: 2, codigo: 'con espacio' });
    c['crearProducto']();
    backend.expectNone(x => x.method === 'PUT');
    fixture.detectChanges();
    const lista = c['pendientes']() as string[];
    expect(lista.some(t => t.startsWith('Código'))).toBe(true);
    expect(lista.some(t => t.startsWith('Nombre'))).toBe(true);
    expect(lista.some(t => t.startsWith('Stock máximo'))).toBe(true);
    const aviso = (fixture.nativeElement as HTMLElement).querySelector('.faltantes');
    expect(aviso?.textContent).toContain('Nombre');
  });

  it('al editar el código no puede quedar vacío, pero al crear sí', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto());
    c['nuevo'].patchValue({ codigo: '' });
    expect(c['pendientes']()).toEqual(['Código: no puede quedar vacío al editar']);
  });

  it('editar una variante: nombre, categoría, unidad e impuesto salen del producto general y se envía igual', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto({ codigo: 'GEN-R', nombre: 'General · Rojo', agrupadorId: 20 }));
    expect(c['nuevo'].controls.nombre.disabled).toBe(true);
    expect(c['pendientes']()).toEqual([]);
    c['nuevo'].patchValue({ stockMinimo: 4 });
    c['crearProducto']();
    const r = backend.expectOne(x => x.url === '/api/productos/5' && x.method === 'PUT');
    expect(r.request.body.nombre).toBe('General · Rojo');
    expect(r.request.body.categoriaId).toBe(3);
    expect(r.request.body.stockMinimo).toBe(4);
    r.flush(producto());
    backend.match(() => true).forEach(x => x.flush(pagina([])));
  });

  it('editar un producto general no pide stock propio', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto({ esAgrupador: true, stockMinimo: 0, stockMaximo: null, costoReferencia: null }));
    expect(c['sinStockPropio']()).toBe(true);
    expect(c['pendientes']()).toEqual([]);
    backend.match(r => r.url.includes('/variantes')).forEach(r => r.flush({ atributos: [], variantes: [] }));
  });

  it('si la categoría o la unidad del producto están inactivas, igual salen en la lista para no dejar el campo en blanco', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto({ categoria: { id: 99, nombre: 'Vieja', activo: false }, unidadMedida: { id: 77, codigo: 'OLD', nombre: 'Antigua', activo: false } }));
    expect(c['categoriasForm']().map((x: { id: number }) => x.id)).toEqual([3, 99]);
    expect(c['unidadesForm']().map((x: { id: number }) => x.id)).toEqual([1, 77]);
    expect(c['nuevo'].controls.categoriaId.value).toBe(99);
    expect(c['pendientes']()).toEqual([]);
  });

  it('un error del servidor al guardar se muestra y deja la ventana abierta', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto());
    c['crearProducto']();
    backend.expectOne(x => x.method === 'PUT').flush({ codigo: 'CODIGO_DUPLICADO', mensaje: 'Ya existe un producto con el código CAB-12' }, { status: 409, statusText: 'Conflict' });
    expect(c['panel']()).toBe('nuevo');
    expect(c['trabajando']()).toBe(false);
  });

  it('mientras guarda no se cierra la ventana', () => {
    const c = crear();
    iniciar(c);
    editar(c, producto());
    c['crearProducto']();
    expect(c['trabajando']()).toBe(true);
    c['cerrarFormulario']();
    expect(c['panel']()).toBe('nuevo');
    backend.expectOne(x => x.method === 'PUT').flush(producto());
    backend.match(() => true).forEach(x => x.flush(pagina([])));
    c['abrir']('nuevo');
    catalogos();
    c['cerrarFormulario']();
    expect(c['panel']()).toBe('ninguno');
  });
});
