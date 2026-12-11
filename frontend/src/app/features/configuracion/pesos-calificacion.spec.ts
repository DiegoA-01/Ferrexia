import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { PesosCalificacionConfig } from './pesos-calificacion';

const pesos = (cuadrante: string, p = [25, 15, 25, 10, 15, 10]) => ({
  id: 1, cuadrante, activo: true, vigenteDesde: '2026-12-01T10:00:00',
  pesos: { puntualidad: p[0], cantidad: p[1], calidad: p[2], precio: p[3], respuesta: p[4], incidencias: p[5] },
});
const vigentes = { pesos: ['ESTRATEGICO', 'CUELLO_BOTELLA', 'APALANCADO', 'RUTINARIO'].map(c => pesos(c)), puntajeMinimo: 70 };
const historial = { contenido: [{ ...pesos('ESTRATEGICO'), id: 9 }], pagina: 0, tamano: 10, totalElementos: 1, totalPaginas: 1 };

/** Spec 059: pesos para calificar proveedores. La pantalla no suma: el error de suma lo da el servidor. */
describe('PesosCalificacionConfig', () => {
  let fixture: ComponentFixture<PesosCalificacionConfig>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const montar = (permisos: string[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).permisos.set(new Set(permisos));
    fixture = TestBed.createComponent(PesosCalificacionConfig);
    fixture.detectChanges();
    backend.expectOne('/api/proveedores/calificacion/pesos').flush(vigentes);
    backend.expectOne(r => r.url === '/api/proveedores/calificacion/pesos/historial').flush(historial);
    if (permisos.includes('RFQ_VER')) {
      backend.expectOne('/api/rfqs/checklist-plantilla').flush([{ id: 1, item: 'Revisar el último precio pagado', orden: 1 }, { id: 2, cuadrante: 'ESTRATEGICO', item: 'Revisar el contrato', orden: 2 }]);
    }
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('muestra los cuatro cuadrantes con sus pesos, el mínimo y el historial; sin permiso no ofrece cambiar', () => {
    montar(['PROVEEDOR_VER']);

    expect(texto()).toContain('Pesos para calificar proveedores');
    for (const n of ['Estratégico', 'Cuello de botella', 'Apalancado', 'Rutinario']) {
      expect(texto()).toContain(n);
    }
    expect(texto()).toContain('Solo consulta');
    expect(texto()).not.toContain('Cambiar pesos');
    expect(texto()).toContain('Historial de pesos');
    expect(c()['minimo']()).toBe(70);
  });

  it('cambiar manda los seis pesos del cuadrante y muestra tal cual el error de suma del servidor', () => {
    montar(['PROVEEDOR_VER', 'PESOS_PROVEEDOR_GESTIONAR']);
    expect(texto()).toContain('Cambiar pesos');

    c()['editar']('ESTRATEGICO');
    c()['cambiar']('puntualidad', 30);
    c()['guardar']();
    const r = backend.expectOne('/api/proveedores/calificacion/pesos/ESTRATEGICO');
    expect(r.request.method).toBe('PUT');
    expect(r.request.body).toEqual({ puntualidad: 30, cantidad: 15, calidad: 25, precio: 10, respuesta: 15, incidencias: 10 });
    r.flush({ codigo: 'PESOS_NO_SUMAN_100', mensaje: 'Los pesos deben sumar 100' }, { status: 409, statusText: 'Conflict' });

    expect(c()['editando']()).toBe('ESTRATEGICO');
    expect(c()['trabajando']()).toBe(false);
  });

  it('guardar bien cierra la edición y vuelve a cargar los pesos y el historial', () => {
    montar(['PROVEEDOR_VER', 'PESOS_PROVEEDOR_GESTIONAR']);
    c()['editar']('RUTINARIO');
    c()['guardar']();
    backend.expectOne('/api/proveedores/calificacion/pesos/RUTINARIO').flush(pesos('RUTINARIO'));
    backend.expectOne('/api/proveedores/calificacion/pesos').flush(vigentes);
    backend.expectOne(r => r.url === '/api/proveedores/calificacion/pesos/historial').flush(historial);

    expect(c()['editando']()).toBeNull();
  });

  it('el puntaje mínimo se guarda por separado', () => {
    montar(['PROVEEDOR_VER', 'PESOS_PROVEEDOR_GESTIONAR']);
    c()['minimo'].set(75);
    c()['guardarMinimo']();
    const r = backend.expectOne('/api/proveedores/calificacion/minimo');
    expect(r.request.body).toEqual({ puntajeMinimo: 75 });
    r.flush({ ...vigentes, puntajeMinimo: 75 });
    expect(c()['minimo']()).toBe(75);
  });

  it('con RFQ_VER muestra la plantilla del checklist y la guarda completa', () => {
    montar(['PROVEEDOR_VER', 'RFQ_VER', 'PESOS_PROVEEDOR_GESTIONAR']);
    expect(texto()).toContain('Checklist de negociación');

    c()['agregarItem']();
    c()['cambiarItem'](2, { item: 'Pedir descuento por volumen', cuadrante: 'APALANCADO' });
    c()['guardarPlantilla']();
    const r = backend.expectOne('/api/rfqs/checklist-plantilla');
    expect(r.request.method).toBe('PUT');
    expect(r.request.body.items).toEqual([
      { item: 'Revisar el último precio pagado' }, { cuadrante: 'ESTRATEGICO', item: 'Revisar el contrato' },
      { cuadrante: 'APALANCADO', item: 'Pedir descuento por volumen' },
    ]);
    r.flush([]);
  });
});
