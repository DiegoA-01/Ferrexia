import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Perfil } from './perfil';

/** Mi perfil (spec 065): el rol del dueño se muestra como "Dueño". */
describe('Perfil: rol del dueño', () => {
  let backend: HttpTestingController;

  const montar = (dueno: boolean) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Perfil);
    fixture.detectChanges();
    backend.expectOne('/api/perfil').flush({ id: 7, nombreCompleto: 'Diana', correo: 'd@x.co', activo: true, roles: ['ADMIN_SISTEMA'], dueno });
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelector('.roles')?.textContent ?? '';
  };

  afterEach(() => backend.verify());

  it('al dueño le dice "Dueño"', () => {
    const roles = montar(true);
    expect(roles).toContain('Dueño');
    expect(roles).not.toContain('Administrador');
  });

  it('a un administrador normal le sigue diciendo "Administrador"', () => {
    const roles = montar(false);
    expect(roles).toContain('Administrador');
    expect(roles).not.toContain('Dueño');
  });
});
