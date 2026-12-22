import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ArqueoDetalle } from '../../../core/api/modelos';
import { ArqueoDetalleVista } from './arqueo-detalle';

const detalle: ArqueoDetalle = {
  turnoId: 4, estado: 'CERRADO', tolerancia: 2000, esperado: { EFECTIVO: 100000, TARJETA_DEBITO: 30000 },
  intentos: [
    { id: 1, origen: 'CAJERO', numero: 1, contadoPor: 'Pedro', creadoEn: '2026-12-22T18:00:00', todoCuadra: false, observacion: 'Faltó un billete',
      conteo: [{ tipo: 'BILLETE', valor: 50000, cantidad: 2 }],
      medios: [{ medio: 'EFECTIVO', contado: 100000, esperado: 100000, diferencia: 0, resultado: 'CUADRA', recontado: true },
        { medio: 'TARJETA_DEBITO', contado: 25000, esperado: 30000, diferencia: -5000, resultado: 'NO_CUADRA', recontado: true }] },
    { id: 2, origen: 'SUPERVISOR', numero: 1, contadoPor: 'Ana', creadoEn: '2026-12-22T19:00:00', todoCuadra: true, medios: [] },
  ],
  soportes: [{ id: 7, medio: 'TARJETA_DEBITO', documentoId: 31, nombreArchivo: 'datafono.pdf', subidoPor: 'Pedro', creadoEn: '2026-12-22T17:50:00' }],
  sinSoporte: ['TRANSFERENCIA'],
};

describe('Detalle del arqueo (spec 066)', () => {
  let fixture: ComponentFixture<ArqueoDetalleVista>;
  let backend: HttpTestingController;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = (respuesta: ArqueoDetalle | null) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ArqueoDetalleVista);
    fixture.componentRef.setInput('turnoId', 4);
    fixture.detectChanges();
    const r = backend.expectOne('/api/turnos/4/arqueo');
    if (respuesta) {
      r.flush(respuesta);
    } else {
      r.flush({}, { status: 404, statusText: 'Not Found' });
    }
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('muestra cada intento con su origen, la tabla por medio y el conteo por billete', () => {
    crear(detalle);
    expect(texto()).toContain('Cajero · intento 1');
    expect(texto()).toContain('Supervisor · intento 1');
    expect(texto()).toContain('Faltó un billete');
    expect(texto()).toContain('Tarjeta débito');
    expect(texto()).toContain('No cuadra');
    // el primer conteo no es un recuento: sin etiqueta
    expect(texto()).not.toContain('Recontado');
    expect(texto()).toContain('2 × $ 50.000');
  });

  it('en un recuento marca lo que se volvió a contar y lo que viene del intento anterior', () => {
    const segundo = { id: 3, origen: 'CAJERO' as const, numero: 2, contadoPor: 'Pedro', creadoEn: '2026-12-22T18:10:00', todoCuadra: true,
      medios: [{ medio: 'EFECTIVO' as const, contado: 100000, esperado: 100000, diferencia: 0, resultado: 'CUADRA' as const, recontado: false },
        { medio: 'TARJETA_DEBITO' as const, contado: 30000, esperado: 30000, diferencia: 0, resultado: 'CUADRA' as const, recontado: true }] };
    crear({ ...detalle, intentos: [detalle.intentos![0], segundo] });
    const filas = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[data-intento="3"] tbody tr')).map(f => f.textContent ?? '');
    expect(filas[0]).toContain('Del intento anterior');
    expect(filas[1]).toContain('Recontado');
    const primero = (fixture.nativeElement as HTMLElement).querySelector('[data-intento="1"]')?.textContent ?? '';
    expect(primero).not.toContain('Recontado');
  });

  it('lista los soportes con su enlace y marca "Sin soporte" en los medios que lo piden', () => {
    crear(detalle);
    expect(texto()).toContain('datafono.pdf');
    expect((fixture.nativeElement as HTMLElement).querySelector('a')?.textContent).toContain('datafono.pdf');
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-prueba="sin-soporte"]')?.textContent).toContain('Transferencia');
  });

  it('el enlace del soporte descarga el documento con su nombre', () => {
    crear(detalle);
    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    (fixture.componentInstance as unknown as Record<string, any>)['abrir'](new Event('click'), detalle.soportes![0]);
    backend.expectOne('/api/documentos/31/contenido').flush(new Blob(['%PDF']));
    expect(crearUrl).toHaveBeenCalled();
    vi.restoreAllMocks();
  });

  it('si el servidor no entrega el detalle (por ejemplo, el cajero antes del arqueo final) no muestra nada', () => {
    crear(null);
    expect(texto().trim()).toBe('');
  });
});
