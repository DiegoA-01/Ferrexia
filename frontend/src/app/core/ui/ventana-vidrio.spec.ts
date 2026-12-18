import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import { VentanaVidrio } from './ventana-vidrio';

@Component({
  imports: [VentanaVidrio],
  template: `
    <sc-ventana-vidrio titulo="Venta C1-000001" [abierta]="abierta()" [bloquearCierre]="bloqueo()" (cerrar)="cierres.set(cierres() + 1)">
      <button acciones type="button" id="accion">Acción</button>
      <span subtitulo id="sub">Creada el 01 dic</span>
      <div cifra id="cifra"><span>Monto estimado</span><strong>$ 10</strong></div>
      <div franja class="franja-datos" id="franja">Datos</div>
      <p id="contenido">Cuerpo</p>
      <button pie type="button" id="pie-boton">Guardar</button>
    </sc-ventana-vidrio>`,
})
class Anfitrion {
  readonly abierta = signal(true);
  readonly bloqueo = signal(false);
  readonly cierres = signal(0);
}

@Component({
  imports: [VentanaVidrio],
  template: `<sc-ventana-vidrio titulo="Simple" [abierta]="true"><p>Cuerpo</p></sc-ventana-vidrio>`,
})
class Vacia {}

describe('Ventana de vidrio', () => {
  let fixture: ComponentFixture<Anfitrion>;
  const raiz = () => fixture.nativeElement as HTMLElement;
  const crear = () => {
    fixture = TestBed.createComponent(Anfitrion);
    fixture.detectChanges();
  };
  const actualizar = () => fixture.detectChanges();

  it('cerrada no pinta nada y abierta muestra el diálogo con su título, acciones y contenido', () => {
    crear();
    fixture.componentInstance.abierta.set(false);
    actualizar();
    expect(raiz().querySelector('[role="dialog"]')).toBeNull();
    fixture.componentInstance.abierta.set(true);
    actualizar();
    const d = raiz().querySelector('[role="dialog"]')!;
    expect(d.getAttribute('aria-modal')).toBe('true');
    expect(d.getAttribute('aria-labelledby')).toBe(d.querySelector('h2')!.id);
    expect(d.querySelector('h2')!.textContent).toContain('Venta C1-000001');
    expect(d.querySelector('#accion')).not.toBeNull();
    expect(d.querySelector('#contenido')!.textContent).toBe('Cuerpo');
  });

  it('la X vive en la cabecera fija y el pie proyectado queda fuera del cuerpo desplazable', () => {
    crear();
    const x = raiz().querySelector('button[aria-label="Cerrar la ventana"]')!;
    expect(x.closest('.enc-vidrio')).not.toBeNull();
    expect(x.closest('.cuerpo-vidrio')).toBeNull();
    const pie = raiz().querySelector('#pie-boton')!;
    expect(pie.closest('.pie-vidrio')).not.toBeNull();
    expect(pie.closest('.cuerpo-vidrio')).toBeNull();
    expect(raiz().querySelector('#contenido')!.closest('.cuerpo-vidrio')).not.toBeNull();
  });

  it('subtítulo y cifra van en el encabezado y la franja entre encabezado y cuerpo', () => {
    crear();
    expect(raiz().querySelector('#sub')!.closest('.enc-vidrio')).not.toBeNull();
    expect(raiz().querySelector('#cifra')!.closest('.enc-vidrio')).not.toBeNull();
    const franja = raiz().querySelector('#franja')!.closest('.franja-vidrio')!;
    expect(franja.closest('.cuerpo-vidrio')).toBeNull();
    expect(franja.previousElementSibling!.classList).toContain('enc-vidrio');
    expect(franja.nextElementSibling!.classList).toContain('cuerpo-vidrio');
  });

  it('sin subtítulo, cifra ni franja esos contenedores quedan vacíos (CSS :empty los oculta)', () => {
    const f = TestBed.createComponent(Vacia);
    f.detectChanges();
    const r = f.nativeElement as HTMLElement;
    for (const c of ['.sub-vidrio', '.cifra-vidrio', '.franja-vidrio']) {
      expect(r.querySelector(c)!.childNodes.length).toBe(0);
    }
  });

  it('la X pide cerrar', () => {
    crear();
    raiz().querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    expect(fixture.componentInstance.cierres()).toBe(1);
  });

  it('Escape pide cerrar solo si está abierta', () => {
    crear();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(fixture.componentInstance.cierres()).toBe(1);
    fixture.componentInstance.abierta.set(false);
    actualizar();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(fixture.componentInstance.cierres()).toBe(1);
  });

  it('el clic en el fondo cierra, el clic dentro de la tarjeta no', () => {
    crear();
    raiz().querySelector<HTMLElement>('.modal-vidrio')!.click();
    expect(fixture.componentInstance.cierres()).toBe(0);
    raiz().querySelector<HTMLElement>('.velo-vidrio')!.click();
    expect(fixture.componentInstance.cierres()).toBe(1);
  });

  it('con bloquearCierre el fondo no cierra, pero la X sí', () => {
    crear();
    fixture.componentInstance.bloqueo.set(true);
    actualizar();
    raiz().querySelector<HTMLElement>('.velo-vidrio')!.click();
    expect(fixture.componentInstance.cierres()).toBe(0);
    raiz().querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    expect(fixture.componentInstance.cierres()).toBe(1);
  });
});
