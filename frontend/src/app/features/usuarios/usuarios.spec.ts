import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Usuarios } from './usuarios';

/** Ficha de permisos en ventana flotante con interruptores (spec 022). */
describe('Usuarios: ventana de permisos con interruptores', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<Usuarios>;

  const FICHA = [
    { codigo: 'CAJA_VER', nombre: 'Ver cajas', modulo: 'CAJA', delRol: true, efectivo: true, ajuste: null },
    { codigo: 'CAJA_ABRIR', nombre: 'Abrir turno', modulo: 'CAJA', delRol: false, efectivo: false, ajuste: null },
  ];

  /** @param propio si la sesión es la misma persona de la ficha */
  const abrir = (propio = false) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => true, tieneModulo: () => false, tienePermiso: () => false,
          soloLectura: () => false, empresa: signal(null), usuario: signal({ id: propio ? 5 : 99 }) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Usuarios);
    fixture.detectChanges();
    backend.match(() => true).forEach(r => r.flush(r.request.url.includes('/api/usuarios') && !r.request.url.includes('roles') ? { contenido: [] } : []));
    (fixture.componentInstance as unknown as Record<string, any>)['abrirPermisos']({ id: 5, nombreCompleto: 'Pedro', roles: ['CAJERO'] });
    backend.expectOne('/api/usuarios/5/permisos').flush(FICHA);
    fixture.detectChanges();
  };

  const interruptor = (nombre: string) => {
    const el = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button[role="switch"]')]
      .find(b => document.getElementById(b.getAttribute('aria-labelledby')!)?.textContent?.trim() === nombre);
    return el!;
  };

  /** @param nombre permiso; pulsa su interruptor, guarda y devuelve el cuerpo enviado */
  const cambiarYGuardar = (nombre: string) => {
    interruptor(nombre).click();
    fixture.detectChanges();
    const guardar = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')]
      .find(b => b.textContent?.includes('Guardar permisos'))!;
    guardar.click();
    const r = backend.expectOne('/api/usuarios/5/permisos');
    r.flush(FICHA);
    return r.request.body.ajustes as { permiso: string; concedido: boolean }[];
  };

  afterEach(() => backend.verify());

  it('Permisos abre una ventana con role="dialog" y sus interruptores', () => {
    abrir();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="dialog"]')).toBeTruthy();
    expect(el.textContent).toContain('Permisos de Pedro');
    expect(interruptor('Ver cajas').getAttribute('aria-checked')).toBe('true');
    expect(interruptor('Abrir turno').getAttribute('aria-checked')).toBe('false');
    expect(el.textContent).toContain('Por su rol');
    expect(el.textContent).toContain('Su rol no lo da');
  });

  it('apagado a encendido envía "sumar" cuando el rol no lo da', () => {
    abrir();
    expect(cambiarYGuardar('Abrir turno')).toEqual([{ permiso: 'CAJA_ABRIR', concedido: true }]);
  });

  it('encendido a apagado envía "quitar" cuando el rol lo da', () => {
    abrir();
    expect(cambiarYGuardar('Ver cajas')).toEqual([{ permiso: 'CAJA_VER', concedido: false }]);
  });

  it('volver al estado del rol elimina el ajuste', () => {
    abrir();
    interruptor('Abrir turno').click();
    fixture.detectChanges();
    expect(interruptor('Abrir turno').getAttribute('aria-checked')).toBe('true');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Sumado a mano');
    interruptor('Abrir turno').click();
    fixture.detectChanges();
    expect(interruptor('Abrir turno').getAttribute('aria-checked')).toBe('false');
    const guardar = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')]
      .find(b => b.textContent?.includes('Guardar permisos'))!;
    guardar.click();
    const r = backend.expectOne('/api/usuarios/5/permisos');
    expect(r.request.body.ajustes).toEqual([]);
    r.flush(FICHA);
  });

  const todos = (modulo: string) => (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(`#grupo-todos-${modulo} + button`)!;

  const guardarYLeer = () => {
    const guardar = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')]
      .find(b => b.textContent?.includes('Guardar permisos'))!;
    guardar.click();
    const r = backend.expectOne('/api/usuarios/5/permisos');
    r.flush(FICHA);
    return r.request.body.ajustes as { permiso: string; concedido: boolean }[];
  };

  it('"Todos" concede lo que el rol no da y no repite lo que ya trae; al repetirlo quita todo', () => {
    abrir();
    // CAJA_VER lo da el rol y CAJA_ABRIR no: estado intermedio
    expect(todos('CAJA').getAttribute('aria-checked')).toBe('mixed');
    todos('CAJA').click();
    fixture.detectChanges();
    expect(todos('CAJA').getAttribute('aria-checked')).toBe('true');
    expect(interruptor('Abrir turno').getAttribute('aria-checked')).toBe('true');
    expect(interruptor('Ver cajas').getAttribute('aria-checked')).toBe('true');

    todos('CAJA').click();
    fixture.detectChanges();
    expect(todos('CAJA').getAttribute('aria-checked')).toBe('false');
    expect(interruptor('Ver cajas').getAttribute('aria-checked')).toBe('false');
    expect(interruptor('Abrir turno').getAttribute('aria-checked')).toBe('false');
    // el del rol se quita y el que el rol no daba queda como el rol
    expect(guardarYLeer()).toEqual([{ permiso: 'CAJA_VER', concedido: false }]);
  });

  it('"Todos" devuelve los permisos que el rol traía y se habían quitado a mano', () => {
    abrir();
    interruptor('Ver cajas').click();
    fixture.detectChanges();
    expect(todos('CAJA').getAttribute('aria-checked')).toBe('false');
    todos('CAJA').click();
    fixture.detectChanges();
    expect(interruptor('Ver cajas').getAttribute('aria-checked')).toBe('true');
    expect(guardarYLeer()).toEqual([{ permiso: 'CAJA_ABRIR', concedido: true }]);
  });

  it('en la ficha de la propia sesión "Todos" queda deshabilitado', () => {
    abrir(true);
    expect(todos('CAJA').disabled).toBe(true);
  });

  it('en la ficha de la propia sesión los interruptores quedan deshabilitados', () => {
    abrir(true);
    expect(interruptor('Ver cajas').disabled).toBe(true);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('tus propios permisos');
  });
});

