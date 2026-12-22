import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { CategoriaParaVender, Cliente, CotizacionVenta, ProductoParaVender, Turno } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { PuntoDeVenta } from './pos';

const turno: Turno = { id: 4, cajaId: 1, caja: 'Caja 1', bodega: 'Principal', cajero: 'Pedro', estado: 'ABIERTO', baseApertura: 0, debeRetirar: false };
const cable: ProductoParaVender = { productoId: 7, codigo: 'CAB-12', codigoBarras: '770123', nombre: 'Cable 12', unidadMedidaId: 3, unidad: 'M', precio: 3700, stock: 20 };
const cotizacion = (extra: Partial<CotizacionVenta> = {}): CotizacionVenta => ({
  lineas: [{ productoId: 7, nombre: 'Cable 12', precioUnitario: 3700, totalLinea: 3700, pasaLimite: false, bajoMinimo: false }],
  subtotal: 3700, descuentoTotal: 0, impuestos: 590.76, total: 3700, redondeo: 0, totalAPagar: 3700, pagado: 0,
  requiereAutorizacionDescuento: false, requiereAutorizacionPrecio: false, ...extra,
});
const sesion = (roles: string[]) => ({ provide: SesionService,
  useValue: { tieneRol: (r: string[]) => r.some(x => roles.includes(x)), tieneModulo: () => true, soloLectura: () => false,
    empresa: signal(null),
    // spec 030: el supervisor (y quien tenga el permiso suelto) vende sin existencia
    tienePermiso: (p: string) => p === 'VENTA_SIN_EXISTENCIA' && roles.includes('SUPERVISOR_VENTAS') } });

