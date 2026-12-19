import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Tablero, TableroVentas, TableroVentasResumen } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { TableroDueno } from './tablero';

const meses = Array.from({ length: 12 }, (_, i) => {
  const fecha = new Date(2025, 11 + i, 1);
  const periodo = `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}`;
  return { periodo, ordenes: 1, subtotal: 0, impuestos: 0, total: i === 11 ? 300000 : i === 10 ? 200000 : 0 };
});

const datos: Tablero = {
  hoy: '2026-11-18', desde: '2025-12-01', gastoDoceMeses: 500000, pagadoDoceMeses: 100000, porPagarDoceMeses: 400000,
  ordenesDoceMeses: 2, gastoMesActual: 300000, gastoMesAnterior: 200000, variacionMesPct: 50, gastoPorMes: meses,
  gastoPorCategoria: [{ id: 1, nombre: 'Tornillería', ordenes: 2, subtotal: 0, impuestos: 0, total: 500000 }],
  gastoPorProveedor: [{ id: 7, nombre: 'Aceros del Valle', ordenes: 2, subtotal: 0, impuestos: 0, total: 500000 }],
  valorInventario: 900000, valorSinMovimiento: 270000, productosActivos: 3, agotados: 0, bajoMinimo: 1, diasRotacion: 90,
  productosPorClase: { ALTA: 1, MEDIA: 1, BAJA: 0, SIN_MOVIMIENTO: 1, AGOTADO: 0, SIN_ACTIVIDAD: 0 },
  masMovidos: [{ productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', categoria: 'T', unidad: 'UND', stock: 5, stockMinimo: 0,
    salidas: 90, comprado: 0, consumoDiario: 1, clase: 'ALTA', porAgotarse: true }],
  menosMovidos: [{ productoId: 4, codigo: 'BRO-03', nombre: 'Brocha', categoria: 'T', unidad: 'UND', stock: 30, stockMinimo: 0,
    salidas: 0, comprado: 0, consumoDiario: 0, valorStock: 270000, clase: 'SIN_MOVIMIENTO', porAgotarse: false }],
  reabastecerUrgentes: 1, reabastecerPedirYa: 2, reabastecerPronto: 1,
  porPedir: [{ productoId: 1, codigo: 'TOR-01', nombre: 'Tornillo', categoria: 'T', unidad: 'UND', stock: 5, stockMinimo: 0,
    porRecibir: 0, enSolicitudes: 0, consumoDiario: 1, plazoEntregaDias: 6, plazoPropio: false, diasSeguridad: 2,
    entregasHistoricas: 0, llegadaSiPidoHoy: '2026-11-26', puntoPedido: 12, cantidadSugerida: 37, estado: 'URGENTE',
    motivo: 'Se acaba antes de que llegue.' }],
};

const ventas: TableroVentas = {
  hoy: '2026-11-18', desdeMes: '2026-11-01', ventasHoy: 40000, numeroVentasHoy: 2, ventasMes: 900000, numeroVentasMes: 30,
  ticketPromedioMes: 30000, margenMes: 200000, margenMesPct: 22, masVendidos: [], porMedio: [], porCajero: [],
  diferenciaCajaMes: 0, faltantesMes: 0, turnosPorAprobar: 2,
};

const resumen = (extra: Partial<TableroVentasResumen> = {}): TableroVentasResumen => ({
  periodo: 'HOY', desde: '2026-11-18', hasta: '2026-11-18', dias: 1, neto: 40000, ventas: 2, ticketPromedio: 20000, anuladas: 1,
  meta: 80000, promedio30: 0, referencia: 'META', objetivo: 80000, avancePct: 50, serie: [
    { clave: '09', etiqueta: '9 a. m.', neto: 10000 }, { clave: '15', etiqueta: '3 p. m.', neto: 30000 }],
  totalSerie: 40000, porMedio: [{ medio: 'EFECTIVO', nombre: 'Efectivo', neto: 20000 },
    { medio: 'TARJETA_CREDITO', nombre: 'Tarjeta crédito', neto: 20000 }], pico: { clave: '15', etiqueta: '3 p. m.', neto: 30000 },
  ...extra,
});

/** Sesión mínima: roles, permisos y módulos apagados. */
const sesionCon = (roles: string[], permisos: string[], apagados: string[]) => ({
  empresa: signal({ razonSocial: 'Ferretería Demo' }),
  usuario: signal({ nombre: 'Dueño Ferretería', correo: 'a@x.co', roles }),
  tieneRol: (r?: readonly string[]) => !r?.length || r.some(x => roles.includes(x)),
  tienePermiso: (p: string) => permisos.includes(p),
  tieneModulo: (m?: string) => !m || !apagados.includes(m),
});

