import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Solicitud } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { RfqNueva } from './rfq-nueva';

const solicitud = (extra: Partial<Solicitud> = {}): Solicitud => ({
  id: 3, consecutivo: 'SOL-000003', estado: 'APROBADA', fechaRequerida: '2026-12-10', modoProveedor: 'ESPECIFICA',
  proveedores: [{ id: 50, razonSocial: 'Electro Sur Ltda.' }],
  lineas: [{ id: 1, productoId: 7, productoNombre: 'Cemento gris 50 kg', productoCodigo: 'CEM-50', cantidad: 10, unidadCodigo: 'UND' }],
  ...extra,
} as Solicitud);

/** Invitados que pidió el solicitante: si ya no están habilitados se ven aparte y se pueden quitar. */
describe('RfqNueva', () => {
  let fixture: ComponentFixture<RfqNueva>;
  let backend: HttpTestingController;

  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const boton = (t: string) => [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.trim() === t);

  const montar = (s: Solicitud, permisos: string[] = [], proveedores: unknown[] = [
    { id: 60, razonSocial: 'Laureles', estado: 'HABILITADO', categorias: [{ id: 1, nombre: 'Construcción' }] },
  ], morosa = false) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).permisos.set(new Set(permisos));
    if (morosa) {
      TestBed.inject(SesionService).modulos.set({ estado: 'MOROSA' } as never);
    }
    fixture = TestBed.createComponent(RfqNueva);
    fixture.componentRef.setInput('solicitud', '3');
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: proveedores, pagina: 0, tamano: 100, totalElementos: proveedores.length, totalPaginas: 1 });
    backend.expectOne('/api/solicitudes/3').flush(s);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('un invitado del solicitante que ya no está habilitado sale con "Quitar" y al quitarlo pasa a automático', () => {
    montar(solicitud());
    expect(texto()).toContain('Electro Sur Ltda. no está habilitado');
    expect(texto()).toContain('1 elegidos');

    boton('Quitar')!.click();
    fixture.detectChanges();

    expect(texto()).not.toContain('no está habilitado');
    expect(texto()).toContain('Automático por categoría');
  });

  it('"Quitar todos" deja la RFQ en automático y crearla no manda invitados', () => {
    montar(solicitud({ proveedores: [{ id: 60, razonSocial: 'Laureles' }] } as Partial<Solicitud>));
    expect(texto()).not.toContain('no está habilitado');
    expect(texto()).toContain('1 elegidos');

    boton('Quitar todos')!.click();
    fixture.detectChanges();
    expect(texto()).toContain('Automático por categoría');
    expect(boton('Quitar todos')).toBeUndefined();

    boton('Crear RFQ en borrador')!.click();
    const req = backend.expectOne(r => r.method === 'POST' && r.url === '/api/rfqs');
    expect(req.request.body.datos.proveedorIds).toBeUndefined();
    req.flush({ id: 8, consecutivo: 'RFQ-000008', invitados: [{ proveedorId: 60, razonSocial: 'Laureles' }], alertas: [] });
  });

  describe('proveedores en observación (spec 059)', () => {
    const observado = { id: 61, razonSocial: 'Ferro Andes', estado: 'HABILITADO', enObservacionDesde: '2026-12-01T03:00:00',
      enObservacionMotivo: 'Dos periodos seguidos bajo el mínimo', categorias: [] };
    const lista = [{ id: 60, razonSocial: 'Laureles', estado: 'HABILITADO', categorias: [] }, observado];
    const sinElegidos = () => solicitud({ modoProveedor: 'ABIERTA', proveedores: [] } as Partial<Solicitud>);

    it('sin el permiso el observado sale marcado "En observación" y la casilla queda deshabilitada con la razón', () => {
      montar(sinElegidos(), [], lista);
      expect(texto()).toContain('En observación');
      expect(texto()).toContain('Necesitas el permiso para invitar a proveedores en observación');
      const casillas = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('.proveedor input')];
      expect(casillas.map(x => x.disabled)).toEqual([false, true]);
    });

    it('con el permiso pide la justificación (mínimo 10 caracteres) y la manda con los invitados', () => {
      montar(sinElegidos(), ['PROVEEDOR_OBSERVACION_AUTORIZAR'], lista);
      const casilla = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('.proveedor input')[1];
      expect(casilla.disabled).toBe(false);
      casilla.click();
      fixture.detectChanges();
      expect(texto()).toContain('Explica por qué se les invita');

      boton('Crear RFQ en borrador')!.click();
      backend.expectNone(r => r.method === 'POST' && r.url === '/api/rfqs');

      const comp = fixture.componentInstance as unknown as Record<string, any>;
      comp['justificacion'].set('Único que tiene el repuesto en la ciudad');
      boton('Crear RFQ en borrador')!.click();
      const req = backend.expectOne(r => r.method === 'POST' && r.url === '/api/rfqs');
      expect(req.request.body.datos.proveedorIds).toEqual([61]);
      expect(req.request.body.datos.justificacionObservacion).toBe('Único que tiene el repuesto en la ciudad');
      req.flush({ id: 8, consecutivo: 'RFQ-000008', invitados: [{ proveedorId: 61, razonSocial: 'Ferro Andes', enObservacion: true }], alertas: [] });
    });

    it('con el permiso pero la suscripción morosa (solo lectura) no puede autorizar', () => {
      montar(sinElegidos(), ['PROVEEDOR_OBSERVACION_AUTORIZAR'], lista, true);
      const casillas = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('.proveedor input')];
      expect(casillas.map(x => x.disabled)).toEqual([false, true]);
    });

    it('un observado que eligió el solicitante y el usuario sin permiso: avisa y no deja crear hasta quitarlo', () => {
      montar(solicitud({ proveedores: [{ id: 61, razonSocial: 'Ferro Andes' }] } as Partial<Solicitud>), [], lista);
      expect(texto()).toContain('Ferro Andes está en observación y no tienes permiso para invitarlo');

      boton('Crear RFQ en borrador')!.click();
      backend.expectNone(r => r.method === 'POST' && r.url === '/api/rfqs');

      boton('Quitar')!.click();
      fixture.detectChanges();
      expect(texto()).not.toContain('no tienes permiso para invitarlo');
    });
  });
});
