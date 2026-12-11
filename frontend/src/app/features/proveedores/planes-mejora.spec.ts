import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { PlanesMejora } from './planes-mejora';

const pagina = { contenido: [
  { id: 1, proveedorId: 9, proveedorRazonSocial: 'Ferro Andes', hallazgo: 'Puntaje de nov: 60 (mínimo 70)', aMejorar: 'Puntualidad 40', estado: 'ABIERTO', creadoEn: '2026-12-01T03:15:00' },
], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 };

/** Spec 059: bandeja de planes de mejora y "Procesar el mes anterior" (solo con PLAN_MEJORA_GESTIONAR). */
describe('PlanesMejora', () => {
  let fixture: ComponentFixture<PlanesMejora>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const montar = (permisos: string[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).permisos.set(new Set(permisos));
    fixture = TestBed.createComponent(PlanesMejora);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/proveedores/calificacion/planes').flush(pagina);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('muestra los planes con su proveedor y su estado; sin permiso no ofrece procesar', () => {
    montar(['PROVEEDOR_VER']);
    expect(texto()).toContain('Ferro Andes');
    expect(texto()).toContain('Puntualidad 40');
    expect(texto()).toContain('Abierto');
    expect(texto()).not.toContain('Procesar el mes anterior');
  });

  it('filtrar por estado pide solo ese estado', () => {
    montar(['PROVEEDOR_VER']);
    c()['filtrar']('EN_CURSO');
    const r = backend.expectOne(q => q.url === '/api/proveedores/calificacion/planes');
    expect(r.request.params.get('estado')).toBe('EN_CURSO');
    r.flush({ ...pagina, contenido: [] });
  });

  it('procesar el mes anterior muestra lo que hizo el servidor y recarga la bandeja', () => {
    montar(['PROVEEDOR_VER', 'PLAN_MEJORA_GESTIONAR']);
    expect(texto()).toContain('Procesar el mes anterior');

    c()['procesar']();
    backend.expectOne('/api/proveedores/calificacion/periodos/procesar').flush(
      { periodo: '2026-11', proveedores: 4, bajoMinimo: 2, planesAbiertos: 2, marcadosEnObservacion: 1, observacionesQuitadas: 0 });
    backend.expectOne(r => r.url === '/api/proveedores/calificacion/planes').flush(pagina);
    fixture.detectChanges();

    expect(texto()).toContain('Periodo 2026-11 procesado');
    expect(texto()).toContain('2 planes abiertos');
    expect(texto()).toContain('1 puestos en observación');
  });
});
