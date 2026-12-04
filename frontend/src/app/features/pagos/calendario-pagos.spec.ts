import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { CalendarioPagosVista } from './calendario-pagos';

describe('Calendario de pagos', () => {
  let backend: HttpTestingController;
  afterEach(() => backend.verify());

  it('muestra los totales y las facturas por semana, con las vencidas marcadas', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(CalendarioPagosVista);
    fixture.componentRef.setInput('proveedorId', 7);
    fixture.detectChanges();
    const req = backend.expectOne(r => r.url === '/api/pagos/calendario');
    expect(req.request.params.get('proveedorId')).toBe('7');
    req.flush({ totalPendiente: 130, totalVencido: 80, semanas: [
      { inicio: '2026-11-16', total: 80, facturas: [{ numero: 'F-3', orden: 'OC-2', proveedor: 'B', fechaFactura: '2026-11-20', plazoDias: 0, vence: '2026-11-20', total: 80, saldo: 80, vencida: true }] },
      { inicio: '2026-12-07', total: 50, facturas: [{ numero: 'F-2', orden: 'OC-1', proveedor: 'A', fechaFactura: '2026-11-10', plazoDias: 30, vence: '2026-12-10', total: 100, saldo: 50, vencida: false }] },
    ] });
    fixture.detectChanges();
    const t = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(t).toContain('F-3');
    expect(t).toContain('Contado');
    expect(t).toContain('Vencida');
    expect(t).toContain('30 días');
  });
});
