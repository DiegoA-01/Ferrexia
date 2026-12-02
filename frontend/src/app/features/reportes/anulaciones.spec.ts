import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { AnulacionesReporte } from '../../core/api/modelos';
import { Anulaciones, iso, rango } from './anulaciones';

const reporte: AnulacionesReporte = {
  desde: '2026-12-02', hasta: '2026-12-02',
  pagina: {
    contenido: [{ ventaId: 8, consecutivo: 'R1-000003', ventaEn: '2026-11-01T09:00:00', anuladaEn: '2026-12-02T10:00:00', cajaId: 2, caja: 'Caja 1',
      cajeroId: 5, cajero: 'Carlos', anuladaPorId: 6, anuladaPor: 'Diana', autorizadaPor: 'Sergio', motivo: 'Se registró dos veces', total: 10000, origen: 'TURNO_CERRADO' }],
    pagina: 0, tamano: 15, totalElementos: 31, totalPaginas: 3,
  },
  totales: { anulaciones: 31, total: 310000, deTurnoCerrado: 4 },
  porPersona: [{ usuarioId: 6, nombre: 'Diana', anulaciones: 20, total: 200000 }],
  cajas: [{ id: 2, nombre: 'Caja 1' }], cajeros: [{ id: 5, nombre: 'Carlos' }], anuladores: [{ id: 6, nombre: 'Diana' }],
};

describe('rango de los filtros rápidos', () => {
  const miercoles = new Date(2026, 11, 2); // miércoles 2 de diciembre de 2026
  it('Hoy y Ayer', () => {
    expect(rango('HOY', miercoles)).toEqual(['2026-12-02', '2026-12-02']);
    expect(rango('AYER', miercoles)).toEqual(['2026-12-01', '2026-12-01']);
  });
  it('Esta semana va del lunes a hoy y Este mes del día 1 a hoy', () => {
    expect(rango('SEMANA', miercoles)).toEqual(['2026-11-30', '2026-12-02']);
    expect(rango('SEMANA', new Date(2026, 11, 6))).toEqual(['2026-11-30', '2026-12-06']);
    expect(rango('MES', miercoles)).toEqual(['2026-12-01', '2026-12-02']);
  });
  it('iso arma la fecha local', () => expect(iso(new Date(2026, 0, 5))).toBe('2026-01-05'));
});

describe('Anulaciones', () => {
  let fixture: ComponentFixture<Anulaciones>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Anulaciones);
    fixture.detectChanges();
    backend.match(r => r.url === '/api/sedes').forEach(r => r.flush([]));
  };

  afterEach(() => backend.verify());

  it('pide las anulaciones de hoy, muestra totales, personas y quién anuló y autorizó', () => {
    crear();
    const hoy = rango('HOY')[0];
    const req = backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas');
    expect(req.request.params.get('desde')).toBe(hoy);
    expect(req.request.params.get('hasta')).toBe(hoy);
    expect(req.request.params.get('page')).toBe('0');
    req.flush(reporte);
    fixture.detectChanges();
    expect(texto()).toContain('R1-000003');
    expect(texto()).toContain('Diana');
    expect(texto()).toContain('Sergio');
    expect(texto()).toContain('Se registró dos veces');
    expect(texto()).toContain('Turno cerrado');
    expect(texto()).toContain('Anulaciones por persona');
    expect(texto()).toContain('Página 1 de 3');
    const activo = (fixture.nativeElement as HTMLElement).querySelector('.rapidos .activo');
    expect(activo?.textContent).toContain('Hoy');
  });

  it('un filtro rápido cambia las fechas y vuelve a consultar; los selectores se mandan al servidor', () => {
    crear();
    backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas').flush(reporte);
    c()['cajaId'].set(2);
    c()['cajeroId'].set(5);
    c()['anuladaPorId'].set(6);
    c()['elegir']('MES');
    const req = backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas');
    expect(req.request.params.get('desde')).toBe(rango('MES')[0]);
    expect(req.request.params.get('cajaId')).toBe('2');
    expect(req.request.params.get('cajeroId')).toBe('5');
    expect(req.request.params.get('anuladaPorId')).toBe('6');
    req.flush(reporte);
    expect(c()['activo']()).toBe('MES');
  });

  it('la página siguiente se pide al servidor', () => {
    crear();
    backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas').flush(reporte);
    fixture.detectChanges();
    c()['consultar'](1);
    expect(backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas').request.params.get('page')).toBe('1');
  });

  it('exportar pide Excel o PDF con el mismo filtro', () => {
    crear();
    backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas').flush(reporte);
    c()['cajaId'].set(2);
    c()['exportar']('pdf');
    const req = backend.expectOne(r => r.url === '/api/exportaciones/reportes/ventas/anuladas');
    expect(req.request.params.get('formato')).toBe('pdf');
    expect(req.request.params.get('cajaId')).toBe('2');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['x']));
  });

  it('el detalle abre la venta en la ventana flotante', () => {
    crear();
    backend.expectOne(r => r.url === '/api/reportes/ventas/anuladas').flush(reporte);
    fixture.detectChanges();
    c()['ver'](reporte.pagina!.contenido![0]);
    backend.expectOne('/api/ventas/8').flush({
      id: 8, consecutivo: 'R1-000003', estado: 'ANULADA', caja: 'Caja 1', cajero: 'Carlos', cliente: 'Consumidor final', motivoAnulacion: 'Se registró dos veces',
      lineas: [{ nombre: 'Cable 12', codigo: 'CAB-12', cantidad: 1, unidad: 'M', precioLista: 10000, totalLinea: 10000 }], pagos: [{ medio: 'EFECTIVO', monto: 10000 }],
    });
    fixture.detectChanges();
    expect(texto()).toContain('Venta R1-000003');
    expect(texto()).toContain('Cable 12');
    expect(texto()).toContain('Efectivo');
  });
});
