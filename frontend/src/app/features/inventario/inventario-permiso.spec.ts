import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { describe, expect, it } from 'vitest';
import { SesionService } from '../../core/sesion/sesion.service';
import { Inventario } from './inventario';

/** Los botones de escritura de productos dependen del permiso PRODUCTO_GESTIONAR, no del rol. */
describe('Inventario: permiso PRODUCTO_GESTIONAR', () => {
  /**
   * @param permisos permisos de la sesión simulada
   * @returns el HTML de la barra de acciones tras crear la pantalla
   */
  const pantalla = (permisos: string[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => false, tienePermiso: (p: string) => permisos.includes(p),
          tieneModulo: () => true, soloLectura: () => false, empresa: signal(null) } }],
    });
    const fixture = TestBed.createComponent(Inventario);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('con el permiso salen "Nuevo producto" e "Importar desde Excel"', () => {
    const html = pantalla(['PRODUCTO_GESTIONAR']).textContent ?? '';
    expect(html).toContain('Nuevo producto');
    expect(html).toContain('Importar desde Excel');
  });

  it('sin el permiso no salen', () => {
    const html = pantalla([]).textContent ?? '';
    expect(html).not.toContain('Nuevo producto');
    expect(html).not.toContain('Importar desde Excel');
  });
});
