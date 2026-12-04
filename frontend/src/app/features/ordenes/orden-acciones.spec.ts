import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Orden, OfertaContrato } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { OrdenDetalle } from './orden-detalle';
import { OrdenDirecta } from './orden-directa';

const orden = (extra: Partial<Orden> = {}): Orden => ({
  id: 9, consecutivo: 'OC-000009', version: 1, estado: 'EMITIDA', proveedorRazonSocial: 'Eléctricos del Norte', bodegaDestinoId: 1, bodegaDestinoNombre: 'Central',
  lugarEntrega: 'Central', fechaEntregaEsperada: '2026-11-25', total: 1000000, creadoEn: '2026-11-18T09:00:00',
  lineas: [{ id: 41, productoNombre: 'Cable', unidad: 'm', cantidad: 100 }, { id: 42, productoNombre: 'Breaker', unidad: 'und', cantidad: 10 }], ...extra,
});

describe('Orden: cancelar y nueva versión', () => {
  let fixture: ComponentFixture<OrdenDetalle>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = (roles: string[], o: Orden = orden()) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Comprador', correo: 'c@x.co', roles });
    fixture = TestBed.createComponent(OrdenDetalle);
    fixture.componentRef.setInput('id', '9');
    fixture.detectChanges();
    backend.expectOne('/api/ordenes/9').flush(o);
    backend.expectOne('/api/ordenes/9/facturas').flush([]);
    backend.expectOne('/api/ordenes/9/pagos').flush({ pagos: [] });
    backend.expectOne('/api/ordenes/9/recepciones').flush({ lineas: [], recepciones: [] });
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('el comprador ve los botones mientras la orden no se despacha', () => {
    crear(['COMPRADOR']);

    expect(texto()).toContain('Nueva versión');
    expect(texto()).toContain('Cancelar orden');
  });

  it('spec 045: la línea pedida por presentación muestra la cantidad y el precio que calculó el servidor', () => {
    crear(['COMPRADOR'], orden({ lineas: [{ id: 41, productoNombre: 'Cable', unidad: 'UND', cantidad: 200, precioUnitario: 100, subtotal: 20000,
      presentacionNombre: 'Caja de 100', presentacionUnidades: 100, cantidadPresentaciones: 2, precioPresentacion: 10000 }] }));

    expect(texto()).toContain('2 Caja de 100 (200 UND)');
    expect(texto()).toContain('$ 10.000 por Caja de 100');
  });

  it('no los ve si la orden ya se despachó ni si es otro rol', () => {
    crear(['COMPRADOR'], orden({ estado: 'DESPACHADA' }));
    expect(texto()).not.toContain('Nueva versión');
  });

  it('spec 031: quien gestiona órdenes registra la respuesta del proveedor y le envía la orden', () => {
    crear(['COMPRADOR']);
    TestBed.inject(SesionService).permisos.set(new Set(['ORDEN_GESTIONAR']));
    fixture.detectChanges();
    expect(texto()).toContain('Respuesta del proveedor');
    expect(texto()).toContain('Enviar al proveedor');

    c()['registrarProveedor']('rechazar');
    backend.expectNone('/api/ordenes/9/proveedor/rechazar'); // sin motivo no se manda

    c()['notaProveedor'].set('Guía 55');
    c()['registrarProveedor']('aceptar');
    const r = backend.expectOne('/api/ordenes/9/proveedor/aceptar');
    expect(r.request.body).toEqual({ observacion: 'Guía 55' });
    r.flush(orden({ estado: 'ACEPTADA_PROVEEDOR' }));
    backend.expectOne('/api/ordenes/9').flush(orden({ estado: 'ACEPTADA_PROVEEDOR' }));
    backend.expectOne('/api/ordenes/9/facturas').flush([]);
    backend.expectOne('/api/ordenes/9/pagos').flush({ pagos: [] });
    backend.expectOne('/api/ordenes/9/recepciones').flush({ lineas: [], recepciones: [] });
    fixture.detectChanges();
    expect(texto()).toContain('Está preparando');

    c()['enviarAlProveedor']();
    backend.expectOne('/api/ordenes/9/enviar-proveedor').flush({ para: 'ventas@norte.com' });
  });

  it('sin el permiso no se registra la respuesta del proveedor', () => {
    crear(['ALMACENISTA']);
    expect(texto()).not.toContain('Respuesta del proveedor');
    expect(texto()).not.toContain('Enviar al proveedor');
  });

  describe('factura en revisión: cada botón por su permiso', () => {
    const enRevision = { id: 5, estado: 'EN_REVISION', numero: 'FV-1', total: 1000000, esperadoTotal: 900000, diferencia: 100000, creadoEn: '2026-11-20T10:00:00' };
    const verFactura = (permisos: string[]) => {
      TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
      backend = TestBed.inject(HttpTestingController);
      const sesion = TestBed.inject(SesionService);
      sesion.usuario.set({ id: 3, nombre: 'Jefe', correo: 'j@x.co', roles: ['ROL_PROPIO'] });
      sesion.permisos.set(new Set(permisos));
      fixture = TestBed.createComponent(OrdenDetalle);
      fixture.componentRef.setInput('id', '9');
      fixture.detectChanges();
      backend.expectOne('/api/ordenes/9').flush(orden({ estado: 'RECIBIDA_TOTAL' }));
      backend.expectOne('/api/ordenes/9/facturas').flush([enRevision]);
      backend.expectOne('/api/ordenes/9/pagos').flush({ pagos: [] });
      backend.expectOne('/api/ordenes/9/recepciones').flush({ lineas: [], recepciones: [] });
      fixture.detectChanges();
    };

    it('con solo FACTURA_ANULAR ve anular y no aprobar', () => {
      verFactura(['FACTURA_ANULAR']);
      expect(texto()).toContain('Anular y pedir nota crédito');
      expect(texto()).not.toContain('Aprobar factura con motivo');
    });

    it('con solo FACTURA_APROBAR ve aprobar y no anular', () => {
      verFactura(['FACTURA_APROBAR']);
      expect(texto()).toContain('Aprobar factura con motivo');
      expect(texto()).not.toContain('Anular y pedir nota crédito');
    });

    it('sin ninguno de los dos permisos no ve ningún botón', () => {
      verFactura([]);
      expect(texto()).not.toContain('Anular y pedir nota crédito');
      expect(texto()).not.toContain('Aprobar factura con motivo');
    });
  });

  it('otro rol no ve los botones de cambio', () => {
    crear(['ALMACENISTA']);
    expect(texto()).not.toContain('Cancelar orden');
  });

  it('cancelar, nueva versión y registrar pago se abren en ventanas de vidrio y se cierran', () => {
    crear(['COMPRADOR', 'ADMINISTRATIVO']);
    const ventana = () => (fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]');
    const abrirYVer = (abrir: () => void, titulo: string) => {
      abrir();
      fixture.detectChanges();
      expect(ventana()?.querySelector('h2')?.textContent).toContain(titulo);
    };

    abrirYVer(() => c()['abrirCambio']('cancelar'), 'Cancelar la orden OC-000009');
    c()['cerrarCambio']();
    fixture.detectChanges();
    expect(ventana()).toBeNull();

    abrirYVer(() => c()['abrirCambio']('version'), 'Nueva versión de OC-000009');
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 1, nombre: 'Central', activo: true }]);
    c()['cerrarCambio']();
    fixture.detectChanges();
    expect(ventana()).toBeNull();

    abrirYVer(() => c()['mostrarPago'].set(true), 'Registrar pago');
    c()['cerrarPago']();
    fixture.detectChanges();
    expect(ventana()).toBeNull();
  });

  it('cancelar exige un motivo y lo manda como observación', () => {
    crear(['COMPRADOR']);
    c()['abrirCambio']('cancelar');
    c()['motivoCambio'].set('no');
    c()['cancelarOrden']();
    backend.expectNone('/api/ordenes/9/cancelar');

    c()['motivoCambio'].set('El proveedor no cumple la fecha');
    c()['cancelarOrden']();
    const p = backend.expectOne('/api/ordenes/9/cancelar');
    expect(p.request.body).toEqual({ observacion: 'El proveedor no cumple la fecha' });
    p.flush(orden({ estado: 'CANCELADA' }));
    backend.expectOne('/api/ordenes/9').flush(orden({ estado: 'CANCELADA' }));
    backend.expectOne('/api/ordenes/9/facturas').flush([]);
    backend.expectOne('/api/ordenes/9/pagos').flush({ pagos: [] });
    backend.expectOne('/api/ordenes/9/recepciones').flush({ lineas: [], recepciones: [] });
  });

  it('la versión nueva manda solo lo que cambió y no sale sin cambios ni sin motivo', () => {
    crear(['COMPRADOR']);
    c()['abrirCambio']('version');
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 1, nombre: 'Central', activo: true }]);

    c()['motivoCambio'].set('Cliente pidió menos');
    c()['crearVersion']();                         // sin cambios
    backend.expectNone('/api/ordenes/9/version');

    c()['cambiarCantidad'](41, 60);
    c()['versionFecha'].set('2026-12-01');
    c()['motivoCambio'].set('no');
    c()['crearVersion']();                         // motivo corto
    backend.expectNone('/api/ordenes/9/version');

    c()['motivoCambio'].set('Cliente pidió menos');
    c()['crearVersion']();
    const p = backend.expectOne('/api/ordenes/9/version');
    expect(p.request.body).toEqual({ motivo: 'Cliente pidió menos', bodegaDestinoId: undefined, lugarEntrega: undefined,
      fechaEntregaEsperada: '2026-12-01', cantidades: [{ lineaId: 41, cantidad: 60 }] });
    p.flush(orden({ id: 10, version: 2 }));
  });
});