describe('Tablero', () => {
  let fixture: ComponentFixture<TableroDueno>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;
  const texto = () => html().textContent ?? '';

  /** Monta el tablero con la sesión dada y responde el tablero de compras e inventario y la lista de sedes. */
  const montar = (roles: string[], permisos: string[], apagados: string[]) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(),
      provideHttpClientTesting(), { provide: SesionService, useValue: sesionCon(roles, permisos, apagados) }] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TableroDueno);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/reportes/tablero').flush(datos);
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/sedes').flush([]);   // selector de sede
  };

  /** El dueño con todo encendido: ventas, compras y órdenes y pagos. Responde lo que pide al abrir. */
  const montarDueno = (permisos = ['REPORTE_VENTAS_DUENO', 'PEDIDO_INTERNO_VER_TODOS'], resumenInicial = resumen()) => {
    montar(['ADMIN_SISTEMA', 'AUDITOR'], permisos, []);
    backend.expectOne(r => r.url === '/api/reportes/tablero/ventas').flush(ventas);
    backend.expectOne(r => r.url === '/api/reportes/tablero/ventas/resumen').flush(resumenInicial);
    backend.expectOne(r => r.url === '/api/solicitudes/pendientes-aprobacion').flush({ contenido: [], totalElementos: 3 });
    backend.expectOne(r => r.url === '/api/facturas').flush({ contenido: [], totalElementos: 1 });
    if (permisos.includes('PEDIDO_INTERNO_VER_TODOS')) {
      backend.expectOne(r => r.url === '/api/pedidos-internos').flush({ contenido: [], totalElementos: 4 });
    }
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  describe('compras e inventario, sin el módulo de ventas', () => {
    it('muestra las cifras que calcula el backend, sin recalcularlas', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      expect(texto()).toContain('$ 300.000');
      expect(texto()).toContain('50 %');
      expect(texto()).toContain('$ 270.000');
      expect(texto()).toContain('Se acaba antes de que llegue.');
      expect(texto()).toContain('ventas, ingresos y márgenes');
      expect(html().querySelector('[role="tablist"]')).toBeNull();
    }, 15000); // con toda la suite en paralelo pasa de los 5 s (sola tarda ~1 s)

    it('sin el módulo de ventas no pide el medidor ni la gráfica, y conserva todos los bloques de compras e inventario', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      for (const titulo of ['Compras mensuales', 'Gasto por categoría', 'Principales proveedores', 'Rotación del inventario',
        'Productos con más salidas', 'Productos sin rotación', 'Productos por reabastecer', 'Compras de los últimos 12 meses',
        'Cuentas por pagar a proveedores', 'Valor del inventario']) {
        expect(texto(), titulo).toContain(titulo);
      }
    });

    it('dibuja doce barras con el mes actual resaltado y el más alto al 100 %', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      const barras = c()['barras']();
      expect(barras.length).toBe(12);
      expect(barras[11].actual).toBe(true);
      expect(barras[11].alto).toBe(100);
      expect(barras[0].etiqueta).toBe('dic');
      expect(barras[1].etiqueta).toBe('ene 26');
    });

    it('al elegir una sede vuelve a pedir el tablero solo de esa sede', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      c()['cambiarSede'](4);
      const req = backend.expectOne(r => r.url === '/api/reportes/tablero');
      expect(req.request.params.get('sedeId')).toBe('4');
      req.flush({ ...datos, sedeId: 4, gastoPorSede: [] });
      fixture.detectChanges();
      expect(texto()).toContain('Vista de una sede');
      expect(texto()).not.toContain('bajo el mínimo');
    });

    it('en toda la empresa compara las compras por sede cuando hay más de una', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      c()['datos'].set({ ...datos, sedeId: undefined, gastoPorSede: [
        { id: 1, nombre: 'Principal', ordenes: 2, subtotal: 0, impuestos: 0, total: 400000 },
        { id: 2, nombre: 'Norte', ordenes: 1, subtotal: 0, impuestos: 0, total: 100000 },
      ] });
      fixture.detectChanges();
      expect(texto()).toContain('Compras por sede');
      expect(texto()).toContain('Norte');
    });

    it('reparte la barra de rotación por cantidad de productos', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      expect(c()['totalClases']()).toBe(3);
      expect(Math.round(c()['parte']('ALTA'))).toBe(33);
    });
  });

  describe('ventas: medidor, pestañas y gráfica (spec 040)', () => {
    it('muestra el saludo, las pestañas Hoy / Semana / Mes y el medidor con lo que calculó el backend', () => {
      montarDueno();
      expect(texto()).toMatch(/(Buen día|Buenas tardes|Buenas noches), Dueño/);
      const pestanas = [...html().querySelectorAll('[role="tablist"] [role="tab"]')];
      expect(pestanas.map(p => p.textContent?.trim())).toEqual(['Hoy', 'Semana', 'Mes']);
      expect(pestanas[0].getAttribute('aria-selected')).toBe('true');
      expect(texto()).toContain('50 %');
      expect(texto()).toContain('$ 40.000');
      expect(texto()).toContain('$ 80.000');
      expect(texto()).toContain('Ticket medio');
      expect(texto()).toContain('Anuladas');
    });

    it('las pestañas cambian el periodo y piden de nuevo el resumen', () => {
      montarDueno();
      const semana = [...html().querySelectorAll<HTMLButtonElement>('[role="tab"]')].find(b => b.textContent?.trim() === 'Semana')!;
      semana.click();
      const req = backend.expectOne(r => r.url === '/api/reportes/tablero/ventas/resumen');
      expect(req.request.params.get('periodo')).toBe('SEMANA');
      req.flush(resumen({ periodo: 'SEMANA', dias: 3 }));
      fixture.detectChanges();
      expect(c()['periodo']()).toBe('SEMANA');
      expect(texto()).toContain('Día pico');
      expect(texto()).toContain('Ventas por día');
    });

    it('el medidor dice "meta" cuando hay meta y "promedio de 30 días" cuando no', () => {
      montarDueno();
      expect(html().querySelector('.referencia')?.textContent?.trim()).toBe('meta');
      c()['resumen'].set(resumen({ meta: undefined, referencia: 'PROMEDIO', promedio30: 80000 }));
      fixture.detectChanges();
      expect(html().querySelector('.referencia')?.textContent?.trim()).toBe('promedio de 30 días');
    });

    it('sin meta ni historial no inventa un porcentaje', () => {
      montarDueno(undefined, resumen({ meta: undefined, referencia: undefined, objetivo: undefined, avancePct: undefined }));
      expect(html().querySelector('.avance')?.textContent?.trim()).toBe('—');
      expect(texto()).toContain('Sin meta ni historial');
    });

    it('el filtro de medio pide la gráfica de ese medio; Todas y cambiar de pestaña lo quitan', () => {
      montarDueno();
      const chip = [...html().querySelectorAll<HTMLButtonElement>('.chip-medio')].find(b => b.textContent?.includes('Efectivo'))!;
      chip.click();
      const req = backend.expectOne(r => r.url === '/api/reportes/tablero/ventas/resumen');
      expect(req.request.params.get('medio')).toBe('EFECTIVO');
      req.flush(resumen({ medio: 'EFECTIVO', totalSerie: 20000 }));
      fixture.detectChanges();
      const activo = html().querySelector('.chip-medio.activo');
      expect(activo?.textContent).toContain('Efectivo');
      expect(activo?.getAttribute('aria-pressed')).toBe('true');
      expect(texto()).toContain('Total del medio');

      c()['cambiarPeriodo']('MES');
      const mes = backend.expectOne(r => r.url === '/api/reportes/tablero/ventas/resumen');
      expect(mes.request.params.has('medio')).toBe(false);
      mes.flush(resumen({ periodo: 'MES' }));
    });

    it('la barra pico va en negro y las barras tienen el alto proporcional a la más alta', () => {
      montarDueno();
      const barras = c()['barrasVentas']();
      expect(barras.length).toBe(2);
      expect(barras[1].pico).toBe(true);
      expect(barras[1].alto).toBe(100);
      expect(Math.round(barras[0].alto)).toBe(33);
      expect(html().querySelectorAll('.ventas-barras .barra-vertical.pico').length).toBe(1);
    });
  });

  describe('Requiere tu atención', () => {
    it('suma lo pendiente con su enlace a cada pantalla', () => {
      montarDueno();
      const filas = [...html().querySelectorAll('.atencion .fila-atencion')];
      expect(filas.map(f => f.getAttribute('href'))).toEqual(['/app/caja', '/app/inventario', '/app/pedidos', '/app/solicitudes', '/app/ordenes']);
      expect(html().querySelector('.atencion .insignia')?.textContent?.trim()).toBe('11');   // 2 + 1 + 4 + 3 + 1
      expect(texto()).toContain('2 turnos con diferencia');
      expect(texto()).toContain('4 pedidos internos por tomar');
    });

    it('sin el permiso de ver todos los pedidos internos no los pide ni los muestra', () => {
      montarDueno(['REPORTE_VENTAS_DUENO']);
      expect(texto()).not.toContain('pedidos internos por tomar');
      expect(texto()).toContain('3 solicitudes por aprobar');
    });

    it('sin el módulo de ventas no muestra los turnos por aprobar', () => {
      montar(['ADMIN_COMPRAS'], [], ['VENTAS', 'COMPRAS', 'ORDENES_PAGOS']);
      expect(c()['atencion']().map((a: { ruta: string }) => a.ruta)).toEqual(['/app/inventario']);
    });
  });
});
