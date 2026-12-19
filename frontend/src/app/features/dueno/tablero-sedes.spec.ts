import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { authInterceptor } from '../../core/http/auth.interceptor';
import { TableroSedes } from './tablero-sedes';

const tablero = {
  desde: '2026-11-01', hasta: '2026-11-27',
  empresas: [
    { empresaId: 5, razonSocial: 'Ferretería Norte', ventasNetas: 1000000, compras: 400000, inventarioValorizado: 2500000 },
    { empresaId: 6, razonSocial: 'Eléctricos Sur', ventasNetas: 500000, compras: 100000, inventarioValorizado: 800000 },
  ],
  total: { ventasNetas: 1500000, compras: 500000, inventarioValorizado: 3300000 },
};

describe('Tablero de mis sedes (spec 065)', () => {
  let fixture: ComponentFixture<TableroSedes>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TableroSedes);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('pide /api/dueno/tablero y muestra lo que calculó el backend, por sede y el total, sin sumar en pantalla', () => {
    backend.expectOne(r => r.url === '/api/dueno/tablero').flush(tablero);
    fixture.detectChanges();
    expect(html().textContent).toContain('Ferretería Norte');
    expect(html().textContent).toContain('Total de mis sedes');
    expect(html().querySelectorAll('tfoot td').length).toBe(4);
    expect(html().querySelector('tfoot')?.textContent).toMatch(/1\.500\.000/);
  });

  it('el filtro de fechas vuelve a pedir el tablero con desde y hasta', () => {
    backend.expectOne(r => r.url === '/api/dueno/tablero').flush(tablero);
    c()['desde'] = '2026-10-01';
    c()['hasta'] = '2026-10-31';
    c()['cargar']();
    const r = backend.expectOne(q => q.url === '/api/dueno/tablero');
    expect(r.request.params.get('desde')).toBe('2026-10-01');
    expect(r.request.params.get('hasta')).toBe('2026-10-31');
    r.flush(tablero);
  });

  it('si no es dueño el servidor responde 404 y la pantalla lo dice', () => {
    backend.expectOne(r => r.url === '/api/dueno/tablero').flush({ codigo: 'NO_ENCONTRADO' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(html().querySelector('[role="alert"]')?.textContent).toContain('solo para el dueño');
  });
});
