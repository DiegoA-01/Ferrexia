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

  it('en la ficha de la propia sesión los interruptores quedan deshabilitados', () => {
    abrir(true);
    expect(interruptor('Ver cajas').disabled).toBe(true);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('tus propios permisos');
  });
});
