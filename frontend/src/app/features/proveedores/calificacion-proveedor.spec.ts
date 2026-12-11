import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { CalificacionProveedor } from './calificacion-proveedor';

/** Guardar un plan: el servidor reemplaza todo, así que "Sin responsable" debe viajar como null. */
describe('CalificacionProveedor', () => {
  let fixture: ComponentFixture<CalificacionProveedor>;
  let backend: HttpTestingController;

  const plan = { id: 7, estado: 'ABIERTO', accion: 'Capacitar', fechaCompromiso: '2027-01-15', responsableUsuarioId: 5 };

  const montar = (permisos: string[], usuarios: unknown[]) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).permisos.set(new Set(permisos));
    fixture = TestBed.createComponent(CalificacionProveedor);
    fixture.componentRef.setInput('proveedor', { id: 40, razonSocial: 'Tech SAS' });
    fixture.detectChanges();
    backend.expectOne('/api/proveedores/40/periodos').flush([]);
    backend.expectOne(r => r.url === '/api/proveedores/40/planes-mejora').flush({ contenido: [plan], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url.startsWith('/api/proveedores/40/revisiones')).flush({ contenido: [], pagina: 0, tamano: 10, totalElementos: 0, totalPaginas: 0 });
    backend.expectOne('/api/proveedores/calificacion/calendario').flush([]);
    if (permisos.includes('USUARIO_VER')) {
      backend.expectOne(r => r.url === '/api/usuarios').flush({ contenido: usuarios, pagina: 0, tamano: 100, totalElementos: usuarios.length, totalPaginas: 1 });
    }
    fixture.detectChanges();
  };

  const comp = () => fixture.componentInstance as unknown as Record<string, any>;

  afterEach(() => backend.verify());

  it('"Sin responsable" manda null para quitarlo', () => {
    montar(['USUARIO_VER'], [{ id: 5, nombreCompleto: 'Ana' }]);
    comp()['editar'](plan);
    comp()['responsable'].set(null);

    comp()['guardarPlan'](plan);

    const req = backend.expectOne(r => r.method === 'PUT' && r.url === '/api/proveedores/40/planes-mejora/7');
    expect(req.request.body.responsableUsuarioId).toBeNull();
    req.flush(plan);
    backend.match(() => true);
  });

  it('sin poder elegir (sin lista de usuarios) reenvía el responsable actual', () => {
    montar([], []);
    comp()['editar'](plan);

    comp()['guardarPlan'](plan);

    const req = backend.expectOne(r => r.method === 'PUT' && r.url === '/api/proveedores/40/planes-mejora/7');
    expect(req.request.body.responsableUsuarioId).toBe(5);
    req.flush(plan);
    backend.match(() => true);
  });
});
