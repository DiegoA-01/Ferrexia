import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { authInterceptor } from '../../core/http/auth.interceptor';
import { SesionService } from '../../core/sesion/sesion.service';
import { Ingreso } from './ingreso';
import { Recuperar } from './recuperar';

const sesionCompleta = {
  token: 'jwt-1', tipo: 'Bearer', expiraEnSegundos: 900, refreshToken: 'r-1',
  usuario: { id: 7, nombre: 'Ana Admin', correo: 'ana@x.co', roles: ['ADMIN_SISTEMA'] },
};

function configurar(): HttpTestingController {
  sessionStorage.clear();
  localStorage.removeItem('sc.ingreso.correo');
  TestBed.configureTestingModule({
    providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
  });
  return TestBed.inject(HttpTestingController);
}

describe('Ingreso con segundo factor', () => {
  let fixture: ComponentFixture<Ingreso>;
  let backend: HttpTestingController;

  beforeEach(() => {
    backend = configurar();
    fixture = TestBed.createComponent(Ingreso);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const escribirYEnviar = () => {
    fixture.componentInstance['form'].setValue({ correo: 'ana@x.co', password: 'Secreta123' });
    fixture.componentInstance['ingresar']();
  };

  it('el ingreso solo pide correo y contraseña, sin código de empresa', () => {
    expect(texto()).not.toContain('Código de empresa');
    expect(Object.keys(fixture.componentInstance['form'].controls)).toEqual(['correo', 'password']);
    escribirYEnviar();
    const r = backend.expectOne('/api/auth/login');
    expect(r.request.body).toEqual({ correo: 'ana@x.co', password: 'Secreta123' });
    r.flush({ desafioMfa: 'd', mfaConfigurado: true });
  });

  it('si el login trae desafío no abre sesión y pide el código (con la clave si es la primera vez)', () => {
    escribirYEnviar();
    backend.expectOne('/api/auth/login').flush({
      desafioMfa: 'desafio-jwt', mfaConfigurado: false, secretoMfa: 'JBSWY3DPEHPK3PXP', otpauthUri: 'otpauth://totp/x',
    });
    fixture.detectChanges();

    expect(TestBed.inject(SesionService).autenticado()).toBe(false);
    expect(texto()).toContain('Código de verificación');
    expect(texto()).toContain('JBSWY3DPEHPK3PXP');
  });

  it('el código de 6 dígitos se canjea sin token de sesión y abre la sesión', () => {
    escribirYEnviar();
    backend.expectOne('/api/auth/login').flush({ desafioMfa: 'desafio-jwt', mfaConfigurado: true });
    fixture.componentInstance['codigo'].set('123456');
    fixture.componentInstance['confirmar']();

    const peticion = backend.expectOne('/api/auth/mfa');
    expect(peticion.request.headers.has('Authorization')).toBe(false);
    expect(peticion.request.body).toEqual({ desafio: 'desafio-jwt', codigo: '123456' });
    peticion.flush(sesionCompleta);
    backend.match('/api/empresa').forEach(r => r.flush({}));
    backend.match('/api/empresa/modulos').forEach(r => r.flush({ modulos: [] }));
    backend.match('/api/perfil/permisos').forEach(r => r.flush([]));

    expect(TestBed.inject(SesionService).autenticado()).toBe(true);
  });

  it('al enviar el formulario del código (Enter o botón) se llama al servidor y el navegador no recarga la página', () => {
    escribirYEnviar();
    backend.expectOne('/api/auth/login').flush({ desafioMfa: 'desafio-jwt', mfaConfigurado: true });
    fixture.detectChanges();
    fixture.componentInstance['codigo'].set('123456');

    const envio = new Event('submit', { cancelable: true });
    (fixture.nativeElement as HTMLElement).querySelector('form.formulario')!.dispatchEvent(envio);

    expect(envio.defaultPrevented).toBe(true);
    backend.expectOne('/api/auth/mfa');
  });

  it('un código que no son 6 dígitos no sale al servidor', () => {
    escribirYEnviar();
    backend.expectOne('/api/auth/login').flush({ desafioMfa: 'desafio-jwt', mfaConfigurado: true });
    fixture.componentInstance['codigo'].set('12ab');
    fixture.componentInstance['confirmar']();

    expect(fixture.componentInstance['error']()).toContain('6 dígitos');
  });

  it('sin MFA entra directo', () => {
    const router = TestBed.inject(Router);
    router.navigateByUrl = () => Promise.resolve(true);
    escribirYEnviar();
    backend.expectOne('/api/auth/login').flush(sesionCompleta);
    backend.match('/api/empresa').forEach(r => r.flush({}));
    backend.match('/api/empresa/modulos').forEach(r => r.flush({ modulos: [] }));
    backend.match('/api/perfil/permisos').forEach(r => r.flush([]));

    expect(TestBed.inject(SesionService).autenticado()).toBe(true);
  });

  describe('dueño con varias sedes (spec 065)', () => {
    const eleccion = {
      eleccionSede: { comprobante: 'comp-1', sedes: [
        { id: 5, nombreComercial: 'Ferretería Norte', estado: 'ACTIVA' },
        { id: 6, nombreComercial: 'Eléctricos Sur', estado: 'PRUEBA' },
      ] },
    };
    const sesionDueno = { ...sesionCompleta, usuario: { ...sesionCompleta.usuario, dueno: true } };
    const cargarContexto = () => {
      backend.match('/api/empresa').forEach(r => r.flush({}));
      backend.match('/api/empresa/modulos').forEach(r => r.flush({ modulos: [] }));
      backend.match('/api/perfil/permisos').forEach(r => r.flush([]));
      backend.match('/api/auth/sedes').forEach(r => r.flush(eleccion.eleccionSede.sedes));
    };

    it('si la clave trae eleccionSede muestra "¿A qué sede entras?" con las sedes y no abre sesión', () => {
      escribirYEnviar();
      backend.expectOne('/api/auth/login').flush(eleccion);
      fixture.detectChanges();
      expect(TestBed.inject(SesionService).autenticado()).toBe(false);
      expect(texto()).toContain('¿A qué sede entras?');
      expect(texto()).toContain('Ferretería Norte');
      expect(texto()).toContain('Eléctricos Sur');
    });

    it('elegir una sede canjea el comprobante sin token y abre /app/inicio', () => {
      const router = TestBed.inject(Router);
      const ir = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
      escribirYEnviar();
      backend.expectOne('/api/auth/login').flush(eleccion);
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button.sede')[1].click();
      const r = backend.expectOne('/api/auth/sedes/elegir');
      expect(r.request.headers.has('Authorization')).toBe(false);
      expect(r.request.body).toEqual({ comprobante: 'comp-1', empresaId: 6 });
      r.flush(sesionDueno);
      cargarContexto();

      expect(TestBed.inject(SesionService).esDueno()).toBe(true);
      expect(ir).toHaveBeenCalledWith('/app/inicio');
    });

    it('con segundo factor: primero el código y después la elección de sede', () => {
      escribirYEnviar();
      backend.expectOne('/api/auth/login').flush({ desafioMfa: 'desafio-jwt', mfaConfigurado: true });
      fixture.componentInstance['codigo'].set('123456');
      fixture.componentInstance['confirmar']();
      backend.expectOne('/api/auth/mfa').flush(eleccion);
      fixture.detectChanges();

      expect(TestBed.inject(SesionService).autenticado()).toBe(false);
      expect(texto()).toContain('¿A qué sede entras?');
      expect(texto()).not.toContain('Código de verificación');
    });

    it('un 401 al elegir (comprobante vencido) vuelve al primer paso con el aviso', () => {
      escribirYEnviar();
      backend.expectOne('/api/auth/login').flush(eleccion);
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.sede')!.click();
      backend.expectOne('/api/auth/sedes/elegir').flush({ codigo: 'NO_AUTENTICADO' }, { status: 401, statusText: 'Unauthorized' });
      fixture.detectChanges();

      expect(texto()).toContain('Bienvenido de nuevo');
      expect(texto()).toContain('Tu tiempo para elegir terminó. Ingresa de nuevo.');
    });

    it('"Volver" regresa a la contraseña', () => {
      escribirYEnviar();
      backend.expectOne('/api/auth/login').flush(eleccion);
      fixture.detectChanges();
      fixture.componentInstance['volver']();
      fixture.detectChanges();
      expect(texto()).toContain('Bienvenido de nuevo');
    });
  });
});

describe('Recuperar contraseña', () => {
  let fixture: ComponentFixture<Recuperar>;
  let backend: HttpTestingController;

  beforeEach(() => {
    backend = configurar();
    fixture = TestBed.createComponent(Recuperar);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('pide el código y luego lo usa con la contraseña nueva, sin mandar Authorization', () => {
    const c = fixture.componentInstance;
    c['correo'].set('ana@x.co');
    c['pedir']();
    const pedido = backend.expectOne('/api/auth/recuperar');
    expect(pedido.request.headers.has('Authorization')).toBe(false);
    expect(pedido.request.body).toEqual({ correo: 'ana@x.co' });
    pedido.flush({ mensaje: 'Si la cuenta existe, te enviamos un correo' });
    expect(c['paso']()).toBe('cambiar');

    c['token'].set('abc123');
    c['nueva'].set('Nueva12345');
    c['confirmacion'].set('Nueva12345');
    c['cambiar']();
    const cambio = backend.expectOne('/api/auth/restablecer');
    expect(cambio.request.body).toEqual({ token: 'abc123', passwordNueva: 'Nueva12345' });
    cambio.flush({ mensaje: 'ok' });
    expect(c['paso']()).toBe('listo');
  });

  it('no envía si la contraseña no cumple las reglas o no coincide', () => {
    const c = fixture.componentInstance;
    c['paso'].set('cambiar');
    c['token'].set('abc123');
    c['nueva'].set('corta');
    c['confirmacion'].set('corta');
    c['cambiar']();

    expect(c['error']()).toContain('reglas');
  });
});

describe('Ingreso: recordar el correo', () => {
  let backend: HttpTestingController;

  beforeEach(() => { backend = configurar(); });
  afterEach(() => { backend.verify(); localStorage.removeItem('sc.ingreso.correo'); });

  it('con "Recordar mi correo" guarda solo el correo y la próxima vez lo trae escrito', () => {
    const f = TestBed.createComponent(Ingreso);
    f.detectChanges();
    const c = f.componentInstance as unknown as Record<string, any>;
    expect(c['recordar']()).toBe(false);
    c['recordar'].set(true);
    c['form'].setValue({ correo: 'ana@x.co', password: 'Secreta123' });
    c['ingresar']();
    backend.expectOne('/api/auth/login').flush({ desafioMfa: 'd', mfaConfigurado: true });
    expect(localStorage.getItem('sc.ingreso.correo')).toBe('ana@x.co');
    expect(JSON.stringify(localStorage)).not.toContain('Secreta123');

    const otra = TestBed.createComponent(Ingreso);
    otra.detectChanges();
    const o = otra.componentInstance as unknown as Record<string, any>;
    expect(o['form'].controls.correo.value).toBe('ana@x.co');
    expect(o['recordar']()).toBe(true);
    expect((otra.nativeElement as HTMLElement).querySelector('.tarjeta-vidrio h1')?.textContent).toContain('Bienvenido de nuevo');
  });

  it('sin marcarlo, borra el correo que estaba recordado', () => {
    localStorage.setItem('sc.ingreso.correo', 'viejo@x.co');
    const f = TestBed.createComponent(Ingreso);
    f.detectChanges();
    const c = f.componentInstance as unknown as Record<string, any>;
    c['recordar'].set(false);
    c['form'].setValue({ correo: 'ana@x.co', password: 'Secreta123' });
    c['ingresar']();
    backend.expectOne('/api/auth/login').flush({ desafioMfa: 'd', mfaConfigurado: true });
    expect(localStorage.getItem('sc.ingreso.correo')).toBeNull();
  });
});
