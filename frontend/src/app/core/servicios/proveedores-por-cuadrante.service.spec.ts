import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { CalificacionProveedorService } from './calificacion-proveedor.service';
import { ComprasService } from './compras.service';
import { NegociacionService } from './negociacion.service';

/** Spec 059: direcciones, métodos y cuerpos que usan los servicios nuevos (el frontend no manda empresa ni calcula). */
describe('servicios de la spec 059', () => {
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
  });
  afterEach(() => backend.verify());

  it('calificación: pesos, mínimo, planes y calendario', () => {
    const s = TestBed.inject(CalificacionProveedorService);
    s.pesos().subscribe();
    backend.expectOne('/api/proveedores/calificacion/pesos').flush({});
    s.cambiarMinimo(72).subscribe();
    const m = backend.expectOne('/api/proveedores/calificacion/minimo');
    expect([m.request.method, m.request.body]).toEqual(['PUT', { puntajeMinimo: 72 }]);
    m.flush({});
    s.planes('ABIERTO', 1).subscribe();
    const p = backend.expectOne(r => r.url === '/api/proveedores/calificacion/planes');
    expect(p.request.params.get('estado')).toBe('ABIERTO');
    expect(p.request.params.get('page')).toBe('1');
    p.flush({});
    s.calendario().subscribe();
    backend.expectOne('/api/proveedores/calificacion/calendario').flush([]);
  });

  it('calificación: ciclo del plan de mejora y de la observación por proveedor', () => {
    const s = TestBed.inject(CalificacionProveedorService);
    s.abrirPlan(5, 'Entregas tarde').subscribe();
    expect(backend.expectOne('/api/proveedores/5/planes-mejora').request.body).toEqual({ hallazgo: 'Entregas tarde' });
    s.comunicar(5, 8).subscribe();
    expect(backend.expectOne('/api/proveedores/5/planes-mejora/8/comunicar').request.method).toBe('POST');
    s.cerrarPlan(5, 8, 'CUMPLIDO', 'Mejoró').subscribe();
    expect(backend.expectOne('/api/proveedores/5/planes-mejora/8/cerrar').request.body).toEqual({ resultado: 'CUMPLIDO', observacion: 'Mejoró' });
    s.quitarObservacion(5, 'Cumplió el plan').subscribe();
    expect(backend.expectOne('/api/proveedores/5/observacion/quitar').request.body).toEqual({ motivo: 'Cumplió el plan' });
    s.periodos(5).subscribe();
    backend.expectOne('/api/proveedores/5/periodos');
    s.procesarMesAnterior().subscribe();
    expect(backend.expectOne('/api/proveedores/calificacion/periodos/procesar').request.method).toBe('POST');
  });

  it('negociación: precios, checklist y plantilla', () => {
    const s = TestBed.inject(NegociacionService);
    s.fijarPrecios(7, [{ rfqLineaId: 1, precioObjetivo: 10, precioMaximo: 12 }]).subscribe();
    expect(backend.expectOne('/api/rfqs/7/negociacion/precios').request.body).toEqual({ lineas: [{ rfqLineaId: 1, precioObjetivo: 10, precioMaximo: 12 }] });
    s.marcar(7, 3, true).subscribe();
    expect(backend.expectOne('/api/rfqs/7/negociacion/checklist/3').request.body).toEqual({ cumplido: true });
    s.guardarPlantilla([{ item: 'Revisar contrato' }]).subscribe();
    expect(backend.expectOne('/api/rfqs/checklist-plantilla').request.body).toEqual({ items: [{ item: 'Revisar contrato' }] });
  });

  it('solicitud: pide los proveedores con los productos de las líneas, y sin líneas no manda parámetro', () => {
    const s = TestBed.inject(ComprasService);
    s.proveedoresElegibles([3, 4]).subscribe();
    const r = backend.expectOne(q => q.url === '/api/solicitudes/proveedores');
    expect(r.request.params.get('productoIds')).toBe('3,4');
    r.flush([]);
    s.proveedoresElegibles().subscribe();
    backend.expectOne('/api/solicitudes/proveedores').flush([]);
  });
});
