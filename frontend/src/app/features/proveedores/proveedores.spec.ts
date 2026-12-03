import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Proveedor } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { Proveedores } from './proveedores';

const proveedor = (extra: Partial<Proveedor> = {}): Proveedor => ({
  id: 9, razonSocial: 'Eléctricos del Norte', nit: '900123', correoContacto: 'ventas@norte.co', telefono: '3001234567', estado: 'HABILITADO', scoreActual: 87.5,
  categorias: [{ id: 2, nombre: 'Eléctrico', activo: true }], creadoEn: '2026-10-01T10:00:00', ...extra,
});
const paginaEval = { contenido: [{ id: 1, ordenCompraId: 5, puntualidad: 90, cumplimientoCantidad: 100, calidad: 80, precio: 85, score: 88, creadoEn: '2026-11-10T10:00:00' }], pagina: 0, tamano: 10, totalElementos: 1, totalPaginas: 1 };

describe('Proveedores', () => {
  let fixture: ComponentFixture<Proveedores>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const montar = (roles: string[], p: Proveedor = proveedor(), permisos?: string[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Compras', correo: 'c@x.co', roles });
    if (permisos) {
      TestBed.inject(SesionService).permisos.set(new Set(permisos));
    }
    fixture = TestBed.createComponent(Proveedores);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/categorias').flush([{ id: 2, nombre: 'Eléctrico', activo: true }, { id: 3, nombre: 'Ferretería', activo: true }]);
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [p], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    c()['abrir'](p);
    backend.expectOne('/api/proveedores/9').flush(p);
    backend.expectOne(r => r.url === '/api/proveedores/9/evaluaciones').flush(paginaEval);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('muestra la ficha con su score y sus calificaciones', () => {
    montar(['ADMIN_COMPRAS']);

    expect(texto()).toContain('Eléctricos del Norte');
    expect(texto()).toContain('Calificaciones');
    expect(texto()).toContain('Suspender');
  });

  it('suspender exige un motivo y lo manda; un suspendido se puede volver a habilitar', () => {
    montar(['ADMIN_COMPRAS']);
    c()['motivoPara'].set('suspender');
    c()['motivo'].set('no');
    c()['confirmarMotivo']();
    backend.expectNone('/api/proveedores/9/suspender');

    c()['motivo'].set('Incumplió dos entregas');
    c()['confirmarMotivo']();
    const p = backend.expectOne('/api/proveedores/9/suspender');
    expect(p.request.body).toEqual({ motivo: 'Incumplió dos entregas' });
    p.flush(proveedor({ estado: 'SUSPENDIDO' }));
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();

    expect(texto()).toContain('Volver a habilitar');
  });

  it('editar manda contacto y categorías; exige al menos una categoría', () => {
    montar(['ADMIN_COMPRAS']);
    c()['editar']();
    c()['telefono'].set('3109998888');
    c()['alternarCategoria'](3);
    c()['guardar']();

    const p = backend.expectOne('/api/proveedores/9');
    expect(p.request.method).toBe('PUT');
    expect(p.request.body).toEqual({ correoContacto: 'ventas@norte.co', telefono: '3109998888', direccion: undefined, categoriaIds: [2, 3] });
    p.flush(proveedor({ telefono: '3109998888' }));
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 });

    c()['editar']();
    c()['categoriaIds'].set([]);
    c()['guardar']();
    backend.expectNone('/api/proveedores/9');
  });

  describe('eliminar y restaurar (spec 046)', () => {
    /** @param permisos permisos de la sesión; monta la pantalla y abre la ficha del proveedor 9 */
    const conPermisos = (permisos: string[]) => {
      montar(['ADMIN_COMPRAS']);
      TestBed.inject(SesionService).permisos.set(new Set(permisos));
      fixture.detectChanges();
    };

    it('"Eliminar" y la pastilla "Eliminados" solo salen con PROVEEDOR_GESTIONAR', () => {
      conPermisos([]);
      expect(texto()).not.toContain('Eliminar');
      expect(texto()).not.toContain('Eliminados');
      TestBed.inject(SesionService).permisos.set(new Set(['PROVEEDOR_GESTIONAR']));
      fixture.detectChanges();
      expect(texto()).toContain('Eliminar');
      expect(texto()).toContain('Eliminados');
    });

    it('confirmar manda el DELETE y recarga; un 409 queda dentro de la ventana', () => {
      conPermisos(['PROVEEDOR_GESTIONAR']);
      c()['pedirEliminar'](proveedor());
      fixture.detectChanges();
      expect(texto()).toContain('¿Seguro deseas eliminar este proveedor?');
      c()['confirmarEliminar']();
      const rechazo = backend.expectOne('/api/proveedores/9');
      expect(rechazo.request.method).toBe('DELETE');
      rechazo.flush({ codigo: 'PROVEEDOR_CON_DOCUMENTOS_ABIERTOS', mensaje: 'Tiene la orden OC-0007 por recibir' }, { status: 409, statusText: 'Conflict' });
      fixture.detectChanges();
      expect(c()['porEliminar']()).not.toBeNull();
      expect(texto()).toContain('Tiene la orden OC-0007 por recibir');

      c()['confirmarEliminar']();
      backend.expectOne('/api/proveedores/9').flush(null, { status: 204, statusText: 'No Content' });
      backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 });
      expect(c()['porEliminar']()).toBeNull();
    });

    it('la pastilla Eliminados lista los eliminados con "Restaurar"', () => {
      conPermisos(['PROVEEDOR_GESTIONAR']);
      c()['filtrar']('ELIMINADOS');
      const eliminado = proveedor({ id: 4, razonSocial: 'Viejo SAS', eliminadoEn: '2026-12-01T10:00:00', eliminadoPor: 'Ana' });
      backend.expectOne(r => r.url === '/api/proveedores' && r.params.get('eliminados') === 'true')
        .flush({ contenido: [eliminado], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
      fixture.detectChanges();
      expect(texto()).toContain('Viejo SAS');
      expect(texto()).toContain('Restaurar');

      c()['restaurar'](eliminado);
      const peticion = backend.expectOne('/api/proveedores/4/restaurar');
      expect(peticion.request.method).toBe('POST');
      peticion.flush({ codigo: 'NIT_EN_USO', mensaje: 'El NIT ya lo usa otro proveedor' }, { status: 409, statusText: 'Conflict' });
    });
  });

  describe('ventanas de vidrio', () => {
    const dialogos = () => (fixture.nativeElement as HTMLElement).querySelectorAll('[role="dialog"]');
    const boton = (t: string) => [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.includes(t))!;

    it('la ficha se abre en una ventana con el nombre como título y Cerrar la cierra', () => {
      montar(['ADMIN_COMPRAS']);
      expect(dialogos().length).toBe(1);
      expect(dialogos()[0].querySelector('h2')?.textContent).toContain('Eléctricos del Norte');
      boton('Cerrar').click();
      fixture.detectChanges();
      expect(dialogos().length).toBe(0);
      expect(c()['detalle']()).toBeNull();
    });

    it('"Nuevo proveedor" solo abre (no alterna) y Cancelar cierra', () => {
      montar(['ADMIN_COMPRAS'], proveedor(), ['PROVEEDOR_GESTIONAR']);
      c()['detalle'].set(null);
      fixture.detectChanges();
      const nuevo = boton('Nuevo proveedor');
      nuevo.click();
      nuevo.click();
      fixture.detectChanges();
      expect(dialogos().length).toBe(1);
      expect(dialogos()[0].querySelector('h2')?.textContent).toContain('Nuevo proveedor');
      boton('Cancelar').click();
      fixture.detectChanges();
      expect(dialogos().length).toBe(0);
    });

    it('el alta trae las categorías con "Marcar todas" y "Desmarcar todas" y las manda al crear', () => {
      montar(['ADMIN_COMPRAS'], proveedor(), ['PROVEEDOR_GESTIONAR']);
      c()['detalle'].set(null);
      fixture.detectChanges();
      boton('Nuevo proveedor').click();
      fixture.detectChanges();
      const casillas = () => [...dialogos()[0].querySelectorAll<HTMLInputElement>('fieldset input[type="checkbox"]')];
      expect(casillas().length).toBe(2);
      expect(texto()).toContain('Sin categorías no le llegan invitaciones');

      boton('Marcar todas').click();
      fixture.detectChanges();
      expect(casillas().every(x => x.checked)).toBe(true);
      expect(texto()).toContain('2 de 2 marcadas');
      expect(boton('Marcar todas').disabled).toBe(true);

      boton('Desmarcar todas').click();
      fixture.detectChanges();
      expect(casillas().some(x => x.checked)).toBe(false);

      casillas()[1].click();   // a mano: solo Ferretería
      c()['nuevoNombre'].set('Cementos del Sur');
      fixture.detectChanges();
      boton('Crear proveedor').click();
      const alta = backend.expectOne(r => r.method === 'POST' && r.url === '/api/proveedores');
      expect(alta.request.body).toEqual(expect.objectContaining({ razonSocial: 'Cementos del Sur', categoriaIds: [3] }));
      const creado = proveedor({ id: 9, razonSocial: 'Cementos del Sur' });
      alta.flush(creado);
      backend.expectOne(r => r.method === 'GET' && r.url === '/api/proveedores').flush({ contenido: [creado], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
      backend.expectOne('/api/proveedores/9').flush(creado);
      backend.expectOne(r => r.url === '/api/proveedores/9/evaluaciones').flush(paginaEval);
      expect(c()['categoriaIds']()).toEqual([]);
    });

    it('"Marcar todas" también sirve al editar las categorías', () => {
      montar(['ADMIN_COMPRAS'], proveedor(), ['PROVEEDOR_GESTIONAR']);
      boton('Editar datos').click();
      fixture.detectChanges();
      boton('Marcar todas').click();
      fixture.detectChanges();
      expect(c()['categoriaIds']()).toEqual([2, 3]);
    });

    it('"Eliminar" desde la ficha cierra la ficha y deja una sola ventana', () => {
      montar(['ADMIN_COMPRAS'], proveedor(), ['PROVEEDOR_GESTIONAR']);
      boton('Eliminar').click();
      fixture.detectChanges();
      expect(dialogos().length).toBe(1);
      expect(dialogos()[0].querySelector('h2')?.textContent).toContain('Eliminar proveedor');
      expect(c()['detalle']()).toBeNull();
      boton('Cancelar').click();
      fixture.detectChanges();
      expect(dialogos().length).toBe(0);
    });
  });

  it('el comprador consulta la ficha pero no ve los botones de cambio', () => {
    montar(['COMPRADOR']);

    expect(texto()).toContain('Calificaciones');
    expect(texto()).not.toContain('Suspender');
    expect(texto()).not.toContain('Editar datos');
  });

  describe('spec 053: los botones los decide el permiso, no el nombre del rol', () => {
    it('el Dueño (ADMIN_SISTEMA, con PROVEEDOR_GESTIONAR) ve "Editar datos" y "Suspender"', () => {
      montar(['ADMIN_SISTEMA'], proveedor(), ['PROVEEDOR_VER', 'PROVEEDOR_GESTIONAR']);

      expect(texto()).toContain('Editar datos');
      expect(texto()).toContain('Suspender');
    });

    it('un rol propio con PROVEEDOR_GESTIONAR ve los botones; sin el permiso no', () => {
      montar(['COMPRAS_SEDE'], proveedor(), ['PROVEEDOR_VER', 'PROVEEDOR_GESTIONAR']);
      expect(texto()).toContain('Editar datos');
      backend.verify();

      TestBed.resetTestingModule();
      montar(['ADMIN_COMPRAS'], proveedor(), ['PROVEEDOR_VER']);
      expect(texto()).not.toContain('Editar datos');
      expect(texto()).not.toContain('Suspender');
    });
  });
});
