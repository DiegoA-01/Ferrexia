import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Proveedor } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { CalificacionProveedor } from './calificacion-proveedor';
import { Proveedores } from './proveedores';

const observado = (extra: Partial<Proveedor> = {}): Proveedor => ({
  id: 9, razonSocial: 'Eléctricos del Norte', estado: 'HABILITADO', scoreActual: 61, categorias: [], creadoEn: '2026-10-01T10:00:00',
  enObservacionDesde: '2026-12-01T03:15:00', enObservacionMotivo: 'Dos periodos seguidos bajo el mínimo: oct 62, nov 58', ...extra,
});
const vacia = { contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 };

/** Spec 059: chip "En observación", quitar con motivo y pestaña "Calificación" de la ficha del proveedor. */
describe('Proveedores: calificación (spec 059)', () => {
  let fixture: ComponentFixture<Proveedores>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;
  const texto = () => html().textContent ?? '';

  const montar = (permisos: string[], p: Proveedor = observado()) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 3, nombre: 'Compras', correo: 'c@x.co', roles: ['ADMIN_COMPRAS'] });
    sesion.permisos.set(new Set(permisos));
    fixture = TestBed.createComponent(Proveedores);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/categorias').flush([]);
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [p], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    c()['abrir'](p);
    backend.expectOne('/api/proveedores/9').flush(p);
    backend.expectOne(r => r.url === '/api/proveedores/9/evaluaciones').flush(vacia);
    fixture.detectChanges();
  };

  /** Responde lo que pide la pestaña al abrirse. */
  const abrirPestana = () => {
    c()['pestana'].set('calificacion');
    fixture.detectChanges();
    backend.expectOne('/api/proveedores/9/periodos').flush([
      { id: 1, periodo: '2026-10-01', puntaje: 62, evaluaciones: 3, minimo: 70, bajoMinimo: true },
      { id: 2, periodo: '2026-11-01', puntaje: 58.5, evaluaciones: 2, minimo: 70, bajoMinimo: true },
    ]);
    backend.expectOne(r => r.url === '/api/proveedores/9/planes-mejora').flush({ contenido: [
      { id: 4, proveedorId: 9, hallazgo: 'Puntaje de nov: 58,5', aMejorar: 'Puntualidad 40', accion: 'Reunión semanal', fechaCompromiso: '2027-01-10', estado: 'ABIERTO', creadoEn: '2026-12-01T03:15:00' },
    ], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/proveedores/9/revisiones').flush(vacia);
    backend.expectOne('/api/proveedores/calificacion/calendario').flush([
      { proveedorId: 9, razonSocial: 'Eléctricos del Norte', cuadrante: 'ESTRATEGICO', frecuenciaMeses: 1, proxima: '2026-12-01', pendiente: true },
    ]);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('un proveedor en observación muestra el chip con su motivo; sin permiso no puede quitarla', () => {
    montar(['PROVEEDOR_VER']);
    expect(texto()).toContain('En observación desde');
    expect(texto()).toContain('Dos periodos seguidos bajo el mínimo');
    expect(html().querySelector('#form-observacion')).toBeNull();
    expect([...html().querySelectorAll('button')].some(b => b.textContent?.trim() === 'Quitar')).toBe(false);
  });

  it('quitar la observación exige 10 caracteres de motivo y vuelve a pedir la ficha', () => {
    montar(['PROVEEDOR_VER', 'PLAN_MEJORA_GESTIONAR']);
    c()['quitandoObservacion'].set(true);
    c()['motivoObservacion'].set('corto');
    c()['quitarObservacion']();
    backend.expectNone('/api/proveedores/9/observacion/quitar');

    c()['motivoObservacion'].set('Cumplió el plan de mejora');
    c()['quitarObservacion']();
    const r = backend.expectOne('/api/proveedores/9/observacion/quitar');
    expect(r.request.body).toEqual({ motivo: 'Cumplió el plan de mejora' });
    r.flush(null);
    backend.expectOne('/api/proveedores/9').flush(observado({ enObservacionDesde: undefined, enObservacionMotivo: undefined }));
    backend.expectOne(r2 => r2.url === '/api/proveedores').flush({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();

    expect(texto()).not.toContain('En observación desde');
  });

  it('sin PROVEEDOR_VER no hay pestaña Calificación', () => {
    montar([]);
    expect(texto()).not.toContain('Calificación');
  });

  it('la pestaña Calificación muestra los meses, el plan y el cuadrante; el puntaje viene del servidor', () => {
    montar(['PROVEEDOR_VER']);
    expect(texto()).toContain('Calificación');
    abrirPestana();

    expect(texto()).toContain('oct 2026');
    expect(texto()).toContain('58,5');
    expect(texto()).toContain('Bajo el mínimo');
    expect(texto()).toContain('Puntualidad 40');
    expect(texto()).toContain('Estratégico');
    expect(texto()).toContain('Pendiente');
    // sin PLAN_MEJORA_GESTIONAR no hay acciones
    expect(texto()).not.toContain('Comunicar al proveedor');
    expect(texto()).not.toContain('Registrar revisión');
  });

  it('con PLAN_MEJORA_GESTIONAR muestra la vista de lo que recibirá el proveedor antes de comunicar, y no incluye el mínimo', () => {
    montar(['PROVEEDOR_VER', 'PLAN_MEJORA_GESTIONAR']);
    abrirPestana();
    const pestana = html().querySelector('sc-calificacion-proveedor') as HTMLElement;
    const boton = [...pestana.querySelectorAll('button')].find(b => b.textContent?.trim() === 'Comunicar al proveedor')!;
    boton.click();
    fixture.detectChanges();

    expect(texto()).toContain('Esto es lo que recibirá el proveedor');
    expect(texto()).toContain('Qué mejorar: Puntualidad 40');
    expect(texto()).not.toContain('mínimo 70');

    [...pestana.querySelectorAll('button')].find(b => b.textContent?.trim() === 'Enviar al proveedor')!.click();
    backend.expectOne('/api/proveedores/9/planes-mejora/4/comunicar').flush({ id: 4, estado: 'EN_CURSO' });
    backend.expectOne(r => r.url === '/api/proveedores/9/planes-mejora').flush(vacia);
  });

  it('la revisión ofrece percepción solo en cuadrante crítico y la manda', () => {
    montar(['PROVEEDOR_VER', 'PLAN_MEJORA_GESTIONAR']);
    abrirPestana();
    expect(html().querySelector('#percepcion')).not.toBeNull();

    const pestana = fixture.debugElement.query(By.directive(CalificacionProveedor)).componentInstance as unknown as Record<string, any>;
    pestana['nota'].set('Reunión de seguimiento');
    pestana['percepcion'].set('DESARROLLO');
    pestana['revisar']();
    const r = backend.expectOne('/api/proveedores/9/revisiones');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ nota: 'Reunión de seguimiento', percepcion: 'DESARROLLO' });
    r.flush({ id: 1 });
    backend.expectOne(q => q.url === '/api/proveedores/9/revisiones').flush(vacia);
    backend.expectOne('/api/proveedores/calificacion/calendario').flush([]);
    // la ficha vuelve a pedirse porque la percepción vive en el proveedor
    backend.expectOne('/api/proveedores/9').flush(observado());
  });

  it('en un cuadrante no crítico no hay percepción', () => {
    montar(['PROVEEDOR_VER', 'PLAN_MEJORA_GESTIONAR']);
    c()['pestana'].set('calificacion');
    fixture.detectChanges();
    backend.expectOne('/api/proveedores/9/periodos').flush([]);
    backend.expectOne(r => r.url === '/api/proveedores/9/planes-mejora').flush(vacia);
    backend.expectOne(r => r.url === '/api/proveedores/9/revisiones').flush(vacia);
    backend.expectOne('/api/proveedores/calificacion/calendario').flush([
      { proveedorId: 9, razonSocial: 'Eléctricos del Norte', cuadrante: 'RUTINARIO', frecuenciaMeses: 6, proxima: '2027-06-01', pendiente: false },
    ]);
    fixture.detectChanges();

    expect(html().querySelector('#percepcion')).toBeNull();
    expect(html().querySelector('#nota-rev')).not.toBeNull();
  });
});