describe('Punto de venta', () => {
  let fixture: ComponentFixture<PuntoDeVenta>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  /** @param roles roles; @param conTurno si hay turno abierto; @param configurar si se arma el TestBed aquí */
  const crear = (roles: string[], conTurno = true, configurar = true, categorias: CategoriaParaVender[] = []) => {
    if (configurar) {
      TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), sesion(roles)] });
    }
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PuntoDeVenta);
    fixture.detectChanges();
    backend.expectOne('/api/clientes/consumidor-final').flush({ id: 1, nombre: 'Consumidor final', esConsumidorFinal: true });
    backend.expectOne('/api/ventas/categorias').flush(categorias);
    if (roles.some(r => r === 'CAJERO' || r === 'SUPERVISOR_VENTAS')) {
      const actual = backend.expectOne('/api/turnos/actual');
      if (conTurno) {
        actual.flush(turno);
        backend.expectOne(r => r.url === '/api/cajas').flush([{ id: 1, bodegaId: 9 }]);
      } else {
        actual.flush({ codigo: 'NO_ENCONTRADO' }, { status: 404, statusText: 'Not Found' });
      }
    }
    fixture.detectChanges();
  };
  /** Escanea un código y agrega el producto. */
  const escanear = () => {
    c()['texto'].set('770123');
    c()['leer']();
    const busqueda = backend.expectOne(r => r.url === '/api/ventas/productos');
    expect(busqueda.request.params.get('bodegaId')).toBe('9');
    busqueda.flush([cable]);
  };
  /** @param cot respuesta del servidor; deja pasar la pausa entre teclas y responde la cotización */
  const cotizar = (cot = cotizacion()) => {
    vi.advanceTimersByTime(300);
    const r = backend.expectOne('/api/ventas/cotizar');
    r.flush(cot);
    fixture.detectChanges();
    return r;
  };

  /** Deja un pago en efectivo elegido (el cobro abre sin medio desde la spec 016). */
  const conEfectivo = () => c()['pagos'].set([{ medio: 'EFECTIVO', monto: 3700, referencia: '' }]);

  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    vi.useRealTimers();
    backend.verify();
  });

  it('sin turno abierto lleva a Mi turno', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), sesion(['CAJERO'])] });
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    crear(['CAJERO'], false, false);
    expect(ir).toHaveBeenCalledWith(['/app/caja/mi-turno']);
    expect(c()['listo']()).toBe(false);
  });

  it('spec 066: con el turno en arqueo no deja vender y lleva a Mi turno', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), sesion(['CAJERO'])] });
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PuntoDeVenta);
    fixture.detectChanges();
    backend.expectOne('/api/clientes/consumidor-final').flush({ id: 1, nombre: 'Consumidor final', esConsumidorFinal: true });
    backend.expectOne('/api/ventas/categorias').flush([]);
    backend.expectOne('/api/turnos/actual').flush({ ...turno, estado: 'EN_ARQUEO' });
    expect(ir).toHaveBeenCalledWith(['/app/caja/mi-turno']);
    expect(c()['listo']()).toBe(false);
    expect(c()['turno']()).toBeNull();
  });

  it('Enter en el lector agrega el producto y los totales son los del servidor', () => {
    crear(['CAJERO']);
    escanear();
    const r = cotizar();
    expect(r.request.body.lineas).toEqual([{ productoId: 7, unidadMedidaId: 3, cantidad: 1, descuentoPct: 0 }]);
    expect(texto()).toContain('3.700');
    // la misma lectura otra vez suma una unidad, no una línea nueva
    escanear();
    expect(c()['carrito']().length).toBe(1);
    expect(c()['carrito']()[0].cantidad).toBe(2);
    cotizar(cotizacion({ total: 7400, totalAPagar: 7400 }));
  });

  it('F9 abre el cobro y el cambio lo calcula el servidor antes de confirmar', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
    expect(c()['cobrando']()).toBe(true);
    // spec 016: abre sin medio; E elige Efectivo
    expect(c()['pagos']()[0].medio).toBeNull();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'e' }));
    expect(c()['pagos']()[0].medio).toBe('EFECTIVO');
    c()['cambiarPago'](0, 'monto', 5000);
    const r = cotizar(cotizacion({ cambio: 1300, pagado: 5000 }));
    expect(r.request.body.pagos).toEqual([{ medio: 'EFECTIVO', monto: 5000, referencia: undefined }]);
    expect(texto()).toContain('Cambio');
    expect(c()['puedeConfirmar']()).toBe(true);
  });

  it('si la red falla al cobrar, el reintento lleva la misma clave para no cobrar dos veces', () => {
    crear(['CAJERO']);
    escanear();
    cotizar(cotizacion({ cambio: 0 }));
    conEfectivo();
    const clave = c()['clave']();
    c()['confirmar']();
    backend.expectOne('/api/ventas').error(new ProgressEvent('error'), { status: 0 });
    expect(c()['reintento']()).toBe(true);
    c()['confirmar']();
    const segundo = backend.expectOne('/api/ventas');
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave);
    segundo.flush({ id: 50, consecutivo: 'C1-000001', totalAPagar: 3700, cambio: 0 });
    backend.expectOne('/api/ventas/50/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000001', lineas: [], pagos: [] } });
    backend.expectOne('/api/turnos/actual').flush(turno);
    // carrito nuevo, clave nueva
    expect(c()['vacio']()).toBe(true);
    expect(c()['clave']()).not.toBe(clave);
  });

  it('sin existencia: con el permiso ofrece vender igual con motivo y reenvía con las líneas marcadas (spec 030)', () => {
    crear(['CAJERO', 'SUPERVISOR_VENTAS']);
    escanear();
    cotizar(cotizacion({ cambio: 0 }));
    conEfectivo();
    const clave = c()['clave']();
    c()['confirmar']();
    backend.expectOne('/api/ventas').flush({ codigo: 'STOCK_INSUFICIENTE', mensaje: 'Stock insuficiente de CAB-12: disponible 0' },
      { status: 409, statusText: 'Conflict' });
    c()['cobrando'].set(true);
    fixture.detectChanges();
    expect(texto()).toContain('¿Vender igual?');
    expect(texto()).toContain('disponible 0');
    c()['motivoElegido'].set('Otro');
    c()['motivoOtro'].set(' ');
    c()['venderSinExistencia']();
    backend.expectNone('/api/ventas');
    c()['motivoElegido'].set('Se consigue afuera');
    c()['venderSinExistencia']();
    const r = backend.expectOne('/api/ventas');
    expect(r.request.headers.get('Idempotency-Key')).toBe(clave);
    expect(r.request.body.lineas[0]).toEqual(expect.objectContaining({ productoId: 7, sinExistencia: true, motivoSinExistencia: 'Se consigue afuera' }));
    r.flush({ id: 51, consecutivo: 'C1-000002', totalAPagar: 3700, cambio: 0 });
    backend.expectOne('/api/ventas/51/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000002', lineas: [], pagos: [] } });
    backend.expectOne('/api/turnos/actual').flush(turno);
    expect(c()['motivoSinExistencia']()).toBeNull();
  });

  it('domicilio (spec 032): agrega el envío, ofrece contraentrega y manda la dirección', () => {
    crear(['CAJERO']);
    escanear();
    cotizar(cotizacion({ cambio: 0 }));
    expect(c()['ordenMedios']()).not.toContain('CONTRAENTREGA');
    c()['alternarDomicilio']();
    backend.expectOne('/api/domicilios/envio').flush({ productoId: 30, codigo: 'ENVIO', nombre: 'Envío a domicilio', precio: 5000 });
    expect(c()['carrito']().map((x: { productoId: number }) => x.productoId)).toEqual([7, 30]);
    cotizar(cotizacion({ cambio: 0 }));
    expect(c()['ordenMedios']()).toContain('CONTRAENTREGA');
    c()['domDireccion'].set('Calle 10 # 4-21');
    c()['domTelefono'].set('3001234567');
    c()['pagos'].set([{ medio: 'CONTRAENTREGA', monto: 3700, referencia: '' }]);
    c()['confirmar']();
    const r = backend.expectOne('/api/ventas');
    expect(r.request.body.domicilio).toEqual({ direccion: 'Calle 10 # 4-21', telefono: '3001234567', referencia: undefined });
    r.flush({ id: 52, consecutivo: 'C1-000003', totalAPagar: 3700, cambio: 0 });
    backend.expectOne('/api/ventas/52/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000003', lineas: [], pagos: [] } });
    backend.expectOne('/api/turnos/actual').flush(turno);
    expect(c()['domicilio']()).toBe(false);
  });

  it('sin existencia: sin el permiso solo se ve el error', () => {
    crear(['CAJERO']);
    escanear();
    cotizar(cotizacion({ cambio: 0 }));
    conEfectivo();
    c()['confirmar']();
    backend.expectOne('/api/ventas').flush({ codigo: 'STOCK_INSUFICIENTE', mensaje: 'Stock insuficiente' }, { status: 409, statusText: 'Conflict' });
    expect(c()['sinExistencia']()).toBeNull();
  });

  it('un descuento sobre el límite pide el PIN del supervisor antes de cobrar', () => {
    crear(['CAJERO']);
    escanear();
    cotizar(cotizacion({ cambio: 0, requiereAutorizacionDescuento: true }));
    c()['cobrando'].set(true);
    conEfectivo();
    c()['confirmar']();
    backend.expectNone('/api/ventas');
    expect(c()['pin']()).toBe('DESCUENTO');
    c()['autorizado']('permiso-1');
    const venta = backend.expectOne('/api/ventas');
    expect(venta.request.body.autorizacionDescuento).toBe('permiso-1');
    venta.flush({ id: 51, consecutivo: 'C1-000002', totalAPagar: 3700, cambio: 0 });
    backend.expectOne('/api/ventas/51/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000002', lineas: [], pagos: [] } });
    backend.expectOne('/api/turnos/actual').flush(turno);
  });

  it('el vendedor no cobra: F9 guarda el pedido de venta', () => {
    crear(['VENDEDOR']);
    c()['texto'].set('770123');
    c()['leer']();
    backend.expectOne(r => r.url === '/api/ventas/productos').flush([cable]);
    cotizar();
    expect(texto()).toContain('Guardar pedido');
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
    const pedido = backend.expectOne('/api/pedidos-venta');
    expect(pedido.request.body.lineas[0].productoId).toBe(7);
    pedido.flush({ id: 3, consecutivo: 'PV-000003' });
    expect(c()['vacio']()).toBe(true);
  });

  it('Esc cierra el cobro y luego vacía el carrito, preguntando antes y nunca desde un campo', () => {
    const pregunta = vi.spyOn(window, 'confirm').mockReturnValue(true);
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['abrirCobro']();
    cotizar();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(c()['cobrando']()).toBe(false);
    cotizar();
    // Esc escrito en un campo (el lector, una cantidad) no vacía el carrito
    const campo = document.createElement('input');
    document.body.appendChild(campo);
    campo.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    expect(c()['vacio']()).toBe(false);
    campo.remove();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(pregunta).toHaveBeenCalled();
    expect(c()['vacio']()).toBe(true);
    pregunta.mockRestore();
  });

  it('F9 dentro del cobro confirma y no borra los pagos escritos', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['abrirCobro']();
    c()['elegirMedio']('EFECTIVO');
    c()['cambiarPago'](0, 'monto', 5000);
    cotizar(cotizacion({ cambio: 1300, pagado: 5000 }));
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
    const venta = backend.expectOne('/api/ventas');
    expect(venta.request.body.pagos[0].monto).toBe(5000);
    venta.flush({ id: 52, consecutivo: 'C1-000003', totalAPagar: 3700, cambio: 1300 });
    backend.expectOne('/api/ventas/52/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000003', lineas: [], pagos: [] } });
    backend.expectOne('/api/turnos/actual').flush(turno);
  });

  it('pendiente de reintento, el carrito queda fijo: ni Esc ni cambios mueven la clave', () => {
    crear(['CAJERO']);
    escanear();
    cotizar(cotizacion({ cambio: 0 }));
    conEfectivo();
    const clave = c()['clave']();
    c()['confirmar']();
    backend.expectOne('/api/ventas').error(new ProgressEvent('error'), { status: 0 });
    c()['atajo'](new KeyboardEvent('keydown', { key: 'Escape' }));
    c()['cambiarCantidad'](0, 5);
    c()['quitar'](0);
    vi.advanceTimersByTime(300);
    backend.expectNone('/api/ventas/cotizar');
    expect(c()['carrito']()[0].cantidad).toBe(1);
    expect(c()['clave']()).toBe(clave);
    // descartar pregunta y solo entonces abre un carrito nuevo
    const pregunta = vi.spyOn(window, 'confirm').mockReturnValue(true);
    c()['descartar']();
    expect(c()['vacio']()).toBe(true);
    expect(c()['clave']()).not.toBe(clave);
    pregunta.mockRestore();
  });

  it('spec 036: borrar la cantidad no quita el producto y no deja cobrar hasta escribir otra', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['cambiarCantidad'](0, null);
    vi.advanceTimersByTime(300);
    backend.expectNone('/api/ventas/cotizar');
    fixture.detectChanges();
    expect(c()['carrito']().length).toBe(1);
    expect(texto()).toContain('Escribe la cantidad');
    c()['abrirCobro']();
    expect(c()['cobrando']()).toBe(false);
    c()['cambiarCantidad'](0, 0);
    expect(c()['carrito']().length).toBe(1);
    c()['cambiarCantidad'](0, 3);
    const r = cotizar();
    expect(r.request.body.lineas[0].cantidad).toBe(3);
    // solo el botón de quitar saca la línea
    c()['quitar'](0);
    expect(c()['vacio']()).toBe(true);
  });

  it('spec 036: con más cantidad que existencia la fila sale en rojo y dice cuánto hay, sin bloquear', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['cambiarCantidad'](0, 25);
    cotizar();
    const fila = (fixture.nativeElement as HTMLElement).querySelector('tbody tr')!;
    expect(fila.classList).toContain('pasa-existencia');
    expect(fila.textContent).toContain('solo hay 20');
    expect(c()['cantidadPendiente']()).toBe(false);
  });

  it('una cotización que llega tarde no pisa la más reciente', () => {
    crear(['CAJERO']);
    escanear();
    vi.advanceTimersByTime(300);
    const vieja = backend.expectOne('/api/ventas/cotizar');
    c()['cambiarCantidad'](0, 2);
    vi.advanceTimersByTime(300);
    const nueva = backend.expectOne('/api/ventas/cotizar');
    nueva.flush(cotizacion({ total: 7400, totalAPagar: 7400 }));
    vieja.flush(cotizacion());
    expect(c()['cotizacion']().totalAPagar).toBe(7400);
  });

  describe('spec 016: método de pago y tarjeta', () => {
    it('el cobro abre sin medio: no se confirma, F9 no cobra y avisa que elija cómo paga', () => {
      crear(['CAJERO']);
      escanear();
      cotizar();
      c()['abrirCobro']();
      cotizar(cotizacion({ cambio: 0 }));
      expect(c()['pagos']()[0].medio).toBeNull();
      expect(c()['sinMedio']()).toBe(true);
      expect(c()['puedeConfirmar']()).toBe(false);
      expect(texto()).toContain('Elige cómo paga el cliente');
      const boton = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
        .find(b => b.textContent?.includes('Confirmar venta')) as HTMLButtonElement;
      expect(boton.disabled).toBe(true);
      c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
      backend.expectNone('/api/ventas');
    });

    it('con tarjeta no pide los últimos 4 dígitos y el voucher es opcional', () => {
      crear(['CAJERO']);
      escanear();
      cotizar();
      c()['abrirCobro']();
      cotizar();
      c()['elegirMedio']('TARJETA_CREDITO');
      cotizar(cotizacion({ cambio: 0 }));
      fixture.detectChanges();
      expect(texto()).not.toContain('Últimos 4');
      const campos = [...(fixture.nativeElement as HTMLElement).querySelectorAll('input')].map(i => i.placeholder);
      expect(campos).toContain('Código del voucher (opcional)');
      expect(c()['puedeConfirmar']()).toBe(true);
      c()['confirmar']();
      const venta = backend.expectOne('/api/ventas');
      expect(venta.request.body.pagos).toEqual([{ medio: 'TARJETA_CREDITO', monto: 3700, referencia: undefined }]);
      venta.flush({ id: 60, consecutivo: 'C1-000010', totalAPagar: 3700, cambio: 0 });
      backend.expectOne('/api/ventas/60/tiquete').flush({ copia: false, venta: { consecutivo: 'C1-000010', lineas: [], pagos: [] } });
      backend.expectOne('/api/turnos/actual').flush(turno);
    });

    it('en el pago dividido, un medio sin elegir también bloquea el cobro', () => {
      crear(['CAJERO']);
      escanear();
      cotizar();
      c()['abrirCobro']();
      c()['elegirMedio']('EFECTIVO');
      cotizar();
      c()['agregarPago']();
      fixture.detectChanges();
      expect(c()['pagos']()[1].medio).toBeNull();
      expect(c()['sinMedio']()).toBe(true);
      expect(c()['puedeConfirmar']()).toBe(false);
    });

    it('al abrir el cobro el foco pasa al primer medio, así la E funciona sin tocar el mouse', () => {
      crear(['CAJERO']);
      escanear();
      cotizar();
      document.body.appendChild(fixture.nativeElement);
      c()['abrirCobro']();
      fixture.detectChanges();
      vi.advanceTimersByTime(1);
      const activo = document.activeElement as HTMLElement;
      expect(activo.classList).toContain('medio');
      activo.dispatchEvent(new KeyboardEvent('keydown', { key: 'e', bubbles: true }));
      expect(c()['pagos']()[0].medio).toBe('EFECTIVO');
      cotizar();
      (fixture.nativeElement as HTMLElement).remove();
    });

    it('la E escrita en un campo no elige Efectivo', () => {
      crear(['CAJERO']);
      escanear();
      cotizar();
      c()['abrirCobro']();
      cotizar();
      const campo = document.createElement('input');
      document.body.appendChild(campo);
      campo.dispatchEvent(new KeyboardEvent('keydown', { key: 'e', bubbles: true }));
      expect(c()['pagos']()[0].medio).toBeNull();
      campo.remove();
    });
  });

  it('el cobro es de un solo medio: en efectivo pregunta con cuánto paga, y dividir el pago es aparte', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['abrirCobro']();
    cotizar();
    c()['elegirMedio']('EFECTIVO');
    cotizar();
    expect(c()['pagos']()[0].monto).toBeNull();
    expect(texto()).toContain('¿Con cuánto paga el cliente?');
    expect(texto()).not.toContain('Agregar otro medio');
    expect(c()['billetes']()).toEqual([5000, 10000, 20000]);
    c()['pagarExacto']();
    expect(cotizar().request.body.pagos).toEqual([{ medio: 'EFECTIVO', monto: 3700, referencia: undefined }]);
    // con tarjeta se cobra el total que da el servidor (sin redondeo del efectivo)
    c()['elegirMedio']('TARJETA_DEBITO');
    const r = cotizar(cotizacion({ total: 3710, totalAPagar: 3710 }));
    expect(r.request.body.pagos[0].medio).toBe('TARJETA_DEBITO');
    expect(cotizar(cotizacion({ total: 3710, totalAPagar: 3710, cambio: 0 })).request.body.pagos[0].monto).toBe(3710);
    expect(texto()).toContain('Se cobra el total por Tarjeta débito');
    c()['dividir']();
    fixture.detectChanges();
    expect(c()['dividido']()).toBe(true);
    expect(texto()).toContain('Agregar otro medio');
    c()['unSoloMedio']();
    cotizar(cotizacion({ total: 3710, totalAPagar: 3710, cambio: 0 }));
    expect(c()['dividido']()).toBe(false);
  });

  it('mientras se escribe sugiere productos, se eligen con las flechas y Enter los agrega', () => {
    crear(['CAJERO']);
    const cemento: ProductoParaVender = { ...cable, productoId: 8, codigo: 'CEM-50', codigoBarras: '770999', nombre: 'Cemento gris 50 kg', precio: 49500 };
    c()['escribir']('c');
    c()['escribir']('ce');
    vi.advanceTimersByTime(250);
    const req = backend.expectOne(r => r.url === '/api/ventas/productos');
    expect(req.request.params.get('q')).toBe('ce');
    req.flush([cemento, cable]);
    fixture.detectChanges();
    expect(texto()).toContain('Cemento gris 50 kg');
    expect(c()['marcado']()).toBe(0);
    c()['teclaLector'](new KeyboardEvent('keydown', { key: 'ArrowDown' }));
    expect(c()['marcado']()).toBe(1);
    c()['teclaLector'](new KeyboardEvent('keydown', { key: 'Enter' }));
    expect(c()['carrito']()[0].productoId).toBe(7);
    expect(c()['opciones']().length).toBe(0);
    cotizar();
    // sin coincidencias lo dice
    c()['escribir']('zzz');
    vi.advanceTimersByTime(250);
    backend.expectOne(r => r.url === '/api/ventas/productos').flush([]);
    fixture.detectChanges();
    expect(texto()).toContain('No hay productos que coincidan con «zzz»');
  });

  it('el panel de cliente explica cuándo identificar al cliente y qué hacer si no aparece', () => {
    crear(['CAJERO']);
    expect(texto()).toContain('¿A quién le vende?');
    expect(texto()).toContain('Consumidor final');
    expect(texto()).toContain('pide la factura a su nombre');
    expect(texto()).toContain('Crear cliente nuevo');
    c()['abrirClientes']();
    c()['buscarCliente'].set('99887766');
    c()['buscarClientes']();
    backend.expectOne(r => r.url === '/api/clientes').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();
    expect(texto()).toContain('No hay ningún cliente con «99887766»');
    expect(texto()).toContain('Seguir como consumidor final');
    c()['creandoCliente'].set(true);
    fixture.detectChanges();
    expect(texto()).toContain('Escriba el tipo y número de documento');
  });

  // ------------------------------------------------------------------ spec 027

  const electricos: CategoriaParaVender = { id: 5, nombre: 'Eléctricos', productos: 2 };
  const ana = { id: 10, nombre: 'Ana Pérez', tipoDocumento: 'CC', numeroDocumento: '123456', esConsumidorFinal: false } as Cliente;
  const raiz = () => fixture.nativeElement as HTMLElement;

  it('elegir una categoría muestra sus productos en tarjetas y un clic los agrega al carrito', () => {
    crear(['CAJERO'], true, true, [electricos]);
    expect(texto()).toContain('Eléctricos');
    expect(texto()).toContain('Todas');
    c()['elegirCategoria'](5);
    const r = backend.expectOne(x => x.url === '/api/ventas/productos');
    expect(r.request.params.get('categoriaId')).toBe('5');
    expect(r.request.params.get('bodegaId')).toBe('9');
    expect(r.request.params.has('q')).toBe(false);
    r.flush([cable, { ...cable, productoId: 8, codigo: 'CAB-14', nombre: 'Cable 14', precio: null }]);
    fixture.detectChanges();
    const tarjetas = [...raiz().querySelectorAll<HTMLButtonElement>('.producto-tarjeta')];
    expect(tarjetas.length).toBe(2);
    expect(tarjetas[1].disabled).toBe(true); // sin precio no se vende
    tarjetas[0].click();
    expect(c()['carrito']().map((x: { productoId: number }) => x.productoId)).toEqual([7]);
    cotizar();
    // "Todas" vuelve a la búsqueda normal
    c()['elegirCategoria'](null);
    fixture.detectChanges();
    expect(raiz().querySelectorAll('.producto-tarjeta').length).toBe(0);
  });

  it('el vendedor arma el pedido de venta por categorías', () => {
    crear(['VENDEDOR'], true, true, [electricos]);
    c()['elegirCategoria'](5);
    backend.expectOne(x => x.url === '/api/ventas/productos' && x.params.get('categoriaId') === '5').flush([cable]);
    fixture.detectChanges();
    raiz().querySelector<HTMLButtonElement>('.producto-tarjeta')!.click();
    cotizar();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
    const pedido = backend.expectOne('/api/pedidos-venta');
    expect(pedido.request.body.lineas[0].productoId).toBe(7);
    pedido.flush({ id: 3, consecutivo: 'PV-000003' });
  });

  it('el cobro tiene cliente y pago en el mismo paso, y F4 dentro del cobro va al cliente', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F9' }));
    cotizar();
    const dialogo = () => raiz().querySelector('.dialogo.cobro')!;
    expect(dialogo().textContent).toContain('Cliente (F4)');
    expect(dialogo().querySelector('[data-prueba="cliente-cobro"]')?.textContent).toContain('Consumidor final');
    expect(dialogo().textContent).toContain('¿Cómo paga el cliente?');
    // F4 dentro del cobro no abre el otro panel: lleva al buscador de cliente del cobro
    c()['atajo'](new KeyboardEvent('keydown', { key: 'F4' }));
    vi.advanceTimersByTime(1);
    expect(c()['panelCliente']()).toBe(false);
    expect(document.activeElement?.id).toBe('cobro-cliente');
    // busca y elige al cliente sin salir del cobro
    c()['buscarCliente'].set('123456');
    c()['buscarClientes']();
    backend.expectOne(x => x.url === '/api/clientes').flush({ contenido: [ana], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    fixture.detectChanges();
    expect(dialogo().textContent).toContain('Ana Pérez');
    c()['elegirCliente'](ana);
    expect(c()['cobrando']()).toBe(true);
    const r = cotizar();
    expect(r.request.body.clienteId).toBe(10);
    expect(dialogo().querySelector('[data-prueba="cliente-cobro"]')?.textContent).toContain('Ana Pérez');
    // y el pago, en el mismo paso: E elige efectivo y se confirma con un solo botón
    c()['atajo'](new KeyboardEvent('keydown', { key: 'e' }));
    c()['cambiarPago'](0, 'monto', 5000);
    cotizar(cotizacion({ cambio: 1300, pagado: 5000 }));
    expect(c()['puedeConfirmar']()).toBe(true);
    expect([...dialogo().querySelectorAll('button')].filter(b => b.textContent?.includes('Confirmar venta')).length).toBe(1);
  });

  it('el cliente elegido en el panel llega cargado al cobro; volver a consumidor final quita el crédito elegido', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['elegirCliente'](ana);
    cotizar();
    c()['abrirCobro']();
    cotizar();
    expect(raiz().querySelector('[data-prueba="cliente-cobro"]')?.textContent).toContain('Ana Pérez');
    c()['pagos'].set([{ medio: 'SALDO_FAVOR', monto: 3700, referencia: '' }]);
    c()['elegirCliente'](null);
    expect(c()['pagos']()[0].medio).toBeNull();
    const r = cotizar();
    expect(r.request.body.clienteId).toBeNull();
  });

  it('Esc dentro del cobro cierra primero el formulario de cliente nuevo y no el cobro', () => {
    crear(['CAJERO']);
    escanear();
    cotizar();
    c()['abrirCobro']();
    cotizar();
    c()['creandoCliente'].set(true);
    c()['cancelar']();
    expect(c()['creandoCliente']()).toBe(false);
    expect(c()['cobrando']()).toBe(true);
  });

  it('spec 045: la línea se vende por caja, la existencia se compara en unidades y la caja leída entra elegida', () => {
    crear(['CAJERO']);
    const conCaja = { ...cable, presentaciones: [{ id: 70, nombre: 'Rollo de 100', cantidad: 100, precio: 370000 }] };
    c()['agregar'](conCaja);
    cotizar();
    c()['cambiarPresentacion'](0, 70);
    const r = cotizar();
    expect(r.request.body.lineas[0]).toMatchObject({ productoId: 7, presentacionId: 70, cantidad: 1 });
    expect(c()['carrito']()[0].unidad).toBe('Rollo de 100');
    expect(c()['pasaExistencia'](c()['carrito']()[0])).toBe(true); // 100 m pedidos y hay 20
    c()['cambiarPresentacion'](0, null);
    cotizar();
    expect(c()['carrito']()[0].presentacionId).toBeNull();
    // leer el código de barras del rollo agrega una línea aparte, ya en esa presentación
    c()['agregar']({ ...conCaja, presentacionLeida: 70 });
    const r2 = cotizar();
    expect(r2.request.body.lineas.map((l: { presentacionId?: number }) => l.presentacionId ?? null)).toEqual([null, 70]);
  });
});
