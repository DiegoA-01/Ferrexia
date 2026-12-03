import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { RfqLista } from './rfq-lista';

/** Spec 053: "Nueva RFQ" lo decide RFQ_GESTIONAR, no el rol COMPRADOR. */
describe('RfqLista', () => {
  let fixture: ComponentFixture<RfqLista>;
  let backend: HttpTestingController;

  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const montar = (roles: string[], permisos?: string[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 1, nombre: 'Prueba', correo: 'p@x.co', roles });
    if (permisos) {
      sesion.permisos.set(new Set(permisos));
    }
    fixture = TestBed.createComponent(RfqLista);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/rfqs').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('el Dueño (ADMIN_SISTEMA, con RFQ_GESTIONAR) ve "Nueva RFQ"', () => {
    montar(['ADMIN_SISTEMA'], ['RFQ_VER', 'RFQ_GESTIONAR']);

    expect(texto()).toContain('Nueva RFQ');
  });

  it('un rol propio con RFQ_GESTIONAR ve "Nueva RFQ"', () => {
    montar(['COMPRAS_SEDE'], ['RFQ_VER', 'RFQ_GESTIONAR']);

    expect(texto()).toContain('Nueva RFQ');
  });

  it('el rol COMPRADOR sin RFQ_GESTIONAR (quitado a mano) no ve "Nueva RFQ"', () => {
    montar(['COMPRADOR'], ['RFQ_VER']);

    expect(texto()).not.toContain('Nueva RFQ');
  });
});
