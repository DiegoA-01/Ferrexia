import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { Producto } from '../api/modelos';
import { BuscadorProductoComponent } from './buscador-producto.component';

const prod = (id: number, codigo: string, nombre: string): Producto => ({ id, codigo, nombre, unidadMedida: { id: 1, codigo: 'UND' } } as Producto);

@Component({
  imports: [BuscadorProductoComponent],
  template: `<sc-buscador-producto [producto]="elegido()" (elegido)="elegido.set($event)" />`,
})
class Anfitrion {
  readonly elegido = signal<Producto | null>(null);
}

describe('Buscador de producto (spec 039)', () => {
  let fixture: ComponentFixture<Anfitrion>;
  let backend: HttpTestingController;
  const el = () => fixture.nativeElement as HTMLElement;
  const entrada = () => el().querySelector('input') as HTMLInputElement;
  const opciones = () => [...el().querySelectorAll('[role="option"]')];
  const productos = () => backend.expectOne(r => r.url === '/api/productos');
  const escribir = (t: string) => {
    entrada().value = t;
    entrada().dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(250);
  };
  const tecla = (key: string) => {
    entrada().dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
    fixture.detectChanges();
  };

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Anfitrion);
    fixture.detectChanges();
  });
  afterEach(() => {
    vi.useRealTimers();
    backend.verify();
  });

  it('es un combobox accesible, cerrado al inicio', () => {
    expect(entrada().getAttribute('role')).toBe('combobox');
    expect(entrada().getAttribute('aria-expanded')).toBe('false');
    expect(el().querySelector('[role="listbox"]')).toBeNull();
  });

  it('al enfocar se abre y trae los primeros productos', () => {
    entrada().dispatchEvent(new Event('focus'));
    fixture.detectChanges();
    expect(entrada().getAttribute('aria-expanded')).toBe('true');
    expect(entrada().getAttribute('aria-controls')).toBe(el().querySelector('[role="listbox"]')!.id);
    productos().flush({ contenido: [prod(1, 'CAB-1', 'Cable')], pagina: 0, tamano: 15, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    expect(opciones().length).toBe(1);
  });

  it('al enfocar sin escribir pide la primera página de 15 sin texto, y al borrar lo escrito vuelve a ella', () => {
    entrada().dispatchEvent(new Event('focus'));
    const r = productos();
    expect(r.request.params.get('texto')).toBeNull();
    expect(r.request.params.get('size')).toBe('15');
    r.flush({ contenido: [prod(1, 'CAB-1', 'Cable')] });
    escribir('c');
    productos().flush({ contenido: [] });
    escribir('');
    const pendientes = backend.match(r => r.url === '/api/productos');
    const otra = pendientes[pendientes.length - 1];
    expect(otra.request.params.get('texto')).toBeNull();
    otra.flush({ contenido: [prod(1, 'CAB-1', 'Cable')] });
    fixture.detectChanges();
    expect(opciones().length).toBe(1);
  });

  it('sugiere desde 1 carácter con 250 ms de espera y muestra código, nombre y unidad', () => {
    entrada().dispatchEvent(new Event('focus'));
    productos().flush({ contenido: [] });
    escribir('c');
    const r = productos();
    expect(r.request.params.get('texto')).toBe('c');
    r.flush({ contenido: [prod(1, 'CAB-1', 'Cable 12'), prod(2, 'CAB-2', 'Cable 14')] });
    fixture.detectChanges();
    expect(opciones().length).toBe(2);
    expect(opciones()[0].textContent).toContain('CAB-1');
    expect(opciones()[0].textContent).toContain('Cable 12');
    expect(opciones()[0].textContent).toContain('UND');
  });

  it('con el teclado: flechas mueven, Enter elige y Escape cierra', async () => {
    entrada().dispatchEvent(new Event('focus'));
    productos().flush({ contenido: [] });
    escribir('cab');
    productos().flush({ contenido: [prod(1, 'CAB-1', 'Cable 12'), prod(2, 'CAB-2', 'Cable 14')] });
    fixture.detectChanges();
    expect(entrada().getAttribute('aria-activedescendant')).toBe(opciones()[0].id);
    tecla('ArrowDown');
    expect(entrada().getAttribute('aria-activedescendant')).toBe(opciones()[1].id);
    expect(opciones()[1].getAttribute('aria-selected')).toBe('true');
    tecla('ArrowUp');
    tecla('ArrowDown');
    tecla('Enter');
    expect(fixture.componentInstance.elegido()?.id).toBe(2);
    expect(entrada().getAttribute('aria-expanded')).toBe('false');
    await fixture.whenStable();
    expect(entrada().value).toBe('CAB-2 · Cable 14');

    entrada().dispatchEvent(new Event('click'));
    fixture.detectChanges();
    expect(entrada().getAttribute('aria-expanded')).toBe('true');
    tecla('Escape');
    expect(entrada().getAttribute('aria-expanded')).toBe('false');
  });

  it('elige con clic y se puede limpiar', async () => {
    entrada().dispatchEvent(new Event('focus'));
    productos().flush({ contenido: [prod(1, 'CAB-1', 'Cable 12')] });
    fixture.detectChanges();
    (opciones()[0] as HTMLElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.elegido()?.id).toBe(1);
    const limpiar = el().querySelector('.limpiar') as HTMLButtonElement;
    expect(limpiar).not.toBeNull();
    limpiar.click();
    fixture.detectChanges();
    expect(fixture.componentInstance.elegido()).toBeNull();
    await fixture.whenStable();
    expect(entrada().value).toBe('');
  });

  it('si la persona corrige un producto elegido, se emite nulo y no se pierde lo escrito', async () => {
    fixture.componentInstance.elegido.set(prod(1, 'CAB-1', 'Cable 12'));
    fixture.detectChanges();
    await fixture.whenStable();
    expect(entrada().value).toBe('CAB-1 · Cable 12');
    entrada().value = 'CAB';
    entrada().dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(fixture.componentInstance.elegido()).toBeNull();
    await fixture.whenStable();
    expect(entrada().value).toBe('CAB');
    vi.advanceTimersByTime(250);
    productos().flush({ contenido: [] });
  });
});
