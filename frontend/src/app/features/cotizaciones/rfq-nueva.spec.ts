import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Solicitud } from '../../core/api/modelos';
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

  const montar = (s: Solicitud) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RfqNueva);
    fixture.componentRef.setInput('solicitud', '3');
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [
      { id: 60, razonSocial: 'Laureles', estado: 'HABILITADO', categorias: [{ id: 1, nombre: 'Construcción' }] },
    ], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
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
});
