import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Inventario } from './inventario';

/** Spec 046: eliminar productos con confirmación, 409 dentro de la ventana, panel "Eliminados" y restaurar. */
describe('Inventario: eliminar y restaurar (spec 046)', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<Inventario>;

  const PRODUCTO = { id: 5, codigo: 'CAB-01', nombre: 'Cable 12', stockTotal: 0, stockMinimo: 0, activo: true, esAgrupador: false };

  /**
   * @param permisos permisos de la sesión simulada
   * @returns el componente con su lista cargada
   */
  const crear = (permisos: string[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => false, tienePermiso: (p: string) => permisos.includes(p),
          tieneModulo: () => true, soloLectura: () => false, empresa: signal(null) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Inventario);
    fixture.detectChanges();
    backend.match(r => r.url === '/api/categorias' || r.url === '/api/reorden/sugerencias').forEach(r => r.flush([]));
    backend.expectOne(r => r.url === '/api/productos').flush({ contenido: [PRODUCTO], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    return fixture.componentInstance as unknown as Record<string, any>;
  };

  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  beforeEach(() => TestBed.resetTestingModule());

  it('"Eliminar" y "Eliminados" solo salen con PRODUCTO_GESTIONAR', () => {
    crear([]);
    expect(texto()).not.toContain('Eliminar');
    expect(texto()).not.toContain('Eliminados');
    TestBed.resetTestingModule();
    crear(['PRODUCTO_GESTIONAR']);
    expect(texto()).toContain('Eliminar');
    expect(texto()).toContain('Eliminados');
  });

  it('confirmar manda el DELETE, avisa y recarga la lista', () => {
    const c = crear(['PRODUCTO_GESTIONAR']);
    c['pedirEliminar']({ productoId: 5, codigo: 'CAB-01', nombre: 'Cable 12' });
    fixture.detectChanges();
    expect(texto()).toContain('¿Seguro deseas eliminar este producto?');
    expect(texto()).toContain('CAB-01');
    c['confirmarEliminar']();
    const peticion = backend.expectOne('/api/productos/5');
    expect(peticion.request.method).toBe('DELETE');
    peticion.flush(null, { status: 204, statusText: 'No Content' });
    backend.expectOne(r => r.url === '/api/productos').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();
    expect(c['porEliminar']()).toBeNull();
  });

  it('un 409 se muestra dentro de la ventana y no la cierra', () => {
    const c = crear(['PRODUCTO_GESTIONAR']);
    c['pedirEliminar']({ productoId: 5, codigo: 'CAB-01', nombre: 'Cable 12' });
    c['confirmarEliminar']();
    backend.expectOne('/api/productos/5').flush({ codigo: 'PRODUCTO_CON_STOCK', mensaje: 'El producto CAB-01 tiene stock' },
      { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(c['porEliminar']()).not.toBeNull();
    expect(texto()).toContain('El producto CAB-01 tiene stock');
  });

  it('un producto general avisa que se eliminan sus variantes', () => {
    const c = crear(['PRODUCTO_GESTIONAR']);
    c['pedirEliminar']({ productoId: 7, codigo: 'GEN', nombre: 'General', esAgrupador: true });
    fixture.detectChanges();
    expect(texto()).toContain('También se eliminan sus variantes');
  });

  it('el panel Eliminados lista y restaurar manda el POST; un 409 queda como aviso', () => {
    const c = crear(['PRODUCTO_GESTIONAR']);
    c['abrir']('eliminados');
    const eliminado = { id: 8, codigo: 'VIEJO', nombre: 'Producto viejo', eliminadoEn: '2026-12-01T10:00:00', eliminadoPor: 'Ana' };
    const lista = backend.expectOne(r => r.url === '/api/productos' && r.params.get('eliminados') === 'true');
    lista.flush({ contenido: [eliminado], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    expect(texto()).toContain('Producto viejo');
    expect(texto()).toContain('Ana');

    c['restaurar'](eliminado);
    const peticion = backend.expectOne('/api/productos/8/restaurar');
    expect(peticion.request.method).toBe('POST');
    peticion.flush({ codigo: 'CODIGO_EN_USO', mensaje: 'El código VIEJO ya lo usa otro producto' }, { status: 409, statusText: 'Conflict' });
    backend.verify();
  });
});