describe('Orden directa por contrato', () => {
  let fixture: ComponentFixture<OrdenDirecta>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const oferta = (extra: Partial<OfertaContrato>): OfertaContrato => ({
    contratoId: 1, numero: 'CT-001', proveedorRazonSocial: 'Eléctricos del Norte', vigenteHasta: '2027-01-31', cubreTodo: true, productosSinCubrir: [],
    dentroDelTope: true, dentroDeLoAprobado: true, proveedorHabilitado: true, puedeEmitirse: true, subtotal: 900000, impuestos: 171000, total: 1071000, montoAprobado: 1200000, lineas: [], ...extra,
  });

  const crear = () => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OrdenDirecta);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/solicitudes').flush({ contenido: [{ id: 7, consecutivo: 'SC-000007', fechaRequerida: '2026-11-30' }], pagina: 0, tamano: 50, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 1, nombre: 'Central', activo: true }]);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('busca los contratos de la solicitud y deja elegido el primero que se puede emitir', () => {
    crear();
    c()['elegirSolicitud'](7);
    const p = backend.expectOne(r => r.url === '/api/contratos/ofertas');
    expect(p.request.params.get('solicitudId')).toBe('7');
    p.flush([oferta({ contratoId: 1, puedeEmitirse: false, cubreTodo: false, productosSinCubrir: ['Breaker'] }), oferta({ contratoId: 2, numero: 'CT-002' })]);
    fixture.detectChanges();

    expect(c()['elegido']()).toBe(2);
    expect(texto()).toContain('No cubre: Breaker');
    expect(texto()).toContain('Se puede emitir');
  });

  it('con ?solicitud= elige esa solicitud al abrir y dice "Proveedor no habilitado" en la oferta no emitible', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OrdenDirecta);
    fixture.componentRef.setInput('solicitud', '7');
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/solicitudes').flush({ contenido: [{ id: 7, consecutivo: 'SC-000007', fechaRequerida: '2026-11-30' }], pagina: 0, tamano: 50, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/bodegas').flush([]);
    const p = backend.expectOne(r => r.url === '/api/contratos/ofertas');
    expect(p.request.params.get('solicitudId')).toBe('7');
    p.flush([oferta({ puedeEmitirse: false, proveedorHabilitado: false })]);
    fixture.detectChanges();

    expect(c()['solicitudId']()).toBe(7);
    expect(texto()).toContain('Proveedor no habilitado');
  });

  it('sin contratos que la cubran explica que se cotiza normal', () => {
    crear();
    c()['elegirSolicitud'](7);
    backend.expectOne(r => r.url === '/api/contratos/ofertas').flush([]);
    fixture.detectChanges();

    expect(texto()).toContain('Se cotiza normalmente');
  });

  it('emite con el contrato, la bodega, el lugar y la fecha; no sale si falta algo', () => {
    crear();
    c()['elegirSolicitud'](7);
    backend.expectOne(r => r.url === '/api/contratos/ofertas').flush([oferta({ contratoId: 2 })]);
    c()['emitir']();
    backend.expectNone('/api/ordenes/directa');

    c()['elegirBodega'](1);
    c()['fecha'].set('2026-11-25');
    c()['emitir']();
    const p = backend.expectOne('/api/ordenes/directa');
    expect(p.request.body).toEqual({ solicitudId: 7, contratoId: 2, bodegaDestinoId: 1, lugarEntrega: 'Central', fechaEntregaEsperada: '2026-11-25' });
    p.flush({ id: 11, consecutivo: 'OC-000011' });
  });
});