/** Centro de costo solo para quien puede hacer solicitudes (SOLICITUD_GESTIONAR), con General por defecto (spec 063). */
describe('Usuarios: centro de costo', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<Usuarios>;

  const ROLES = [
    { codigo: 'SOLICITANTE', nombre: 'Solicitante', permisos: ['SOLICITUD_GESTIONAR'] },
    { codigo: 'COMPRADOR', nombre: 'Comprador', permisos: ['SOLICITUD_GESTIONAR', 'RFQ_GESTIONAR'] },
    { codigo: 'CAJERO', nombre: 'Cajero', permisos: ['CAJA_VER'] },
  ];
  const CENTROS = [
    { id: 1, codigo: 'GEN', nombre: 'General', activo: true, sistema: true },
    { id: 3, codigo: 'OBR', nombre: 'Obras', activo: true, sistema: false },
  ];
  const campoCentro = () => (fixture.nativeElement as HTMLElement).querySelector<HTMLSelectElement>('#cc');

  /** @param lista usuarios que devuelve la tabla */
  const montar = (lista: object[] = []) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tieneRol: () => true, tieneModulo: () => false, tienePermiso: () => false,
          soloLectura: () => false, empresa: signal(null), usuario: signal({ id: 99 }) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Usuarios);
    fixture.detectChanges();
    backend.match(() => true).forEach(r => {
      const u = r.request.url;
      r.flush(u.endsWith('/api/roles') ? ROLES : u.includes('/api/centros-costo') ? CENTROS : u.includes('/api/usuarios') ? { contenido: lista } : []);
    });
    fixture.detectChanges();
  };

  const comp = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  /** @param u usuario a editar; @param ficha respuesta de su ficha de permisos */
  const editar = (u: object, ficha: object[] = []) => {
    comp()['editar'](u);
    backend.expectOne(r => r.url.endsWith('/permisos')).flush(ficha);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('el campo no aparece con solo Cajero y aparece con Comprador trayendo General elegido, sin "Sin centro de costo"', () => {
    montar();
    editar({ id: 6, nombreCompleto: 'Luis', correo: 'l@x.co', roles: ['CAJERO'] });
    expect(campoCentro()).toBeNull();

    editar({ id: 5, nombreCompleto: 'Ana', correo: 'a@x.co', roles: ['COMPRADOR'] });
    expect(campoCentro()).not.toBeNull();
    expect(comp()['form'].controls.centroCostoId.value).toBe(1);
    expect(texto()).not.toContain('Sin centro de costo');
  });

  it('con el permiso sumado a mano aparece aunque el rol no lo dé, y quitado a mano no aparece', () => {
    montar();
    editar({ id: 7, nombreCompleto: 'Eva', correo: 'e@x.co', roles: ['CAJERO'] },
      [{ codigo: 'SOLICITUD_GESTIONAR', ajuste: 'SUMADO' }]);
    expect(campoCentro()).not.toBeNull();
    expect(comp()['form'].controls.centroCostoId.value).toBe(1);

    editar({ id: 8, nombreCompleto: 'Rui', correo: 'r@x.co', roles: ['COMPRADOR'] },
      [{ codigo: 'SOLICITUD_GESTIONAR', ajuste: 'QUITADO' }]);
    expect(campoCentro()).toBeNull();
  });

  it('conserva el centro que ya tenía y guardar un Cajero manda el centro vacío', () => {
    montar();
    editar({ id: 5, nombreCompleto: 'Ana', correo: 'a@x.co', roles: ['COMPRADOR'], centroCostoId: 3 });
    expect(comp()['form'].controls.centroCostoId.value).toBe(3);

    editar({ id: 6, nombreCompleto: 'Luis', correo: 'l@x.co', roles: ['CAJERO'], centroCostoId: 3 });
    comp()['guardar']();
    const peticion = backend.expectOne(r => r.method === 'PUT' && r.url.endsWith('/api/usuarios/6'));
    expect(peticion.request.body.centroCostoId).toBeUndefined();
    peticion.flush({ nombreCompleto: 'Luis' });
    backend.match(() => true).forEach(r => r.flush([]));
  });

  it('un centro que ya no está activo se cambia por General al editar', () => {
    montar();
    editar({ id: 5, nombreCompleto: 'Ana', correo: 'a@x.co', roles: ['COMPRADOR'], centroCostoId: 9 });
    expect(comp()['form'].controls.centroCostoId.value).toBe(1);
  });

  it('al elegir el rol Comprador en un usuario nuevo el centro queda en General', () => {
    montar();
    comp()['nuevo']();
    fixture.detectChanges();
    expect(campoCentro()).toBeNull();
    const casillas = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('.rol-opcion input')];
    casillas.find(i => i.closest('label')?.textContent?.includes('Comprador'))!.click();
    fixture.detectChanges();
    expect(campoCentro()).not.toBeNull();
    expect(comp()['form'].controls.centroCostoId.value).toBe(1);
  });

  const dialogo = () => (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('[role="dialog"]');
  const boton = (t: string) => [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.includes(t))!;

  it('"Nuevo usuario" abre una ventana con el formulario y Cancelar la cierra; la tabla queda a todo el ancho', () => {
    montar();
    expect(dialogo()).toBeNull();
    boton('Nuevo usuario').click();
    fixture.detectChanges();
    expect(dialogo()?.querySelector('h2')?.textContent).toContain('Nuevo usuario');
    expect(dialogo()?.querySelector('form#form-usuario')).toBeTruthy();
    expect(dialogo()?.querySelector('button[type="submit"][form="form-usuario"]')?.textContent).toContain('Crear usuario');
    expect((fixture.nativeElement as HTMLElement).querySelector('.rejilla.principal')).toBeNull();
    boton('Cancelar').click();
    fixture.detectChanges();
    expect(dialogo()).toBeNull();
  });

  it('"Editar" abre la ventana "Editar usuario" y "Restablecer contraseña", la suya; ninguna cierra mientras guarda', () => {
    montar([{ id: 1, nombreCompleto: 'Sin', correo: 's@x.co', roles: ['CAJERO'], activo: true }]);
    boton('Editar').click();
    backend.expectOne(r => r.url.endsWith('/permisos')).flush([]);
    fixture.detectChanges();
    expect(dialogo()?.querySelector('h2')?.textContent).toContain('Editar usuario');
    comp()['trabajando'].set(true);
    comp()['cerrarPanel']();
    expect(comp()['panel']().tipo).toBe('editar');
    comp()['trabajando'].set(false);
    comp()['cerrarPanel']();
    fixture.detectChanges();
    expect(dialogo()).toBeNull();

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[aria-label="Restablecer contraseña"]')!.click();
    fixture.detectChanges();
    expect(dialogo()?.querySelector('h2')?.textContent).toContain('Restablecer clave o PIN');
    expect(dialogo()?.textContent).toContain('Para Sin');
    boton('Cancelar').click();
    fixture.detectChanges();
    expect(dialogo()).toBeNull();
  });

  it('spec 065: el dueño sale con el chip "Dueño" y sin botones; un administrador normal sigue con los suyos', () => {
    montar([
      { id: 1, nombreCompleto: 'Diana Dueña', correo: 'd@x.co', roles: ['ADMIN_SISTEMA'], activo: true, mfaActivo: true, dueno: true },
      { id: 2, nombreCompleto: 'Adán Admin', correo: 'a@x.co', roles: ['ADMIN_SISTEMA'], activo: true, mfaActivo: true, dueno: false },
    ]);
    const filas = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr')) as HTMLElement[];
    const dueno = filas.find(f => f.textContent?.includes('Diana'))!;
    const admin = filas.find(f => f.textContent?.includes('Adán'))!;
    expect(dueno.querySelector('.roles')?.textContent).toContain('Dueño');
    expect(dueno.querySelector('.roles')?.textContent).not.toContain('Administrador');
    expect(dueno.querySelectorAll('button').length).toBe(0);
    expect(admin.querySelector('.roles')?.textContent).toContain('Administrador');
    expect(admin.querySelector('.roles')?.textContent).not.toContain('Dueño');
    const botones = Array.from(admin.querySelectorAll('button')).map(b => b.textContent?.trim());
    expect(botones).toContain('Editar');
    expect(botones).toContain('Permisos');
    expect(botones).toContain('Desactivar');
  });

  it('el chip de la tabla sale solo si puede solicitar y no tiene centro', () => {
    montar([
      { id: 1, nombreCompleto: 'Sin', correo: 's@x.co', roles: ['COMPRADOR'], activo: true },
      { id: 2, nombreCompleto: 'Con', correo: 'c@x.co', roles: ['COMPRADOR'], centroCostoId: 4, activo: true },
      { id: 3, nombreCompleto: 'Caja', correo: 'k@x.co', roles: ['CAJERO'], activo: true },
    ]);
    const chips = (fixture.nativeElement as HTMLElement).querySelectorAll('.chip.ambar');
    expect(chips.length).toBe(1);
    expect(chips[0].closest('tr')?.textContent).toContain('Sin');
  });
});
