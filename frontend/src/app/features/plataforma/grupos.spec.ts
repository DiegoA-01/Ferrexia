import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { Grupos } from './grupos';
import { RestablecerDuenoVentana } from './restablecer-dueno';

const empresas = [
  { id: 1, razonSocial: 'Ferretería Norte S.A.S.', nombreComercial: 'Ferretería Norte', nit: '900111222-3', estado: 'ACTIVA', venceEn: '2027-01-10', grupoId: 10 },
  { id: 2, razonSocial: 'Eléctricos Sur S.A.S.', nombreComercial: '', nit: '900333444-5', estado: 'PRUEBA', venceEn: '2026-12-30', grupoId: 12 },
  { id: 3, razonSocial: 'Sin grupo S.A.S.', nombreComercial: 'Sin grupo', nit: '900555666-7', estado: 'PRUEBA' },
];
const grupo = {
  id: 10, nombre: 'Grupo Norte', activo: true, tieneTraslados: false,
  empresas: [{ id: 1, razonSocial: 'Ferretería Norte S.A.S.' }],
  superAdmins: [{ id: 50, nombre: 'Dueña', correo: 'dueno@x.co', activo: true, mfaActivo: false }],
};
const otroGrupo = {
  id: 12, nombre: 'Grupo Sur', activo: true, tieneTraslados: false,
  empresas: [{ id: 2, razonSocial: 'Eléctricos Sur S.A.S.' }],
  superAdmins: [],
};
const vacio = { id: 11, nombre: 'Grupo Vacío', activo: true, tieneTraslados: false, empresas: [], superAdmins: [] };
const vacioConDueno = { id: 13, nombre: 'Vacío con dueño', activo: true, tieneTraslados: false, empresas: [],
  superAdmins: [{ id: 60, nombre: 'Ex dueño', correo: 'ex@x.co', activo: false, mfaActivo: true }] };
const vacioConTraslados = { id: 14, nombre: 'Vacío con traslados', activo: true, tieneTraslados: true, empresas: [], superAdmins: [] };

