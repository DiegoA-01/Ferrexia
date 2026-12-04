import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ItemReabastecimiento, Reabastecimiento } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { PlanReabastecimiento } from './reabastecimiento';

const item = (extra: Partial<ItemReabastecimiento>): ItemReabastecimiento => ({
  productoId: 1, codigo: 'X', nombre: 'X', categoria: 'Ferretería', unidad: 'UND', stock: 10, stockMinimo: 0, porRecibir: 0,
  enSolicitudes: 0, consumoDiario: 1, diasCobertura: 10, fechaAgotamiento: '2026-11-28', plazoEntregaDias: 6, plazoPropio: false,
  diasSeguridad: 2, entregasHistoricas: 0, llegadaSiPidoHoy: '2026-11-26', puntoPedido: 12, pedirAntesDe: '2026-11-18',
  cantidadSugerida: 32, estado: 'PEDIR_YA', motivo: 'Hay que pedir hoy.', sobrante: 0, cantidadTraslado: 0, cantidadComprar: 32, ...extra,
});

const datos: Reabastecimiento = {
  hoy: '2026-11-18', diasConsumo: 90, plazoEntregaDefecto: 6, seguridadDefecto: 2, coberturaDefecto: 30,
  urgentes: 1, pedirYa: 1, pronto: 0, ok: 1, sinConsumo: 0,
  items: [
    item({ productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', estado: 'URGENTE', stock: 5, cantidadSugerida: 37, cantidadComprar: 37 }),
    item({ productoId: 2, codigo: 'CAB-12', nombre: 'Cable', plazoHistorico: 9, entregasHistoricas: 3 }),
    item({ productoId: 3, codigo: 'MAR-01', nombre: 'Martillo', estado: 'OK', stock: 100, cantidadSugerida: 0, cantidadComprar: 0, pedirAntesDe: '2026-12-30' }),
  ],
};

describe('Plan de reabastecimiento', () => {
  let fixture: ComponentFixture<PlanReabastecimiento>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = (roles: string[], plan: Reabastecimiento = datos) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Ana', correo: 'a@x.co', roles });
    fixture = TestBed.createComponent(PlanReabastecimiento);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/reabastecimiento/sedes').flush([]);   // comparación (una sola sede)
    backend.expectOne(r => r.url === '/api/reabastecimiento').flush(plan);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/sedes').flush([]);   // selector de sede
  };

  afterEach(() => backend.verify());

  it('muestra los conteos del backend y por defecto solo lo que hay que pedir', () => {
    crear(['COMPRADOR']);
    expect(texto()).toContain('Urgente');
    expect(texto()).toContain('6 días hábiles');
    expect(c()['items']().map((i: ItemReabastecimiento) => i.nombre)).toEqual(['Tornillo', 'Cable']);
    c()['filtro'].set(null);
    expect(c()['items']().length).toBe(3);
  });

  it('el solicitante deja elegidos los urgentes y los de pedir hoy y crea el borrador con ellos', () => {
    crear(['SOLICITANTE']);
    expect([...c()['elegidos']()]).toEqual([1, 2]);
    expect(c()['fechaRequerida']()).toBe('2026-11-26');
    c()['crearSolicitud']();
    const req = backend.expectOne('/api/reabastecimiento/borrador');
    expect(req.request.body).toEqual({ fechaRequerida: '2026-11-26', productoIds: [1, 2], sedeId: null });
    req.flush({ id: 9, consecutivo: 'SOL-000009' });
    expect(TestBed.inject(Router).navigate).toHaveBeenCalledWith(['/app/solicitudes', 9, 'editar']);
  });

  it('marca cuando las entregas reales tardan distinto del plazo configurado', () => {
    crear(['ADMIN_COMPRAS']);
    expect(c()['historicoDistinto'](datos.items![1])).toBe(true);
    expect(c()['historicoDistinto'](datos.items![0])).toBe(false);
    expect(c()['puedePedir']()).toBe(false);
    expect(c()['puedeAjustar']()).toBe(true);
  });

  it('en la vista de una sede muestra el traslado sugerido y pide solo lo que falta comprar', () => {
    crear(['SOLICITANTE']);
    c()['cambiarSede'](4);
    backend.expectOne(r => r.url === '/api/reabastecimiento' && r.params.get('sedeId') === '4').flush({ ...datos, items: [
      item({ productoId: 2, codigo: 'CAB-12', nombre: 'Cable', cantidadSugerida: 32, cantidadTraslado: 20,
        trasladoDesdeSedeId: 5, trasladoDesdeSede: 'Sede Sur', cantidadComprar: 12 }),
    ] });
    fixture.detectChanges();
    expect(texto()).toContain('Trasladar 20');
    expect(texto()).toContain('desde Sede Sur');
    expect(texto()).toContain('y comprar 12');
    expect(c()['comparacion']()).toEqual([]);
  });

  it('con varias sedes, en toda la empresa muestra la comparación', () => {
    crear(['COMPRADOR']);
    c()['comparacion'].set([{ sedeId: 1, sede: 'Sede Centro', productos: 3, urgentes: 1, pedirYa: 0, pronto: 0, ok: 2, sinConsumo: 0, traslados: 1 },
      { sedeId: 2, sede: 'Sede Norte', productos: 3, urgentes: 0, pedirYa: 0, pronto: 0, ok: 3, sinConsumo: 0, traslados: 0 }]);
    fixture.detectChanges();
    expect(texto()).toContain('Comparar sedes');
    expect(texto()).toContain('Sede Norte');
  });

  it('guarda el plazo propio de un producto y recalcula el plan', () => {
    crear(['ADMIN_COMPRAS']);
    c()['editarPlazo'](datos.items![1]);
    c()['cambiarEdicion']('plazo', '7');
    c()['cambiarEdicion']('seguridad', '');
    c()['guardarPlazo']();
    const req = backend.expectOne('/api/productos/2/plazo');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ plazoEntregaDias: 7, diasSeguridad: null });
    req.flush({});
    backend.expectOne(r => r.url === '/api/reabastecimiento/sedes').flush([]);
    backend.expectOne(r => r.url === '/api/reabastecimiento').flush(datos);
  });

  it('el detalle se abre en una ventana con el nombre del producto y se cierra', () => {
    crear(['COMPRADOR']);
    const raiz = fixture.nativeElement as HTMLElement;
    expect(raiz.querySelector('[role="dialog"]')).toBeNull();
    c()['verDetalle'](datos.items![0]);
    backend.match(r => r.url.startsWith('/api/catalogos/producto/')).forEach(r => r.flush([]));
    fixture.detectChanges();
    const dialogo = raiz.querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).toContain('Tornillo');
    expect(dialogo.textContent).toContain('Hay que pedir hoy.');
    expect(dialogo.textContent).toContain('Necesito este producto');
    expect(raiz.querySelector('tr.detalle')).toBeNull();
    (dialogo.querySelector('button[aria-label="Cerrar la ventana"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(raiz.querySelector('[role="dialog"]')).toBeNull();
  });
  it('elegir todos y quitar todos cambian la selección de toda la lista, no solo de la página', () => {
    crear(['SOLICITANTE']);
    expect(c()['elegidosEnLista']()).toBe(2);
    c()['quitarTodos']();
    expect(c()['elegidos']().size).toBe(0);
    c()['alternar'](2);
    expect(c()['todosElegidos']()).toBe(false);
    c()['alternarTodos']();
    expect([...c()['elegidos']()].sort()).toEqual([1, 2]);   // el Martillo no tiene nada que comprar
    c()['alternarTodos']();
    expect(c()['elegidos']().size).toBe(0);
  });

  it('spec 058-B: "Elegir todos" salta los "bajo pedido" y estos se pueden marcar a mano', () => {
    const plan: Reabastecimiento = { ...datos, items: [
      item({ productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', estado: 'URGENTE', cantidadComprar: 37, claseAbc: 'A', claseXyz: 'Z', cuadrante: 'Estratégico' }),
      item({ productoId: 2, codigo: 'CAB-12', nombre: 'Cable', cantidadComprar: 4, bajoPedido: true, claseAbc: 'C', claseXyz: 'Z', cuadrante: 'Rutinario' }),
    ] };
    crear(['SOLICITANTE'], plan);
    expect([...c()['elegidos']()]).toEqual([1]);   // el CZ no queda elegido por defecto
    expect(texto()).toContain('Bajo pedido');
    c()['quitarTodos']();
    c()['alternarTodos']();
    expect([...c()['elegidos']()]).toEqual([1]);
    expect(c()['todosElegidos']()).toBe(true);
    c()['alternar'](2);   // a mano sí
    expect([...c()['elegidos']()].sort()).toEqual([1, 2]);
  });

  it('spec 058-B: las columnas ABC-XYZ y cuadrante solo salen si el plan trae la clasificación', () => {
    crear(['COMPRADOR']);   // el plan base no trae claseAbc
    expect(c()['hayClasificacion']()).toBe(false);
    expect(texto()).not.toContain('ABC-XYZ');
    TestBed.resetTestingModule();
    const plan: Reabastecimiento = { ...datos, items: [
      item({ productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', claseAbc: 'A', claseXyz: 'Z', cuadrante: 'Cuello de botella' })] };
    crear(['COMPRADOR'], plan);
    expect(texto()).toContain('ABC-XYZ');
    expect(texto()).toContain('AZ');
    expect(texto()).toContain('Cuello de botella');
  });

  it('spec 058-B: la pestaña Cronograma pide los meses y pinta cada mes con el total que llega del backend', () => {
    crear(['COMPRADOR']);
    expect(texto()).not.toContain('Meses a mostrar');   // no se pide hasta abrir la pestaña
    c()['cambiarVista']('cronograma');
    const p = backend.expectOne(r => r.url === '/api/reabastecimiento/cronograma');
    expect(p.request.params.get('meses')).toBe('3');
    p.flush({ hoy: '2026-11-18', meses: [
      { mes: '2026-11', totalEstimado: 370, comprasSinCosto: 0, contratos: [], compras: [
        { productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', unidad: 'UND', estado: 'URGENTE', fecha: '2026-11-18', cantidad: 37, costoUnitario: 10, valorEstimado: 370, bajoPedido: false }] },
      { mes: '2026-12', totalEstimado: 0, comprasSinCosto: 1, compras: [
        { productoId: 4, codigo: 'SIN-01', nombre: 'Sin costo', unidad: 'UND', estado: 'OK', fecha: '2026-12-24', cantidad: 30, bajoPedido: true }],
        contratos: [{ contratoId: 7, numero: 'CT-7', proveedor: 'Tech SAS', vigenteHasta: '2026-12-08', diasRestantes: 20 }] },
    ] });
    fixture.detectChanges();

    expect(texto()).toContain('Meses a mostrar');
    expect(texto()).toContain('noviembre de 2026');
    expect(texto()).toContain('Tornillo');
    expect(texto()).toContain('Total estimado');
    expect(texto()).toContain('sin costo');
    expect(texto()).toContain('Bajo pedido');
    expect(texto()).toContain('CT-7');
    expect(texto()).toContain('Tech SAS');
    c()['cambiarMeses'](6);
    expect(backend.expectOne(r => r.url === '/api/reabastecimiento/cronograma').request.params.get('meses')).toBe('6');
  });

  it('pagina la tabla y vuelve a la primera página al filtrar o buscar', () => {
    crear(['COMPRADOR']);
    c()['cambiarFiltro'](null);
    c()['cambiarTamano'](2);
    fixture.detectChanges();
    expect(c()['totalPaginas']()).toBe(2);
    expect(c()['visibles']().map((i: ItemReabastecimiento) => i.nombre)).toEqual(['Tornillo', 'Cable']);
    c()['irA'](1);
    fixture.detectChanges();
    expect(c()['visibles']().map((i: ItemReabastecimiento) => i.nombre)).toEqual(['Martillo']);
    expect(texto()).toContain('Página 2 de 2');
    c()['irA'](5);
    expect(c()['paginaActual']()).toBe(1);
    c()['buscar']('cab');
    expect(c()['paginaActual']()).toBe(0);
    expect(c()['visibles']().map((i: ItemReabastecimiento) => i.nombre)).toEqual(['Cable']);
  });
});
