import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Categorias } from './categorias';

/** Spec 044: lista con conteo, alta y cambio de nombre, desactivar bloqueado con productos y solo lectura sin permiso. */
describe('Categorias (spec 044)', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<Categorias>;

  const LISTA = [
    { id: 1, nombre: 'Cables', activo: true, productosActivos: 3 },
    { id: 2, nombre: 'Pinturas', activo: true, productosActivos: 0 },
    { id: 3, nombre: 'Viejas', activo: false, productosActivos: 0 },
  ];

  /**
   * @param permisos permisos de la sesión simulada
   * @returns el componente ya con su lista cargada
   */
  const crear = (permisos: string[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => false, tienePermiso: (p: string) => permisos.includes(p),
          tieneModulo: () => true, soloLectura: () => false, empresa: signal(null) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Categorias);
    fixture.detectChanges();
    backend.expectOne('/api/categorias').flush(LISTA);
    fixture.detectChanges();
    return fixture.componentInstance as unknown as Record<string, any>;
  };

  /** @returns el texto de la pantalla */
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  beforeEach(() => TestBed.resetTestingModule());

  it('lista nombre, productos activos y estado, y el buscador filtra', () => {
    const c = crear(['CATALOGO_BASE_GESTIONAR']);
    expect(texto()).toContain('Cables');
    expect(texto()).toContain('Inactiva');
    const filas = () => (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');
    expect(filas().length).toBe(3);
    expect(filas()[0].textContent).toContain('3');
    c['texto'].set('pint');
    fixture.detectChanges();
    expect(filas().length).toBe(1);
    expect(filas()[0].textContent).toContain('Pinturas');
  });

  it('crea una categoría desde la ventana y recarga la lista', () => {
    const c = crear(['CATALOGO_BASE_GESTIONAR']);
    c['nueva']();
    fixture.detectChanges();
    expect(texto()).toContain('Nueva categoría');
    c['nombre'].set('  Herramientas ');
    c['guardar']();
    const peticion = backend.expectOne('/api/categorias');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual({ nombre: 'Herramientas' });
    peticion.flush({ id: 9, nombre: 'Herramientas', activo: true });
    backend.expectOne('/api/categorias').flush([...LISTA, { id: 9, nombre: 'Herramientas', activo: true, productosActivos: 0 }]);
    fixture.detectChanges();
    expect(c['editandoId']()).toBeNull();
    expect(texto()).toContain('Herramientas');
  });

  it('renombra una categoría con PUT y muestra el error si el nombre se repite', () => {
    const c = crear(['CATALOGO_BASE_GESTIONAR']);
    c['editar'](LISTA[1]);
    expect(c['nombre']()).toBe('Pinturas');
    c['nombre'].set('Cables');
    c['guardar']();
    const peticion = backend.expectOne('/api/categorias/2');
    expect(peticion.request.method).toBe('PUT');
    peticion.flush({ codigo: 'NOMBRE_DUPLICADO', mensaje: 'Ya existe una categoría llamada Cables' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(c['editandoId']()).toBe(2);
    expect(texto()).toContain('Ya existe una categoría llamada Cables');
  });

  it('desactivar con productos activos muestra el mensaje del servidor (409) y no cambia nada', () => {
    const c = crear(['CATALOGO_BASE_GESTIONAR']);
    c['cambiarEstado'](LISTA[0]);
    const peticion = backend.expectOne('/api/categorias/1/desactivar');
    expect(peticion.request.method).toBe('PATCH');
    peticion.flush({ codigo: 'CATEGORIA_CON_PRODUCTOS', mensaje: 'No se puede desactivar la categoría Cables: tiene 3 productos activos' },
      { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(texto()).toContain('tiene 3 productos activos');
    backend.verify();
  });

  it('activa una categoría inactiva y recarga', () => {
    const c = crear(['CATALOGO_BASE_GESTIONAR']);
    c['cambiarEstado'](LISTA[2]);
    backend.expectOne('/api/categorias/3/activar').flush({ id: 3, nombre: 'Viejas', activo: true });
    backend.expectOne('/api/categorias').flush(LISTA);
  });

  it('sin CATALOGO_BASE_GESTIONAR todo es solo lectura: sin botones ni columna de acciones', () => {
    crear([]);
    expect(texto()).toContain('Cables');
    expect(texto()).not.toContain('Nueva categoría');
    expect(texto()).not.toContain('Renombrar');
    expect(texto()).not.toContain('Desactivar');
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('thead th').length).toBe(3);
  });
});