describe('Consola: Grupos de empresas (specs 035 y 064)', () => {
  let fixture: ComponentFixture<Grupos>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;
  const texto = () => html().textContent ?? '';

  /** Monta la pantalla con los grupos que se le pasen. */
  const montar = (lista: unknown[] = [grupo, vacio, otroGrupo]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Grupos);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush(empresas);
    backend.expectOne('/api/plataforma/grupos').flush(lista);
    fixture.detectChanges();
  };

  beforeEach(() => montar());

  afterEach(() => backend.verify());

  /** Responde la recarga que sigue a cada acción. */
  const recargar = (lista: unknown[] = [grupo, vacio, otroGrupo]) => backend.expectOne('/api/plataforma/grupos').flush(lista);

  /** Confirma la ventana de confirmación abierta. */
  const confirmar = () => c()['confirmar']();

  it('no ofrece crear grupos y explica que las sedes nuevas se abren con «Agregar sede»', () => {
    expect(texto()).not.toContain('Crear grupo');
    expect(texto()).toContain('Agregar sede');
    expect(texto()).toContain('el grupo se crea solo');
  });

  it('muestra cada grupo con sus sedes, su estado y su vencimiento (de la lista de empresas)', () => {
    expect(texto()).toContain('Grupo Norte');
    expect(texto()).toContain('1 sede');
    const fila = html().querySelector('[data-grupo="10"] tbody tr')?.textContent ?? '';
    expect(fila).toContain('Ferretería Norte');
    expect(fila).toContain('900111222-3');
    expect(fila).toContain('Activa');
    expect(fila).toContain('10 ene 2027');
    // sin nombre comercial usa la razón social
    expect(html().querySelector('[data-grupo="12"] tbody tr')?.textContent).toContain('Eléctricos Sur S.A.S.');
    expect(texto()).toContain('dueno@x.co');
    expect(texto()).toContain('Falta configurar el segundo factor');
  });

  it('«Ver ficha» lleva a Empresas con la empresa en la dirección', () => {
    const enlace = html().querySelector('[data-grupo="10"] tbody a') as HTMLAnchorElement;
    expect(enlace.textContent).toContain('Ver ficha');
    expect(enlace.getAttribute('href')).toBe('/plataforma/empresas?empresa=1');
  });

  it('el grupo vacío se ve distinto y ofrece eliminar', () => {
    const tarjeta = html().querySelector('[data-grupo="11"]') as HTMLElement;
    expect(tarjeta.classList).toContain('vacio-grupo');
    expect(tarjeta.textContent).toContain('Sin empresas');
    expect(tarjeta.textContent).toContain('Eliminar grupo');
    expect(html().querySelector('[data-grupo="10"]')?.textContent).not.toContain('Eliminar grupo');
  });

  it('el buscador filtra por grupo, sede, NIT y dueño', () => {
    const ids = () => c()['visibles']().map((g: any) => g.id);
    c()['busqueda'].set('norte');
    expect(ids()).toEqual([10]);
    c()['busqueda'].set('900333444');
    expect(ids()).toEqual([12]);
    c()['busqueda'].set('DUENO@X.CO');
    expect(ids()).toEqual([10]);
    c()['busqueda'].set('vacío');
    expect(ids()).toEqual([11]);
    c()['busqueda'].set('zzz');
    expect(ids()).toEqual([]);
    fixture.detectChanges();
    expect(texto()).toContain('Ningún grupo coincide');
  });

  it('el filtro separa los grupos con sedes de los vacíos', () => {
    const ids = () => c()['visibles']().map((g: any) => g.id);
    c()['filtro'].set('con');
    expect(ids()).toEqual([10, 12]);
    c()['filtro'].set('vacios');
    expect(ids()).toEqual([11]);
    c()['filtro'].set('todos');
    expect(ids()).toEqual([10, 11, 12]);
  });

  it('renombrar manda PATCH con el nombre limpio y recarga', () => {
    c()['abrirRenombrar'](grupo);
    expect(c()['nombreNuevo']()).toBe('Grupo Norte');
    c()['nombreNuevo'].set('  Grupo Norte 2 ');
    c()['renombrar']();
    const r = backend.expectOne('/api/plataforma/grupos/10');
    expect(r.request.method).toBe('PATCH');
    expect(r.request.body).toEqual({ nombre: 'Grupo Norte 2' });
    r.flush({ ...grupo, nombre: 'Grupo Norte 2' });
    recargar();
    expect(c()['renombrando']()).toBeNull();
  });

  it('renombrar con un nombre repetido muestra el mensaje del servidor', () => {
    c()['abrirRenombrar'](grupo);
    c()['nombreNuevo'].set('Grupo Sur');
    c()['renombrar']();
    backend.expectOne('/api/plataforma/grupos/10').flush(
      { codigo: 'GRUPO_DUPLICADO', mensaje: 'Ya existe un grupo llamado Grupo Sur' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(html().querySelector('.aviso.rojo')?.textContent).toContain('Ya existe un grupo llamado Grupo Sur');
    backend.expectNone('/api/plataforma/grupos');
    // la ventana sigue abierta, con el error dentro y lo escrito intacto
    expect(c()['renombrando']()).not.toBeNull();
    expect(c()['errorVentana']()).toContain('Ya existe un grupo llamado Grupo Sur');
    expect(c()['nombreNuevo']()).toBe('Grupo Sur');
    expect(html().querySelector('.modal-vidrio .aviso.rojo')).not.toBeNull();
  });

  it('un doble envío de renombrar o de crear dueño no manda dos peticiones', () => {
    c()['abrirRenombrar'](grupo);
    c()['nombreNuevo'].set('Otro nombre');
    c()['renombrar']();
    c()['renombrar']();
    const r = backend.expectOne('/api/plataforma/grupos/10');
    r.flush(grupo);
    recargar();

    c()['abrirDueno'](grupo);
    c()['duenoForm'].setValue({ nombre: 'Nuevo', correo: 'n@x.co', confirmarCorreo: 'n@x.co', password: 'ClaveFuerte123', confirmarPassword: 'ClaveFuerte123' });
    c()['crearDueno']();
    c()['crearDueno']();
    backend.expectOne('/api/plataforma/grupos/10/super-admin').flush({ id: 51 });
    recargar();
  });

  it('un error al agregar dueño se muestra dentro de la ventana, que sigue abierta con lo escrito', () => {
    c()['abrirDueno'](grupo);
    const datos = { nombre: 'Nuevo', correo: 'n@x.co', confirmarCorreo: 'n@x.co', password: 'ClaveFuerte123', confirmarPassword: 'ClaveFuerte123' };
    c()['duenoForm'].setValue(datos);
    c()['crearDueno']();
    backend.expectOne('/api/plataforma/grupos/10/super-admin').flush(
      { codigo: 'CORREO_DUPLICADO', mensaje: 'Ya existe un super administrador con el correo n@x.co' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(c()['agregandoDueno']()).not.toBeNull();
    expect(c()['errorVentana']()).toContain('Ya existe un super administrador');
    expect(c()['duenoForm'].getRawValue()).toEqual(datos);
    expect(html().querySelector('.modal-vidrio .aviso.rojo')).not.toBeNull();
    backend.expectNone('/api/plataforma/grupos');
  });

  it('un error en una acción sin ventana (quitar) queda en el aviso fijo', () => {
    c()['quitar'](1);
    backend.expectOne('/api/plataforma/empresas/1/grupo').flush({ mensaje: 'Falló' }, { status: 409, statusText: 'Conflict' });
    expect(c()['error']()).toContain('Falló');
  });

  it('agregar dueño solo sale en grupos con empresas, y dice «Agregar dueño» si todavía no tiene ninguno', () => {
    const sinDueno = { ...otroGrupo };
    backend.verify();
    fixture.destroy();
    TestBed.resetTestingModule();
    montar([grupo, vacio, sinDueno]);
    const boton = (id: number) => Array.from(html().querySelectorAll(`[data-grupo="${id}"] button`)).map(b => b.textContent?.trim()).filter(t => t?.includes('dueño'));
    expect(boton(10)).toEqual(['person_add Agregar otro dueño']);
    expect(boton(12)).toEqual(['person_add Agregar dueño']);
    expect(boton(11)).toEqual([]);
  });

  it('mientras trabaja, el botón de confirmar queda deshabilitado', () => {
    c()['pedirEliminar'](vacio);
    c()['trabajando'].set(true);
    fixture.detectChanges();
    const botones = Array.from(html().querySelectorAll('.modal-vidrio button')) as HTMLButtonElement[];
    const confirmarBtn = botones.find(b => b.textContent?.includes('Eliminar grupo'))!;
    expect(confirmarBtn.disabled).toBe(true);
    c()['trabajando'].set(false);
  });

  it('eliminar solo sale en un grupo vacío sin dueños ni traslados, y manda DELETE tras confirmar', () => {
    expect(c()['puedeEliminar'](vacio)).toBe(true);
    expect(c()['puedeEliminar'](grupo)).toBe(false);
    expect(c()['puedeEliminar'](vacioConDueno)).toBe(false);
    expect(c()['puedeEliminar'](vacioConTraslados)).toBe(false);

    c()['pedirEliminar'](vacio);
    backend.expectNone('/api/plataforma/grupos/11');   // todavía no confirmó
    confirmar();
    const r = backend.expectOne('/api/plataforma/grupos/11');
    expect(r.request.method).toBe('DELETE');
    r.flush(null, { status: 204, statusText: 'No Content' });
    recargar([grupo, otroGrupo]);
  });

  it('un grupo vacío con dueños o traslados no ofrece eliminar y explica por qué', () => {
    backend.verify();
    fixture.destroy();
    TestBed.resetTestingModule();
    montar([vacioConDueno, vacioConTraslados]);
    expect(texto()).not.toContain('Eliminar grupo');
    expect(html().querySelector('[data-grupo="13"] [data-motivo]')?.textContent).toContain('dueños');
    expect(html().querySelector('[data-grupo="14"] [data-motivo]')?.textContent).toContain('traslados');
  });

  it('si el servidor responde 409 GRUPO_CON_DATOS al eliminar, la pantalla lo dice', () => {
    c()['pedirEliminar'](vacio);
    confirmar();
    backend.expectOne('/api/plataforma/grupos/11').flush(
      { codigo: 'GRUPO_CON_DATOS', mensaje: 'El grupo Grupo Vacío tiene traslados registrados y no se puede eliminar' },
      { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(html().querySelector('.aviso.rojo')?.textContent).toContain('traslados registrados');
  });

  it('la tarjeta ya no trae el selector fijo; «Unir empresa» abre la ventana con el selector', () => {
    expect(html().querySelector('[data-grupo="10"] select')).toBeNull();
    expect(html().querySelector('.modal-vidrio')).toBeNull();
    const boton = Array.from(html().querySelectorAll('[data-grupo="10"] button')).find(b => b.textContent?.includes('Unir empresa')) as HTMLButtonElement;
    boton.click();
    fixture.detectChanges();
    expect(c()['uniendo']()?.id).toBe(10);
    const ventana = html().querySelector('.modal-vidrio') as HTMLElement;
    expect(ventana.textContent).toContain('Unir empresa existente');
    expect(ventana.textContent).toContain('Solo para una empresa que ya existía por separado');
    expect(ventana.querySelector('select')).not.toBeNull();
    const unir = Array.from(ventana.querySelectorAll('button')).find(b => b.textContent?.trim() === 'Unir') as HTMLButtonElement;
    expect(unir.disabled).toBe(true);
  });

  it('un error al unir se queda dentro de la ventana, que sigue abierta', () => {
    c()['abrirUnir'](grupo);
    c()['elegir'](10, 3);
    c()['pedirUnir'](grupo);
    backend.expectOne('/api/plataforma/empresas/3/grupo').flush(
      { codigo: 'X', mensaje: 'No se pudo unir' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(c()['uniendo']()).not.toBeNull();
    expect(c()['errorVentana']()).toContain('No se pudo unir');
    expect(html().querySelector('.modal-vidrio .aviso.rojo')).not.toBeNull();
    backend.expectNone('/api/plataforma/grupos');
  });

  it('unir con éxito cierra la ventana y recarga', () => {
    c()['abrirUnir'](grupo);
    c()['elegir'](10, 3);
    c()['pedirUnir'](grupo);
    backend.expectOne('/api/plataforma/empresas/3/grupo').flush({ empresaId: 3, grupoId: 10 });
    recargar();
    expect(c()['uniendo']()).toBeNull();
  });

  it('el título de la ventana de dueño cambia según el grupo tenga dueños o no', () => {
    const titulo = () => html().querySelector('.modal-vidrio')?.textContent ?? '';
    c()['abrirDueno'](grupo);
    fixture.detectChanges();
    expect(titulo()).toContain('Agregar otro dueño');
    c()['agregandoDueno'].set(null);
    fixture.detectChanges();
    c()['abrirDueno'](otroGrupo);
    fixture.detectChanges();
    expect(titulo()).toContain('Agregar dueño');
    expect(titulo()).not.toContain('Agregar otro dueño');
  });

  it('el selector ofrece solo las empresas que no están en el grupo y une la elegida sin avisar si no tenía grupo', () => {
    expect(c()['disponibles'](grupo).map((e: any) => e.id)).toEqual([2, 3]);
    c()['elegir'](10, 3);
    c()['pedirUnir'](grupo);
    const r = backend.expectOne('/api/plataforma/empresas/3/grupo');
    expect(r.request.method).toBe('PUT');
    expect(r.request.body).toEqual({ grupoId: 10 });
    r.flush({ empresaId: 3, grupoId: 10 });
    recargar();
  });

  it('unir una empresa que está en otro grupo avisa antes y solo manda el PUT al confirmar', () => {
    expect(c()['etiquetaOtroGrupo'](2)).toContain('Grupo Sur');
    c()['elegir'](10, 2);
    c()['pedirUnir'](grupo);
    backend.expectNone('/api/plataforma/empresas/2/grupo');
    expect(c()['confirmando']().texto).toContain('Grupo Sur');
    expect(c()['confirmando']().texto).toContain('Sus dueños actuales perderán el acceso a ella y entrarán los de este grupo.');
    confirmar();
    const r = backend.expectOne('/api/plataforma/empresas/2/grupo');
    expect(r.request.body).toEqual({ grupoId: 10 });
    r.flush({ empresaId: 2, grupoId: 10 });
    recargar();
  });

  it('quitar una empresa pide confirmación y manda grupoId nulo', () => {
    c()['pedirQuitar'](grupo, 1);
    backend.expectNone('/api/plataforma/empresas/1/grupo');
    expect(c()['confirmando']().texto).toContain('La sede pasará a un grupo propio y quedará sin dueño hasta que le agregues uno.');
    confirmar();
    const r = backend.expectOne('/api/plataforma/empresas/1/grupo');
    expect(r.request.body).toEqual({ grupoId: null });
    r.flush({ empresaId: 1 });
    recargar([{ ...grupo, empresas: [] }, vacio, otroGrupo]);
  });

  it('muestra legible el 409 TRASLADOS_EN_TRANSITO al sacar una empresa', () => {
    c()['quitar'](1);
    backend.expectOne('/api/plataforma/empresas/1/grupo').flush(
      { codigo: 'TRASLADOS_EN_TRANSITO', mensaje: 'La empresa tiene traslados en tránsito como origen o destino: recíbalos o anúlelos antes de sacarla del grupo' },
      { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(html().querySelector('.aviso.rojo')?.textContent).toContain('traslados en tránsito');
    backend.expectNone('/api/plataforma/grupos');
  });

  it('agregar otro dueño exige correo y clave escritos dos veces y los manda', () => {
    c()['abrirDueno'](grupo);
    fixture.detectChanges();
    const base = { nombre: 'Nuevo', correo: 'nuevo@x.co', confirmarCorreo: 'nuevo@x.co', password: 'ClaveFuerte123', confirmarPassword: 'ClaveFuerte123' };
    c()['duenoForm'].setValue({ ...base, password: 'corta1', confirmarPassword: 'corta1' });
    expect(c()['duenoForm'].invalid).toBe(true);
    c()['duenoForm'].setValue({ ...base, password: 'soloLetrasLargas', confirmarPassword: 'soloLetrasLargas' });
    expect(c()['duenoForm'].invalid).toBe(true);
    c()['duenoForm'].setValue({ ...base, confirmarCorreo: 'otro@x.co' });
    expect(c()['duenoForm'].hasError('noCoincide')).toBe(true);
    c()['duenoForm'].setValue({ ...base, confirmarPassword: 'ClaveFuerte999' });
    expect(c()['duenoForm'].hasError('noCoincide')).toBe(true);
    c()['crearDueno']();
    backend.expectNone('/api/plataforma/grupos/10/super-admin');

    c()['duenoForm'].setValue({ ...base, confirmarCorreo: ' NUEVO@x.co ' });
    expect(c()['duenoForm'].valid).toBe(true);
    c()['crearDueno']();
    const r = backend.expectOne('/api/plataforma/grupos/10/super-admin');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ nombre: 'Nuevo', correo: 'nuevo@x.co', password: 'ClaveFuerte123',
      confirmarCorreo: 'NUEVO@x.co', confirmarPassword: 'ClaveFuerte123' });
    r.flush({ id: 51, nombre: 'Nuevo', correo: 'nuevo@x.co', activo: true });
    recargar();
    expect(c()['agregandoDueno']()).toBeNull();
  });

  it('la sección se llama "Dueños" (ya no "super administradores")', () => {
    const t = html().querySelector('[data-grupo="10"]')!.textContent ?? '';
    expect(t).toContain('Dueños');
    expect(t).not.toContain('super administradores');
  });

  it('Restablecer clave abre la ventana y manda clave, confirmación y segundo factor a la ruta del dueño', () => {
    const boton = Array.from(html().querySelectorAll('[data-grupo="10"] button')).find(b => b.textContent?.trim() === 'Restablecer clave') as HTMLButtonElement;
    boton.click();
    fixture.detectChanges();
    expect(texto()).toContain('Restablecer clave del dueño');
    const v = fixture.debugElement.query(By.directive(RestablecerDuenoVentana)).componentInstance as Record<string, any>;
    v['form'].patchValue({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Otra1234567' });
    v['aceptar']();
    backend.expectNone('/api/plataforma/grupos/10/super-admin/50/clave');
    v['form'].patchValue({ passwordConfirmacion: 'Clave12345', reiniciarMfa: true });
    v['aceptar']();
    const r = backend.expectOne('/api/plataforma/grupos/10/super-admin/50/clave');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Clave12345', reiniciarMfa: true });
    r.flush(null, { status: 204, statusText: 'No Content' });
    recargar();
    expect(c()['restableciendo']()).toBeNull();
  });

  it('un error al restablecer la clave se muestra dentro de la ventana, que sigue abierta', () => {
    c()['abrirRestablecerClave'](grupo, grupo.superAdmins[0]);
    fixture.detectChanges();
    c()['restablecerClave']({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Distinta12345', reiniciarMfa: false });
    backend.expectOne('/api/plataforma/grupos/10/super-admin/50/clave').flush({ mensaje: 'La confirmación no coincide' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();
    expect(c()['restableciendo']()).not.toBeNull();
    expect(html().querySelector('sc-restablecer-dueno [role="alert"]')?.textContent).toContain('no coincide');
  });

  it('desactivar un dueño y reiniciar su segundo factor piden confirmación; activar no', () => {
    const s = grupo.superAdmins[0];
    c()['pedirCambiarEstado'](grupo, s);
    backend.expectNone('/api/plataforma/grupos/10/super-admin/50');
    confirmar();
    const e = backend.expectOne('/api/plataforma/grupos/10/super-admin/50');
    expect(e.request.method).toBe('PATCH');
    expect(e.request.body).toEqual({ activo: false });
    e.flush({ ...s, activo: false });
    recargar();

    c()['pedirCambiarEstado'](grupo, { ...s, activo: false });
    const a = backend.expectOne('/api/plataforma/grupos/10/super-admin/50');
    expect(a.request.body).toEqual({ activo: true });
    a.flush({ ...s, activo: true });
    recargar();

    c()['pedirReiniciarMfa'](grupo, s);
    backend.expectNone('/api/plataforma/grupos/10/super-admin/50/reiniciar-mfa');
    confirmar();
    const m = backend.expectOne('/api/plataforma/grupos/10/super-admin/50/reiniciar-mfa');
    expect(m.request.method).toBe('POST');
    m.flush(s);
    recargar();
  });
});
