import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Adjudicacion } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { AnalisisRfq } from './analisis';

/** Spec 056 (D35 = b): el Dueño aprueba su propia adjudicación desde la tarjeta Adjudicación del análisis. */
describe('AnalisisRfq: autoaprobación del Dueño', () => {
  let fixture: ComponentFixture<AnalisisRfq>;
  let backend: HttpTestingController;

  const html = () => fixture.nativeElement as HTMLElement;
  const texto = () => html().textContent ?? '';
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const adjudicacion = (extra: Partial<Adjudicacion> = {}): Adjudicacion => ({
    id: 1, rfqId: 7, rfqConsecutivo: 'RFQ-000007', proveedorRazonSocial: 'Eléctricos del Norte', montoTotal: 297500,
    sigueRecomendacion: true, estado: 'PENDIENTE_APROBACION', usuarioId: 14, ...extra,
  });

  /** Monta la pantalla con la sesión dada y responde las lecturas iniciales con la adjudicación indicada. */
  const montar = (usuarioId: number, roles: string[], adj: Adjudicacion, dueno = roles.includes('ADMIN_SISTEMA')) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: usuarioId, nombre: 'Prueba', correo: 'p@x.co', roles, dueno });
    sesion.permisos.set(new Set(['RFQ_VER', 'ORDEN_GESTIONAR']));
    fixture = TestBed.createComponent(AnalisisRfq);
    fixture.componentRef.setInput('rfqId', '7');
    fixture.detectChanges();
    backend.expectOne('/api/rfqs/7').flush({ id: 7, consecutivo: 'RFQ-000007', estado: 'CERRADA' });
    backend.expectOne('/api/rfqs/7/cotizaciones').flush([]);
    backend.expectOne('/api/rfqs/7/analisis').flush({ estado: 'PUBLICADO', resultados: [] });
    backend.expectOne('/api/rfqs/7/adjudicacion').flush(adj);
    backend.expectOne('/api/config-pesos').flush({});
    fixture.detectChanges();
    backend.expectOne('/api/rfqs/7/negociacion').flush({ rfqId: 7, estado: 'CERRADA', editable: false, lineas: [], checklist: [] });
    backend.match('/api/rfqs/7/avisos').forEach(a => a.flush([]));
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('el Dueño con su adjudicación pendiente ve "Aprobarla yo" y, al aprobar, "Emitir la orden"', () => {
    montar(14, ['ADMIN_SISTEMA'], adjudicacion());

    expect(texto()).toContain('queda como autoaprobación');
    const botones = () => [...html().querySelectorAll<HTMLButtonElement>('button')];
    const aprobar = botones().find(b => b.textContent?.includes('Aprobarla yo'))!;
    expect(aprobar.disabled).toBe(true); // sin observación

    c()['observacionesDueno'].set('Compra urgente de la obra');
    fixture.detectChanges();
    expect(botones().find(b => b.textContent?.includes('Aprobarla yo'))!.disabled).toBe(false);

    c()['decidirPropia'](true);
    const p = backend.expectOne('/api/adjudicaciones/1/decision');
    expect(p.request.body).toEqual({ aprobar: true, observaciones: 'Compra urgente de la obra' });
    p.flush(adjudicacion({ estado: 'APROBADA' }));
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 3, nombre: 'Bodega central' }]);
    fixture.detectChanges();

    expect(texto()).toContain('Emitir la orden');
    expect(texto()).not.toContain('Aprobarla yo');
  });

  it('sin observación no manda la decisión', () => {
    montar(14, ['ADMIN_SISTEMA'], adjudicacion());

    c()['decidirPropia'](true);

    backend.expectNone('/api/adjudicaciones/1/decision');
  });

  it('al rechazar exige un motivo de al menos 5 caracteres', () => {
    montar(14, ['ADMIN_SISTEMA'], adjudicacion());

    c()['observacionesDueno'].set('no');
    c()['decidirPropia'](false);
    backend.expectNone('/api/adjudicaciones/1/decision');

    c()['observacionesDueno'].set('Precio fuera de presupuesto');
    c()['decidirPropia'](false);
    const p = backend.expectOne('/api/adjudicaciones/1/decision');
    expect(p.request.body).toEqual({ aprobar: false, observaciones: 'Precio fuera de presupuesto' });
    p.flush(adjudicacion({ estado: 'RECHAZADA' }));
  });

  it('quien no es el Dueño ve el aviso de hoy y no el atajo', () => {
    montar(14, ['COMPRADOR'], adjudicacion());

    expect(texto()).toContain('un aprobador debe confirmar');
    expect(texto()).not.toContain('Aprobarla yo');
  });

  it('D72: un administrador que no es el dueño no ve el atajo ni en su propia adjudicación', () => {
    montar(14, ['ADMIN_SISTEMA'], adjudicacion(), false);

    expect(texto()).toContain('un aprobador debe confirmar');
    expect(texto()).not.toContain('Aprobarla yo');
  });

  it('el Dueño no ve el atajo en la adjudicación de otra persona', () => {
    montar(1, ['ADMIN_SISTEMA'], adjudicacion({ usuarioId: 14 }));

    expect(texto()).toContain('un aprobador debe confirmar');
    expect(texto()).not.toContain('Aprobarla yo');
  });
});
