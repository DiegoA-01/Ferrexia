import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { PresentacionesProducto } from './presentaciones-producto';

describe('Presentaciones del producto (spec 045)', () => {
  let backend: HttpTestingController;
  afterEach(() => backend.verify());

  const montar = (puedePrecios: boolean) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PresentacionesProducto);
    fixture.componentRef.setInput('productoId', 10);
    fixture.componentRef.setInput('unidad', 'UND');
    fixture.componentRef.setInput('puedeGestionar', true);
    fixture.componentRef.setInput('puedePrecios', puedePrecios);
    fixture.detectChanges();
    backend.expectOne('/api/productos/10/presentaciones').flush([
      { id: 70, productoId: 10, nombre: 'Caja de 50', cantidad: 50, codigoBarras: '7701', precioVenta: 11000,
        precioSugerido: 12500, precioEfectivo: 11000, valorPorUnidad: 220, costoPresentacion: 6000, activo: true },
    ]);
    fixture.detectChanges();
    return fixture;
  };

  it('muestra cuánto trae, el precio y el valor por unidad que calcula el servidor', () => {
    const texto = (montar(true).nativeElement as HTMLElement).textContent!;
    expect(texto).toContain('Caja de 50');
    expect(texto).toContain('(precio propio)');
    expect(texto).toContain('por UND');
    expect(texto).toContain('sin precio propio serían');
  });

  it('agrega una presentación y, sin permiso de precios, no ofrece el precio propio', () => {
    const fixture = montar(false);
    const c = fixture.componentInstance as unknown as Record<string, any>;
    c['nueva']();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('#pr-precio')).toBeNull();
    c['cambiar']('nombre', 'Bolsa de 10');
    c['cambiar']('cantidad', 10);
    c['guardar']();
    const r = backend.expectOne(x => x.url === '/api/productos/10/presentaciones' && x.method === 'POST');
    expect(r.request.body).toEqual({ nombre: 'Bolsa de 10', cantidad: 10, codigoBarras: undefined, precioVenta: undefined });
    r.flush({ id: 71, nombre: 'Bolsa de 10', cantidad: 10, valorPorUnidad: 250 });
    backend.expectOne('/api/productos/10/presentaciones').flush([]);
  });
});
