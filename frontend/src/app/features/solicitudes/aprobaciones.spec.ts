import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Aprobaciones } from './aprobaciones';

describe('Solicitudes: lista de tarjetas y detalle en ventana (spec 033)', () => {
  let backend: HttpTestingController;
  afterEach(() => backend.verify());

  /** Monta la pantalla con una solicitud en la lista; el detalle no se pide hasta hacer clic. */
  function montar(roles: string[], estado: string, usuarioId = 10, permisos: string[] = [], dueno = roles.includes('ADMIN_SISTEMA')) {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: {
          tieneRol: (r?: string[]) => !r?.length || r.some(x => roles.includes(x)),
          tienePermiso: (p: string) => ['SOLICITUD_GESTIONAR', 'SOLICITUD_CANCELAR', ...permisos].includes(p),
          tieneModulo: () => true, soloLectura: () => false, esDueno: () => dueno,
          empresa: signal({ slaAprobacionHoras: 24 }), usuario: signal({ id: usuarioId, nombre: 'Sara' }),
        } }],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Aprobaciones);
    fixture.detectChanges();
    backend.expectOne('/api/centros-costo').flush([]);
    backend.expectOne(r => r.url.startsWith('/api/politicas')).flush([]);
    const pagina = { contenido: [{ id: 3, consecutivo: 'SOL-000003', estado, usuarioSolicitanteId: 10 }],
      pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 };
    if (roles.includes('APROBADOR')) {
      // quien aprueba abre en la pestaña de pendientes
      backend.expectOne(r => r.url === '/api/solicitudes/pendientes-aprobacion').flush(pagina);
    } else {
      backend.expectOne(r => r.url === '/api/solicitudes').flush(pagina);
      backend.expectOne(r => r.url === '/api/solicitudes/pendientes-aprobacion').flush({ contenido: [], totalElementos: 0 });
    }
    fixture.detectChanges();
    return fixture;
  }

  /** Hace clic en la tarjeta y responde el detalle. */
  function abrirTarjeta(fixture: ReturnType<typeof montar>, estado: string) {
    (fixture.nativeElement.querySelector('.tarjeta-sol') as HTMLButtonElement).click();
    backend.expectOne('/api/solicitudes/3/recorrido').flush([]);
    backend.expectOne('/api/solicitudes/3').flush({ id: 3, consecutivo: 'SOL-000003', estado, usuarioSolicitanteId: 10,
      lineas: [{ id: 1, productoNombre: 'Martillo', productoCodigo: 'MAR-1', cantidad: 2, unidadCodigo: 'UN', costoReferencia: 5000 }],
      aprobaciones: [] });
    fixture.detectChanges();
  }

  it('clic en la tarjeta abre el diálogo con consecutivo y productos; las acciones dependen del permiso y se cierra con la X', () => {
    const fixture = montar(['SOLICITANTE'], 'BORRADOR');
    const html = fixture.nativeElement as HTMLElement;
    expect(html.querySelector('[role="dialog"]')).toBeNull();
    abrirTarjeta(fixture, 'BORRADOR');
    const dialogo = html.querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).toContain('SOL-000003');
    expect(dialogo.textContent).toContain('Martillo');
    expect(dialogo.textContent).toContain('Cambiar o quitar productos y enviar');
    expect(dialogo.textContent).toContain('Cancelar solicitud');
    expect(dialogo.textContent).not.toContain('Aprobar');
    (dialogo.querySelector('button[aria-label="Cerrar la ventana"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(html.querySelector('[role="dialog"]')).toBeNull();
  });

  it('el aprobador ve las acciones de decisión dentro del diálogo', () => {
    const fixture = montar(['APROBADOR'], 'PENDIENTE_APROBACION', 99);
    abrirTarjeta(fixture, 'PENDIENTE_APROBACION');
    const dialogo = (fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).toContain('Aprobar');
    expect(dialogo.textContent).toContain('Devolver al solicitante');
    expect(dialogo.textContent).toContain('Rechazar');
  });

  it('el Dueño ve el aviso en lo suyo y no puede aprobar sin escribir la observación (D30)', () => {
    const fixture = montar(['ADMIN_SISTEMA', 'APROBADOR'], 'PENDIENTE_APROBACION', 10);
    abrirTarjeta(fixture, 'PENDIENTE_APROBACION');
    backend.expectOne('/api/usuarios/10').flush({ id: 10, nombreCompleto: 'Sara' }); // el Dueño consulta el nombre
    fixture.detectChanges();
    const html = fixture.nativeElement as HTMLElement;
    const dialogo = html.querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).toContain('Es tuya: al aprobarla queda como autoaprobación');
    const botones = [...dialogo.querySelectorAll('button')] as HTMLButtonElement[];
    const aprobar = botones.find(b => b.textContent?.includes('Aprobar'))!;
    expect(aprobar.disabled).toBe(true);
    expect(botones.find(b => b.textContent?.includes('Rechazar'))!.disabled).toBe(true);

    const caja = dialogo.querySelector('#obs') as HTMLTextAreaElement;
    caja.value = 'Compra urgente de la obra';
    caja.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(aprobar.disabled).toBe(false);
  });

  /** Abre una solicitud APROBADA y responde las ofertas de contrato (si se pidieron). */
  function abrirAprobada(fixture: ReturnType<typeof montar>, ofertas: unknown[] | 'falla' | null) {
    abrirTarjeta(fixture, 'APROBADA');
    if (ofertas === null) {
      backend.expectNone(r => r.url === '/api/contratos/ofertas');
    } else {
      const p = backend.expectOne(r => r.url === '/api/contratos/ofertas');
      expect(p.request.params.get('solicitudId')).toBe('3');
      if (ofertas === 'falla') {
        p.flush({ mensaje: 'x' }, { status: 500, statusText: 'Error' });
      } else {
        p.flush(ofertas);
      }
    }
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]') as HTMLElement;
  }

  const emitible = { contratoId: 5, numero: 'CT-5', proveedorRazonSocial: 'Tech SAS', cubreTodo: true, dentroDelTope: true,
    dentroDeLoAprobado: true, proveedorHabilitado: true, puedeEmitirse: true };

  it('ruta sugerida: con una oferta emitible muestra la orden por contrato y el enlace a la orden directa', () => {
    const fixture = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99, ['CONTRATO_OFERTAS']);
    const dialogo = abrirAprobada(fixture, [emitible]);
    expect(dialogo.textContent).toContain('Orden por contrato (OC global)');
    expect(dialogo.textContent).toContain('Tech SAS');
    const enlace = [...dialogo.querySelectorAll('a')].find(a => a.getAttribute('href')?.includes('/app/ordenes/directa'));
    expect(enlace?.getAttribute('href')).toContain('solicitud=3');
  });

  it('ruta sugerida: sin oferta emitible dice Crear RFQ con el motivo (proveedor no habilitado incluido)', () => {
    const fixture = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99, ['CONTRATO_OFERTAS']);
    const dialogo = abrirAprobada(fixture, [{ ...emitible, puedeEmitirse: false, proveedorHabilitado: false }]);
    expect(dialogo.textContent).toContain('Crear RFQ (OC puntual)');
    expect(dialogo.textContent).toContain('el proveedor no está habilitado');
    expect(dialogo.textContent).not.toContain('Orden por contrato (OC global)');
  });

  it('ruta sugerida: sin ofertas dice que ningún contrato cubre la solicitud', () => {
    const fixture = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99, ['CONTRATO_OFERTAS']);
    const dialogo = abrirAprobada(fixture, []);
    expect(dialogo.textContent).toContain('Ningún contrato vigente cubre esta solicitud');
  });

  it('ruta sugerida: la respuesta tardía de una solicitud anterior no se pinta en la abierta ahora', () => {
    const fixture = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99, ['CONTRATO_OFERTAS']);
    abrirTarjeta(fixture, 'APROBADA');
    const p = backend.expectOne(r => r.url === '/api/contratos/ofertas');
    // la persona cambió a otra solicitud antes de que llegara la respuesta
    (fixture.componentInstance as unknown as { seleccionada: { set: (s: unknown) => void } }).seleccionada.set({ id: 4, estado: 'APROBADA' });
    p.flush([emitible]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Orden por contrato (OC global)');
  });

  it('ruta sugerida: sin CONTRATO_OFERTAS no llama a las ofertas ni muestra el bloque; si la llamada falla, tampoco', () => {
    const sin = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99);
    expect(abrirAprobada(sin, null).textContent).not.toContain('Ruta sugerida');
    TestBed.resetTestingModule();
    const falla = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 99, ['CONTRATO_OFERTAS']);
    expect(abrirAprobada(falla, 'falla').textContent).not.toContain('Ruta sugerida');
  });

  it('ruta sugerida: el solicitante (no Dueño) ve la ruta pero no el enlace a la orden directa', () => {
    const fixture = montar(['APROBADOR', 'COMPRADOR'], 'APROBADA', 10, ['CONTRATO_OFERTAS']); // la solicitud es del usuario 10
    const dialogo = abrirAprobada(fixture, [emitible]);
    expect(dialogo.textContent).toContain('Orden por contrato (OC global)');
    expect(dialogo.textContent).toContain('La orden la emite otra persona');
    expect([...dialogo.querySelectorAll('a')].some(a => a.getAttribute('href')?.includes('/app/ordenes/directa'))).toBe(false);
  });

  it('D72: un administrador que no es el dueño no puede decidir lo suyo aunque tenga ADMIN_SISTEMA', () => {
    const fixture = montar(['ADMIN_SISTEMA', 'APROBADOR'], 'PENDIENTE_APROBACION', 10, [], false);
    abrirTarjeta(fixture, 'PENDIENTE_APROBACION');
    backend.expectOne('/api/usuarios/10').flush({ id: 10, nombreCompleto: 'Sara' }); // quien administra consulta el nombre
    fixture.detectChanges();
    const dialogo = (fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).not.toContain('Es tuya: al aprobarla queda como autoaprobación');
  });

  it('quien no es el Dueño no ve acciones de decisión sobre lo suyo ni el aviso', () => {
    const fixture = montar(['APROBADOR'], 'PENDIENTE_APROBACION', 10);
    abrirTarjeta(fixture, 'PENDIENTE_APROBACION');
    const dialogo = (fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]') as HTMLElement;
    expect(dialogo.textContent).not.toContain('Es tuya');
    expect(dialogo.textContent).not.toContain('Devolver al solicitante');
  });

  it('el solicitante ve a qué proveedores pidió y el recorrido hasta la orden', () => {
    const roles = ['SOLICITANTE'];
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: {
          tieneRol: (r?: string[]) => !r?.length || r.some(x => roles.includes(x)),
          tienePermiso: (p: string) => roles.includes('SOLICITANTE') && ['SOLICITUD_GESTIONAR', 'SOLICITUD_CANCELAR'].includes(p),
          tieneModulo: () => true, soloLectura: () => false, esDueno: () => false,
          empresa: signal({ slaAprobacionHoras: 24 }), usuario: signal({ id: 10, nombre: 'Sara' }),
        } }],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Aprobaciones);
    fixture.detectChanges();
    backend.expectOne('/api/centros-costo').flush([]);
    backend.expectOne(r => r.url.startsWith('/api/politicas')).flush([]);
    backend.expectOne(r => r.url === '/api/solicitudes').flush({ contenido: [{ id: 3, consecutivo: 'SOL-000003', estado: 'EN_RFQ' }],
      pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/solicitudes/pendientes-aprobacion').flush({ contenido: [], totalElementos: 0 });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.tarjeta-sol') as HTMLButtonElement).click();
    backend.expectOne('/api/solicitudes/3/recorrido').flush([
      { fecha: '2026-11-20T09:00:00', tipo: 'SOLICITUD', titulo: 'Solicitud creada', detalle: 'SOL-000003' },
      { fecha: '2026-11-21T10:00:00', tipo: 'APROBACION', titulo: 'Aprobada por Ana' },
      { fecha: '2026-11-22T11:00:00', tipo: 'ORDEN', titulo: 'Orden OC-000004 a Ferro Andes', detalle: '$ 120000 · EMITIDA' },
    ]);
    backend.expectOne('/api/solicitudes/3').flush({ id: 3, consecutivo: 'SOL-000003', estado: 'EN_RFQ', usuarioSolicitanteId: 10,
      modoProveedor: 'ESPECIFICA', proveedores: [{ id: 7, razonSocial: 'Ferro Andes' }], lineas: [], aprobaciones: [] });
    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;
    expect(html.textContent).toContain('Se le pide a');
    expect(html.textContent).toContain('Ferro Andes');
    const pasos = [...html.querySelectorAll('.linea-tiempo li strong')].map(x => x.textContent?.trim());
    expect(pasos).toEqual(['Solicitud creada', 'Aprobada por Ana', 'Orden OC-000004 a Ferro Andes']);
  });
});
