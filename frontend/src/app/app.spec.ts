import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { App } from './app';
import { routes } from './app.routes';

describe('Raíz de la aplicación (spec 017)', () => {
  afterEach(() => document.querySelectorAll('input[data-prueba]').forEach(i => i.remove()));

  it('la rueda del mouse sobre un campo de número enfocado no cambia su valor: el campo pierde el foco', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const campo = document.createElement('input');
    campo.type = 'number';
    campo.setAttribute('data-prueba', '');
    document.body.appendChild(campo);
    campo.focus();
    expect(document.activeElement).toBe(campo);
    campo.dispatchEvent(new WheelEvent('wheel', { deltaY: 100, bubbles: true }));
    expect(document.activeElement).not.toBe(campo);
  });
});

describe('Zona /grupo retirada (spec 065, D73)', () => {
  it.each(['/grupo/ingreso', '/grupo', '/grupo/cualquier-cosa'])('%s lleva al ingreso', async url => {
    TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
    const router = TestBed.inject(Router);
    await router.navigateByUrl(url);
    expect(router.url).toBe('/ingreso');
  });

  it('el tablero de mis sedes es una pantalla de /app', () => {
    const app = routes.find(r => r.path === 'app');
    expect(app?.children?.some(r => r.path === 'tablero-sedes')).toBe(true);
    expect(routes.some(r => r.path === 'grupo' && r.children)).toBe(false);
  });
});
