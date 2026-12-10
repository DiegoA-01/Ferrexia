import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { Producto } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { FilaLote, armarLote, validarLote } from './anexar-lote';
import { BodegaDetalle } from './bodega-detalle';
import { Bodegas } from './bodegas';

const lista = [
  { id: 1, nombre: 'Principal', sedeNombre: 'Centro', activo: true, productosConExistencia: 12 },
  { id: 2, nombre: 'Externa', activo: true, productosConExistencia: 1 },
];
const existencias = [
  { productoId: 10, productoCodigo: 'CAB-12', productoNombre: 'Cable 12 AWG', unidad: 'm', bodegaId: 1, bodegaNombre: 'Principal', cantidad: 120 },
  { productoId: 11, productoCodigo: 'TOR-01', productoNombre: 'Tornillo', unidad: 'und', bodegaId: 1, bodegaNombre: 'Principal', cantidad: 0 },
];
const producto = (id: number, codigo: string) => ({ id, codigo, nombre: codigo } as Producto);

describe('Inventario › Bodegas (spec 062)', () => {
  let backend: HttpTestingController;
  let sesion: SesionService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 3, nombre: 'Bodega', correo: 'b@x.co', roles: ['ALMACENISTA'] });
  });

  afterEach(() => backend.verify());

  it('la lista muestra el conteo tal como llega del servidor', () => {
    const fixture = TestBed.createComponent(Bodegas);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/bodegas').flush(lista);
    fixture.detectChanges();

    const t = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(t).toContain('12 productos');
    expect(t).toContain('1 producto');
    expect(t).toContain('Sin sede');
  });

  /**
   * @param activa si la bodega está activa
   * @returns el detalle ya cargado
   */
  const detalle = (activa = true): ComponentFixture<BodegaDetalle> => {
    const fixture = TestBed.createComponent(BodegaDetalle);
    fixture.componentRef.setInput('id', '1');
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/bodegas/1').flush({ ...lista[0], activo: activa });
    backend.expectOne(r => r.url === '/api/bodegas').flush(lista);
    const stock = backend.expectOne(r => r.url === '/api/inventario/stock');
    expect(stock.request.params.get('bodegaId')).toBe('1');
    stock.flush(existencias);
    fixture.detectChanges();
    return fixture;
  };
  const c = (f: ComponentFixture<BodegaDetalle>) => f.componentInstance as unknown as Record<string, any>;

  it('el detalle lista solo los productos con existencia y no ofrece la otra bodega como origen', () => {
    const f = detalle();
    const t = (f.nativeElement as HTMLElement).textContent ?? '';
    expect(t).toContain('Cable 12 AWG');
    expect(t).not.toContain('Tornillo');
    expect(c(f)['otras']().map((b: { id: number }) => b.id)).toEqual([2]); // la actual (1) queda fuera
  });

  it('"Anexar productos" sale solo con INVENTARIO_MOVER y sin solo lectura', () => {
    sesion.usuario.set({ id: 3, nombre: 'Compras', correo: 'c@x.co', roles: ['COMPRADOR'] });
    const sin = detalle();
    expect((sin.nativeElement as HTMLElement).textContent).not.toContain('Anexar productos');
    sin.destroy();

    sesion.usuario.set({ id: 3, nombre: 'Bodega', correo: 'b@x.co', roles: ['ALMACENISTA'] });
    const con = detalle();
    expect((con.nativeElement as HTMLElement).textContent).toContain('Anexar productos');
  });

  it('la existencia inicial exige motivo y el traslado exige origen', () => {
    const filas: FilaLote[] = [{ clave: 1, producto: producto(10, 'CAB-12'), cantidad: 3 }];
    expect(validarLote('inicial', null, '  ', filas)).toContain('motivo');
    expect(validarLote('inicial', null, 'Conteo inicial', filas)).toBeNull();
    expect(validarLote('traer', null, '', filas)).toContain('bodega');
    expect(validarLote('traer', 2, '', filas)).toBeNull();
  });

  it('rechaza filas vacías, cantidades no positivas y productos repetidos antes de enviar', () => {
    expect(validarLote('traer', 2, '', [{ clave: 1, producto: null, cantidad: 1 }])).toContain('producto');
    expect(validarLote('traer', 2, '', [{ clave: 1, producto: producto(10, 'A'), cantidad: 0 }])).toContain('mayor que cero');
    expect(validarLote('traer', 2, '', [
      { clave: 1, producto: producto(10, 'A'), cantidad: 1 }, { clave: 2, producto: producto(10, 'A'), cantidad: 2 }])).toContain('repetido');
  });

  it('guardar manda el lote a la bodega actual y recarga la lista', () => {
    const f = detalle();
    c(f)['abrirAnexo']();
    c(f)['cambiarModo']('traer');
    c(f)['origen'].set(2);
    const clave = c(f)['lineas']()[0].clave;
    c(f)['elegirProducto'](clave, producto(10, 'CAB-12'));
    c(f)['cambiarCantidad'](clave, 4);
    c(f)['guardar']();

    const p = backend.expectOne(r => r.url === '/api/inventario/movimientos/lote');
    expect(p.request.body).toEqual({ tipo: 'TRASLADO', bodegaOrigenId: 2, bodegaDestinoId: 1, motivo: undefined,
      lineas: [{ productoId: 10, cantidad: 4 }] });
    p.flush({ lineas: 1, movimientos: [] });
    backend.expectOne(r => r.url === '/api/bodegas/1').flush(lista[0]);
    backend.expectOne(r => r.url === '/api/inventario/stock').flush(existencias);
    expect(c(f)['anexando']()).toBe(false);
  });

  it('un error del servidor se muestra tal cual dentro de la ventana y no la cierra', () => {
    const f = detalle();
    c(f)['abrirAnexo']();
    c(f)['modo'].set('inicial');
    c(f)['motivo'].set('Conteo inicial');
    const clave = c(f)['lineas']()[0].clave;
    c(f)['elegirProducto'](clave, producto(10, 'CAB-12'));
    c(f)['cambiarCantidad'](clave, 4);
    c(f)['guardar']();

    backend.expectOne(r => r.url === '/api/inventario/movimientos/lote').flush(
      { codigo: 'PRODUCTO_INACTIVO', mensaje: 'El producto CAB-12 está inactivo' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();

    expect(c(f)['errorVentana']()).toContain('CAB-12 está inactivo');
    expect(c(f)['anexando']()).toBe(true);
  });

  it('armarLote arma la existencia inicial sin bodega de origen', () => {
    const lote = armarLote('inicial', 1, 2, ' Conteo ', [{ clave: 1, producto: producto(10, 'A'), cantidad: 2 }]);
    expect(lote.tipo).toBe('AJUSTE_POSITIVO');
    expect(lote.bodegaOrigenId).toBeUndefined();
    expect(lote.motivo).toBe('Conteo');
  });
});
