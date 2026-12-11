import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { CalendarioEvaluaciones } from './calendario-evaluaciones';

/** Spec 059: el calendario muestra lo que calculó el servidor (cuadrante, frecuencia, próxima revisión y pendientes). */
describe('CalendarioEvaluaciones', () => {
  let fixture: ComponentFixture<CalendarioEvaluaciones>;
  let backend: HttpTestingController;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const montar = (filas: unknown[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CalendarioEvaluaciones);
    fixture.detectChanges();
    backend.expectOne('/api/proveedores/calificacion/calendario').flush(filas);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('lista los proveedores con su cuadrante, su frecuencia y marca los pendientes', () => {
    montar([
      { proveedorId: 1, razonSocial: 'Eléctricos del Norte', cuadrante: 'ESTRATEGICO', frecuenciaMeses: 1, proxima: '2026-12-01', pendiente: true, percepcion: 'NUCLEO' },
      { proveedorId: 2, razonSocial: 'Ferro Andes', cuadrante: 'RUTINARIO', frecuenciaMeses: 6, ultimaRevision: '2026-10-01', proxima: '2027-04-01', pendiente: false },
    ]);

    expect(texto()).toContain('Calendario de evaluaciones');
    expect(texto()).not.toContain('ronograma');
    expect(texto()).toContain('Eléctricos del Norte');
    expect(texto()).toContain('Estratégico');
    expect(texto()).toContain('1 mes');
    expect(texto()).toContain('6 meses');
    expect(texto()).toContain('Núcleo');
    expect(texto().match(/Pendiente/g)?.length).toBe(1);
  });

  it('sin proveedores calificados lo dice', () => {
    montar([]);
    expect(texto()).toContain('Todavía no hay proveedores con calificaciones');
  });
});
