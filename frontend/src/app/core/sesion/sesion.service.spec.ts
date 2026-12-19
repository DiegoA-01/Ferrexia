import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { authInterceptor } from '../http/auth.interceptor';
import { SesionService } from './sesion.service';

const respuesta = (token: string, refresh: string) => ({
  token, tipo: 'Bearer', expiraEnSegundos: 900, refreshToken: refresh,
  usuario: { id: 7, nombre: 'Ana Compras', correo: 'ana@x.co', roles: ['COMPRADOR'] },
});

describe('SesionService + authInterceptor', () => {
  let sesion: SesionService;
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    sesion = TestBed.inject(SesionService);
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  // Cada renovación de la sesión vuelve a leer los módulos (spec 061); las pruebas que no lo miran lo responden aquí.
  afterEach(() => {
    backend.match('/api/empresa/modulos').forEach(r => r.flush({ estado: 'ACTIVA', modulos: [] }));
    backend.verify();
  });

  it('guarda el JWT en memoria y el refresh en sessionStorage, y lo envía en cada llamada', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    const login = backend.expectOne('/api/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush(respuesta('jwt-1', 'r-1'));

    expect(sesion.tieneRol(['COMPRADOR'])).toBe(true);
    expect(sesion.tieneRol(['ADMIN_SISTEMA'])).toBe(false);
    expect(sessionStorage.getItem('sc.refresh')).toBe('r-1');

    http.get('/api/ordenes').subscribe();
    expect(backend.expectOne('/api/ordenes').request.headers.get('Authorization')).toBe('Bearer jwt-1');
  });

  it('si el JWT venció lo renueva una sola vez y repite la petición', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));

    let resultado: unknown;
    http.get('/api/ordenes').subscribe(r => (resultado = r));
    backend.expectOne('/api/ordenes').flush({ codigo: 'NO_AUTENTICADO' }, { status: 401, statusText: 'Unauthorized' });

    const refresh = backend.expectOne('/api/auth/refresh');
    expect(refresh.request.body).toEqual({ refreshToken: 'r-1' });
    refresh.flush(respuesta('jwt-2', 'r-2'));

    const reintento = backend.expectOne('/api/ordenes');
    expect(reintento.request.headers.get('Authorization')).toBe('Bearer jwt-2');
    reintento.flush({ ok: true });
    expect(resultado).toEqual({ ok: true });
    expect(sessionStorage.getItem('sc.refresh')).toBe('r-2');
  });

  it('esDueno sigue lo que marca el servidor en el usuario (spec 065)', () => {
    expect(sesion.esDueno()).toBe(false);
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));
    expect(sesion.esDueno()).toBe(false);
    sesion.usuario.set({ id: 7, nombre: 'Ana', correo: 'ana@x.co', roles: ['ADMIN_SISTEMA'], dueno: true });
    expect(sesion.esDueno()).toBe(true);
  });

  it('un ingreso con eleccionSede no abre sesión; elegirSede canjea el comprobante y la abre', () => {
    sesion.ingresar('dueno@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush({ eleccionSede: { comprobante: 'c-1', sedes: [{ id: 5, nombreComercial: 'Norte', estado: 'ACTIVA' }] } });
    expect(sesion.autenticado()).toBe(false);

    sesion.elegirSede('c-1', 5).subscribe();
    const r = backend.expectOne('/api/auth/sedes/elegir');
    expect(r.request.body).toEqual({ comprobante: 'c-1', empresaId: 5 });
    expect(r.request.headers.has('Authorization')).toBe(false);
    r.flush({ ...respuesta('jwt-d', 'r-d'), usuario: { id: 9, nombre: 'Dueña', correo: 'd@x.co', roles: ['ADMIN_SISTEMA'], dueno: true } });
    expect(sesion.esDueno()).toBe(true);
    expect(sessionStorage.getItem('sc.refresh')).toBe('r-d');
  });

  it('cambiarSede manda el refresh actual, guarda la sesión nueva y recarga el contexto con sus sedes', () => {
    const dueno = (token: string, refresh: string) => ({ ...respuesta(token, refresh), usuario: { id: 9, nombre: 'Dueña', correo: 'd@x.co', roles: ['ADMIN_SISTEMA'], dueno: true } });
    sesion.ingresar('d@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(dueno('jwt-1', 'r-1'));

    sesion.cambiarSede(6).subscribe();
    const r = backend.expectOne('/api/auth/sedes/6/entrar');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ refreshToken: 'r-1' });
    expect(r.request.headers.get('Authorization')).toBe('Bearer jwt-1');
    r.flush(dueno('jwt-2', 'r-2'));

    expect(sessionStorage.getItem('sc.refresh')).toBe('r-2');
    expect(sesion.tokenActual()).toBe('jwt-2');
    backend.expectOne('/api/empresa').flush({ id: 6 });
    backend.expectOne('/api/empresa/modulos').flush({ estado: 'ACTIVA', modulos: [] });
    backend.expectOne('/api/perfil/permisos').flush([]);
    backend.expectOne('/api/auth/sedes').flush([{ id: 5, nombreComercial: 'Norte', estado: 'ACTIVA' }, { id: 6, nombreComercial: 'Sur', estado: 'ACTIVA' }]);
    expect(sesion.sedes().length).toBe(2);
  });

  it('ya no existe la sesión "desde el grupo" y se borran sus restos del navegador', () => {
    sessionStorage.setItem('sc.desdeGrupo', '1');
    sessionStorage.setItem('sc.grupo', '{}');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const nueva = TestBed.inject(SesionService) as unknown as Record<string, unknown>;
    expect(nueva['desdeGrupo']).toBeUndefined();
    expect(nueva['volverAlGrupo']).toBeUndefined();
    expect(sessionStorage.getItem('sc.desdeGrupo')).toBeNull();
    expect(sessionStorage.getItem('sc.grupo')).toBeNull();
  });

  it('refrescar() vuelve a leer los módulos de la empresa (spec 061)', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));

    sesion.refrescar().subscribe();
    backend.expectOne('/api/auth/refresh').flush(respuesta('jwt-2', 'r-2'));
    backend.expectOne('/api/empresa/modulos').flush({ estado: 'ACTIVA', modulos: ['VENTAS'] });
    expect(sesion.modulos()?.modulos).toEqual(['VENTAS']);
  });

  it('un 403 MODULO_NO_CONTRATADO recarga los módulos; otro 403 no (spec 061)', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));

    http.get('/api/ordenes').subscribe({ error: () => undefined });
    backend.expectOne('/api/ordenes').flush({ codigo: 'MODULO_NO_CONTRATADO' }, { status: 403, statusText: 'Forbidden' });
    backend.expectOne('/api/empresa/modulos').flush({ estado: 'ACTIVA', modulos: [] });
    expect(sesion.modulos()?.modulos).toEqual([]);

    http.get('/api/ordenes').subscribe({ error: () => undefined });
    backend.expectOne('/api/ordenes').flush({ codigo: 'SIN_PERMISO' }, { status: 403, statusText: 'Forbidden' });
    backend.expectNone('/api/empresa/modulos');
  });

  it('dos 403 de contrato seguidos lanzan una sola lectura de módulos (T9-bis c)', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));

    http.get('/api/ordenes').subscribe({ error: () => undefined });
    http.get('/api/pagos').subscribe({ error: () => undefined });
    backend.expectOne('/api/ordenes').flush({ codigo: 'MODULO_NO_CONTRATADO' }, { status: 403, statusText: 'Forbidden' });
    backend.expectOne('/api/pagos').flush({ codigo: 'MODULO_NO_CONTRATADO' }, { status: 403, statusText: 'Forbidden' });

    backend.expectOne('/api/empresa/modulos').flush({ estado: 'ACTIVA', modulos: [] });
  });

  it('las rutas de la plataforma no llevan el token de la empresa', () => {
    sesion.ingresar('ana@x.co', 'secreta').subscribe();
    backend.expectOne('/api/auth/login').flush(respuesta('jwt-1', 'r-1'));

    http.get('/api/plataforma/empresas').subscribe({ error: () => undefined });
    expect(backend.expectOne('/api/plataforma/empresas').request.headers.has('Authorization')).toBe(false);
  });
});
