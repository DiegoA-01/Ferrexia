import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../sesion/sesion.service';
import { EtiquetaCuadranteComponente, EtiquetasCuadrante } from './etiqueta-cuadrante';

describe('Etiqueta de cuadrante', () => {
  let backend: HttpTestingController;

  const usuario = signal<{ id: number } | null>({ id: 1 });

  const crear = (permisos: string[]) => {
    usuario.set({ id: 1 });
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { usuario, tienePermiso: (p: string) => permisos.includes(p) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    const servicio = TestBed.inject(EtiquetasCuadrante);
    TestBed.tick();
    return servicio;
  };

  afterEach(() => backend.verify());

  it('sin KRALJIC_VER no llama a la API y no falla', () => {
    const etiquetas = crear([]);
    etiquetas.cargar([1, 2, 3]);
    backend.expectNone(r => r.url.includes('/etiquetas'));
    expect(etiquetas.porProducto().size).toBe(0);
  });

  it('con KRALJIC_VER pide en una sola llamada los productos nuevos y no repite los ya pedidos', () => {
    const etiquetas = crear(['KRALJIC_VER']);
    etiquetas.cargar([1, 2, 2, undefined]);
    const req = backend.expectOne(r => r.url === '/api/compras/clasificacion/etiquetas');
    expect(req.request.params.get('productoIds')).toBe('1,2');
    req.flush([{ productoId: 1, cuadrante: 'ESTRATEGICO', nombre: 'Estratégico', manual: false, provisional: false, fuenteUnica: true }]);
    expect(etiquetas.porProducto().get(1)?.fuenteUnica).toBe(true);

    etiquetas.cargar([1, 2]);
    backend.expectNone(r => r.url.includes('/etiquetas'));
    etiquetas.cargar([3]);
    expect(backend.expectOne(r => r.url.includes('/etiquetas')).request.params.get('productoIds')).toBe('3');
  });

  it('al cambiar el usuario de la sesión vacía la caché y vuelve a pedir', () => {
    const etiquetas = crear(['KRALJIC_VER']);
    etiquetas.cargar([1]);
    backend.expectOne(r => r.url.includes('/etiquetas')).flush([
      { productoId: 1, cuadrante: 'RUTINARIO', nombre: 'Rutinario', manual: false, provisional: false, fuenteUnica: false }]);
    expect(etiquetas.porProducto().size).toBe(1);

    usuario.set({ id: 2 });
    TestBed.tick();
    expect(etiquetas.porProducto().size).toBe(0);
    etiquetas.cargar([1]);
    backend.expectOne(r => r.url.includes('/etiquetas')).flush([]);
  });

  it('el componente no muestra la etiqueta si la sesión no tiene KRALJIC_VER', () => {
    const etiquetas = crear(['KRALJIC_VER']);
    etiquetas.cargar([1]);
    backend.expectOne(r => r.url.includes('/etiquetas')).flush([
      { productoId: 1, cuadrante: 'ESTRATEGICO', nombre: 'Estratégico', manual: false, provisional: false, fuenteUnica: true }]);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { usuario, tienePermiso: () => false } }],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(EtiquetaCuadranteComponente);
    fixture.componentRef.setInput('productoId', 1);
    TestBed.inject(EtiquetasCuadrante).porProducto();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('');
  });
});
