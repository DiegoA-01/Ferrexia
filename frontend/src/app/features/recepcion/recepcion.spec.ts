import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { RecepcionOrden } from './recepcion';

/** Spec 045: al recibir, una línea pedida por presentación se cuenta en cajas (por defecto) o en unidades. */
describe('Recepción: contar en cajas o en unidades', () => {
  let fixture: ComponentFixture<RecepcionOrden>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const orden = {
    id: 9, consecutivo: 'OC-000009', proveedorRazonSocial: 'Eléctricos', bodegaDestinoId: 1, bodegaDestinoNombre: 'Central',
    lineas: [
      { id: 41, productoNombre: 'Cable', unidad: 'UND', cantidad: 200, presentacionNombre: 'Caja de 100', presentacionUnidades: 100, cantidadPresentaciones: 2 },
      { id: 42, productoNombre: 'Cinta', unidad: 'UND', cantidad: 10 },
    ],
  };
  const resumen = {
    estadoOrden: 'DESPACHADA', recepciones: [],
    lineas: [{ ordenLineaId: 41, productoNombre: 'Cable', pedido: 200, aceptado: 0, faltante: 200 },
      { ordenLineaId: 42, productoNombre: 'Cinta', pedido: 10, aceptado: 0, faltante: 10 }],
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 3, nombre: 'Bodega', correo: 'b@x.co', roles: ['ALMACENISTA'] });
    sesion.permisos.set(new Set(['RECEPCION_REGISTRAR']));
    fixture = TestBed.createComponent(RecepcionOrden);
    fixture.componentRef.setInput('ordenId', '9');
    fixture.detectChanges();
    backend.expectOne('/api/ordenes/9').flush(orden);
    backend.expectOne('/api/ordenes/9/recepciones').flush(resumen);
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 1, nombre: 'Central' }]);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('muestra lo pedido con la presentación que calculó el servidor', () => {
    expect(texto()).toContain('2 Caja de 100 (200 UND)');
  });

  it('en una línea con presentación arranca en cajas y manda enPresentaciones; la otra va en unidades', () => {
    expect(c()['valor'](resumen.lineas[0]).enCajas).toBe(true);
    c()['cambiar'](resumen.lineas[0], 'recibido', 2);
    c()['cambiar'](resumen.lineas[1], 'recibido', 10);
    c()['registrar']();

    const r = backend.expectOne(x => x.method === 'POST' && x.url === '/api/ordenes/9/recepciones');
    expect(r.request.body.lineas).toEqual([
      { ordenLineaId: 41, cantidadRecibida: 2, cantidadRechazada: 0, motivoRechazo: undefined, enPresentaciones: true },
      { ordenLineaId: 42, cantidadRecibida: 10, cantidadRechazada: 0, motivoRechazo: undefined }]);
    r.flush({ id: 5, lineas: [] });
    backend.expectOne('/api/ordenes/9').flush(orden);
    backend.expectOne('/api/ordenes/9/recepciones').flush(resumen);
    backend.expectOne(x => x.url === '/api/bodegas').flush([]);
  });

  it('al cambiar a unidades no manda enPresentaciones', () => {
    c()['cambiar'](resumen.lineas[0], 'enCajas', false);
    c()['cambiar'](resumen.lineas[0], 'recibido', 200);
    c()['registrar']();

    const r = backend.expectOne(x => x.method === 'POST' && x.url === '/api/ordenes/9/recepciones');
    expect(r.request.body.lineas[0].enPresentaciones).toBeUndefined();
    r.flush({ id: 5, lineas: [] });
    backend.expectOne('/api/ordenes/9').flush(orden);
    backend.expectOne('/api/ordenes/9/recepciones').flush(resumen);
    backend.expectOne(x => x.url === '/api/bodegas').flush([]);
  });
});
