import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { AvisosRfq } from './avisos-rfq';

describe('Avisos a los proveedores de una RFQ (spec 051)', () => {
  let backend: HttpTestingController;
  afterEach(() => backend.verify());

  const montar = (avisos: unknown[]) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AvisosRfq);
    fixture.componentRef.setInput('rfqId', 9);
    fixture.detectChanges();
    backend.expectOne('/api/rfqs/9/avisos').flush(avisos);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('muestra qué se le avisó a cada proveedor y por qué medio, con el texto para WhatsApp', () => {
    const html = montar([
      { id: 1, proveedor: 'Electro Sur', asunto: 'Solicitud de cotización RFQ-000009', mensaje: 'Lo invitamos a cotizar.',
        medio: 'EMAIL', destino: 'ventas@electrosur.co', creadoEn: '2026-12-02T09:00:00' },
      { id: 2, proveedor: 'Ferro Andes', asunto: 'Solicitud de cotización cancelada', mensaje: 'La RFQ-000009 fue cancelada.',
        medio: 'SIN_CORREO', creadoEn: '2026-12-02T10:00:00' },
    ]);
    const filas = [...html.querySelectorAll('.lista li')];
    expect(filas.length).toBe(2);
    expect(filas[0].textContent).toContain('Enviado a ventas@electrosur.co');
    expect(filas[1].textContent).toContain('Sin correo: envíelo por WhatsApp');
    const wa = filas[1].querySelector('a[href^="https://wa.me/"]')!.getAttribute('href')!;
    expect(decodeURIComponent(wa)).toContain('Hola Ferro Andes, Solicitud de cotización cancelada. La RFQ-000009 fue cancelada.');
  });

  it('sin avisos lo dice', () => {
    expect(montar([]).textContent).toContain('Todavía no se le ha avisado nada');
  });
});
