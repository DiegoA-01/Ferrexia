import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { SolicitudForm } from './solicitud-form';

const producto = (id: number, nombre: string) => ({ id, codigo: 'P' + id, nombre, costoReferencia: 4500, stockTotal: 10, unidadMedida: { id: 1, codigo: 'UND' } });
const pagina = (contenido: unknown[]) => ({ contenido, pagina: 0, tamano: 10, totalElementos: contenido.length, totalPaginas: 1 });

describe('Nueva solicitud: elegir productos', () => {
  let fixture: ComponentFixture<SolicitudForm>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;

  const crear = (roles: string[], permisos: string[] = []) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: {
          usuario: signal(null),
          tieneRol: (r?: string[]) => !r?.length || r.some(x => roles.includes(x)),
          tienePermiso: (p: string) => permisos.includes(p),
        } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SolicitudForm);
    fixture.detectChanges();
    backend.expectOne('/api/solicitudes/proveedores').flush([{ id: 7, razonSocial: 'Ferro Andes' }, { id: 8, razonSocial: 'Eléctricos Sur' }]);
  };
  const productos = () => backend.expectOne(r => r.url === '/api/productos');

  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    backend.verify();
    vi.useRealTimers();
  });

  it('al poner el cursor en el campo ya trae el catálogo, sin escribir nada', () => {
    crear(['SOLICITANTE']);
    c()['abrirLista']();
    vi.advanceTimersByTime(250);
    const p = productos();
    expect(p.request.params.has('texto')).toBe(false);
    p.flush(pagina([producto(1, 'Cemento gris 50 kg'), producto(2, 'Tornillo 1 pulgada')]));

    expect(c()['resultados']().length).toBe(2);
    expect(c()['listaAbierta']()).toBe(true);
  });

  it('si varias palabras no coinciden prueba con la primera y avisa que son parecidos', () => {
    crear(['SOLICITANTE']);
    c()['buscar']('tornillo 3 octavos');
    vi.advanceTimersByTime(250);
    productos().flush(pagina([]));
    const segunda = productos();
    expect(segunda.request.params.get('texto')).toBe('tornillo');
    segunda.flush(pagina([producto(2, 'Tornillo 1 pulgada')]));

    expect(c()['parecidos']()).toBe(true);
    expect(c()['resultados']().length).toBe(1);
  });

  it('sin ninguna coincidencia queda el aviso, no un vacío mudo', () => {
    crear(['SOLICITANTE']);
    c()['buscar']('xyz');
    vi.advanceTimersByTime(250);
    productos().flush(pagina([]));
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('No hay productos que coincidan');
    expect(fixture.nativeElement.textContent).toContain('Pide a Compras que lo cree');
  });

  it('agregar un producto lo pone en la solicitud con cantidad 1 y cierra la lista', () => {
    crear(['SOLICITANTE']);
    c()['agregar'](producto(1, 'Cemento gris 50 kg'));
    backend.expectOne('/api/productos/1/presentaciones').flush([]);

    expect(c()['lineas']().length).toBe(1);
    expect(c()['lineas']()[0].cantidad).toBe(1);
    expect(c()['listaAbierta']()).toBe(false);
  });

  it('spec 045: elegir una presentación manda presentacionId con la unidad del producto y la cantidad entera de cajas', () => {
    crear(['SOLICITANTE']);
    c()['agregar'](producto(1, 'Cemento gris 50 kg'));
    backend.expectOne('/api/productos/1/presentaciones').flush([
      { id: 7, nombre: 'Caja de 100', cantidad: 100, activo: true }, { id: 8, nombre: 'Caja vieja', cantidad: 50, activo: false }]);
    expect(c()['lineas']()[0].presentaciones.map((p: any) => p.id)).toEqual([7]);
    c()['cambiarCantidad'](0, 2.5);
    c()['cambiarPresentacion'](0, 7);
    expect(c()['lineas']()[0].cantidad).toBe(3);
    c()['cambiarCantidad'](0, 2);
    c()['motivo'].set('Obra del cliente');
    c()['guardar']();

    const r = backend.expectOne('/api/solicitudes');
    expect(r.request.body.lineas).toEqual([{ productoId: 1, unidadMedidaId: 1, cantidad: 2, presentacionId: 7 }]);
    r.flush({ id: 3, consecutivo: 'SOL-000003', estado: 'BORRADOR', lineas: [{ id: 1, productoId: 1, unidadMedidaId: 1, unidadCodigo: 'UND',
      cantidad: 200, presentacionId: 7, presentacionNombre: 'Caja de 100', presentacionUnidades: 100, cantidadPresentaciones: 2 }] });
    backend.expectOne('/api/productos/1/presentaciones').flush([{ id: 7, nombre: 'Caja de 100', cantidad: 100, activo: true }]);
    // el equivalente lo manda el servidor (no se multiplica en el navegador)
    expect(c()['equivalencia'](c()['lineas']()[0])).toBe('2 Caja de 100 (200 UND)');
  });

  it('spec 045: al editar una solicitud con cajas se precargan la presentación y el número de cajas', () => {
    TestBed.resetTestingModule();
    crear(['SOLICITANTE']);
    c()['aplicar']({ id: 3, consecutivo: 'SOL-000003', estado: 'DEVUELTA', lineas: [{ id: 1, productoId: 1, productoNombre: 'Cemento', unidadMedidaId: 1,
      unidadCodigo: 'UND', cantidad: 200, presentacionId: 7, presentacionNombre: 'Caja de 100', presentacionUnidades: 100, cantidadPresentaciones: 2 }] });
    backend.expectOne('/api/productos/1/presentaciones').flush([]);

    const l = c()['lineas']()[0];
    expect(l.presentacionId).toBe(7);
    expect(l.cantidad).toBe(2);
    // la presentación guardada (ya inactiva) se conserva para que el servidor responda por qué no vale
    expect(l.presentaciones.map((p: any) => p.id)).toEqual([7]);
  });

  it('quien administra compras crea el producto desde la misma pantalla y queda agregado', () => {
    crear(['ADMIN_COMPRAS']);
    c()['abrirCrear']();
    backend.expectOne(r => r.url === '/api/categorias').flush([{ id: 5, nombre: 'Eléctrico' }]);
    backend.expectOne(r => r.url === '/api/unidades-medida').flush([{ id: 1, codigo: 'UND', nombre: 'Unidad' }]);
    c()['nuevoCodigo'].set('CAB-14');
    c()['nuevoNombre'].set('Cable 14 AWG');
    c()['nuevaCategoria'].set(5);
    c()['nuevaUnidad'].set(1);
    c()['nuevoCosto'].set(2500);
    c()['crearProducto']();

    const p = backend.expectOne('/api/productos');
    expect(p.request.method).toBe('POST');
    expect(p.request.body).toMatchObject({ codigo: 'CAB-14', nombre: 'Cable 14 AWG', categoriaId: 5, unidadMedidaId: 1, costoReferencia: 2500 });
    p.flush(producto(9, 'Cable 14 AWG'));
    backend.expectOne('/api/productos/9/presentaciones').flush([]);

    expect(c()['lineas']().map((l: any) => l.producto.id)).toEqual([9]);
    expect(c()['creando']()).toBe(false);
  });

  it('quien no administra compras no ve el botón de crear', () => {
    crear(['SOLICITANTE']);
    expect(c()['puedeCrear']()).toBe(false);
  });

  it('spec 033: a proveedores específicos exige elegir uno y envía los elegidos', () => {
    crear(['SOLICITANTE']);
    c()['agregar'](producto(1, 'Cemento gris 50 kg'));
    backend.expectOne('/api/productos/1/presentaciones').flush([]);
    c()['motivo'].set('Obra del cliente');
    c()['cambiarModo']('ESPECIFICA');
    // spec 059: al pasar a específicos pide la lista con los productos de las líneas
    const lista = backend.expectOne(r => r.url === '/api/solicitudes/proveedores');
    expect(lista.request.params.get('productoIds')).toBe('1');
    lista.flush([{ id: 7, razonSocial: 'Ferro Andes' }, { id: 8, razonSocial: 'Eléctricos Sur' }]);
    c()['guardar']();
    backend.expectNone('/api/solicitudes');

    c()['alternarProveedor'](8);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Elegidos: Eléctricos Sur');
    c()['guardar']();
    const r = backend.expectOne('/api/solicitudes');
    expect(r.request.body).toMatchObject({ modoProveedor: 'ESPECIFICA', proveedorIds: [8] });
    r.flush({ id: 3, consecutivo: 'SOL-000003', estado: 'BORRADOR', modoProveedor: 'ESPECIFICA', proveedores: [{ id: 8, razonSocial: 'Eléctricos Sur' }], lineas: [] });
  });

  it('spec 059: con la lista del servidor, un proveedor sin la categoría queda deshabilitado y uno en observación avisa', () => {
    crear(['SOLICITANTE']);
    c()['agregar'](producto(1, 'Cemento gris 50 kg'));
    backend.expectOne('/api/productos/1/presentaciones').flush([]);
    c()['cambiarModo']('ESPECIFICA');
    backend.expectOne(r => r.url === '/api/solicitudes/proveedores').flush([
      { id: 7, razonSocial: 'Ferro Andes', enObservacion: false, razonNoInvitable: 'SIN_CATEGORIA' },
      { id: 8, razonSocial: 'Eléctricos Sur', enObservacion: true, razonNoInvitable: 'EN_OBSERVACION' },
      { id: 9, razonSocial: 'Laureles', enObservacion: false },
    ]);
    fixture.detectChanges();

    const casillas = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('.opcion-proveedor input')];
    expect(casillas.map(x => x.disabled)).toEqual([true, false, false]);
    const t = fixture.nativeElement.textContent as string;
    expect(t).toContain('Sin la categoría de estos productos: no se puede invitar');
    expect(t).toContain('En observación: compras decide si lo invita');
  });

  const conAlerta = () => {
    c()['guardada'].set({ id: 3, consecutivo: 'SOL-000003', estado: 'BORRADOR', lineas: [] });
    c()['enviar']();
    backend.expectOne('/api/solicitudes/3/enviar').flush(
      { codigo: 'PRESUPUESTO_EXCEDIDO', mensaje: 'Excede el presupuesto. Ajuste las cantidades' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
  };

  it('spec 033: sin el permiso, la alerta bloquea y no deja enviar con justificación', () => {
    crear(['SOLICITANTE']);
    conAlerta();
    const html = fixture.nativeElement as HTMLElement;
    expect(html.querySelector('[role=alert]')?.textContent).toContain('No se puede enviar así');
    expect(html.querySelector('#just')).toBeNull();
    expect(html.textContent).not.toContain('Enviar con justificación');
    c()['enviar']();
    backend.expectNone('/api/solicitudes/3/enviar');
  });

  it('spec 033: con el permiso SOLICITUD_EXCEPCION se puede enviar con justificación', () => {
    crear(['ADMIN_SISTEMA'], ['SOLICITUD_EXCEPCION']);
    conAlerta();
    expect((fixture.nativeElement as HTMLElement).querySelector('#just')).not.toBeNull();
    c()['justificacion'].set('Obra urgente');
    c()['enviar']();
    const r = backend.expectOne('/api/solicitudes/3/enviar');
    expect(r.request.body).toEqual({ justificacionExcepcion: 'Obra urgente' });
    r.flush({ id: 3, consecutivo: 'SOL-000003', estado: 'PENDIENTE_APROBACION' });
  });
});

describe('Nueva solicitud desde un pedido interno (spec 038)', () => {
  let fixture: ComponentFixture<SolicitudForm>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const permisos = signal(['PEDIDO_INTERNO_GESTIONAR']);
  const pedido = { id: 5, consecutivo: 'PED-000005', solicitante: 'Diego Pineda',
    lineas: [{ productoId: 3, producto: 'P3 - Cable', cantidad: 12, unidad: 'UND' }, { productoId: 4, producto: 'P4 - Breaker', cantidad: 2, unidad: 'UND' },
      { descripcion: 'Guantes de carnaza', cantidad: 6 }],
    nota: 'para la obra', estado: 'PENDIENTE' };

  beforeEach(() => {
    TestBed.resetTestingModule();
    permisos.set(['PEDIDO_INTERNO_GESTIONAR']);
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { usuario: signal(null), tieneRol: () => true, tienePermiso: (p: string) => permisos().includes(p) } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SolicitudForm);
    fixture.componentRef.setInput('pedido', '5');
    fixture.detectChanges();
    backend.expectOne('/api/solicitudes/proveedores').flush([]);
    backend.expectOne(r => r.url === '/api/pedidos-internos' && r.method === 'GET').flush(
      { contenido: [pedido], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne('/api/productos/3').flush(producto(3, 'Cable'));
    backend.expectOne('/api/productos/4').flush(producto(4, 'Breaker'));
    backend.expectOne('/api/productos/3/presentaciones').flush([]);
    backend.expectOne('/api/productos/4/presentaciones').flush([]);
    fixture.detectChanges();
  });
  afterEach(() => backend.verify());

  it('prellena todas las líneas con producto, cantidad y justificación, y deja la fecha vacía', () => {
    expect(c()['lineas']()[0]).toMatchObject({ cantidad: 12 });
    expect(c()['lineas']()[0].producto.id).toBe(3);
    expect(c()['lineas']().length).toBe(2);
    expect(c()['lineas']()[1]).toMatchObject({ cantidad: 2 });
    expect(c()['lineas']()[1].producto.id).toBe(4);
    // la línea de descripción libre sale como referencia, no como línea de la solicitud
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('«Guantes de carnaza» (6)');
    expect(c()['motivo']()).toBe('Pedido interno PED-000005 de Diego Pineda: para la obra');
    expect(c()['fecha']()).toBe('');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Desde el pedido PED-000005 de Diego Pineda');
  });

  it('guarda contra el endpoint del pedido y no contra /api/solicitudes', () => {
    c()['fecha'].set('2099-01-15');
    c()['guardar']();
    backend.expectNone('/api/solicitudes');
    const r = backend.expectOne('/api/pedidos-internos/5/solicitud');
    expect(r.request.body).toMatchObject({ motivo: 'Pedido interno PED-000005 de Diego Pineda: para la obra', fechaRequerida: '2099-01-15',
      lineas: [{ productoId: 3, unidadMedidaId: 1, cantidad: 12 }, { productoId: 4, unidadMedidaId: 1, cantidad: 2 }] });
    r.flush({ id: 9, consecutivo: 'SOL-000009', estado: 'BORRADOR', lineas: [] });
  });

  it('sin fecha no guarda', () => {
    c()['guardar']();
    backend.expectNone('/api/pedidos-internos/5/solicitud');
  });

  it('con SOLICITUD_GESTIONAR ofrece enviar a aprobación: crea por el pedido y luego envía', () => {
    permisos.set(['PEDIDO_INTERNO_GESTIONAR', 'SOLICITUD_GESTIONAR']);
    expect(c()['puedeEnviar']()).toBe(true);
    c()['fecha'].set('2099-01-15');
    c()['guardar'](true);
    backend.expectOne('/api/pedidos-internos/5/solicitud').flush({ id: 9, consecutivo: 'SOL-000009', estado: 'BORRADOR', lineas: [] });
    backend.expectOne('/api/solicitudes/9/enviar').flush({ id: 9, consecutivo: 'SOL-000009', estado: 'PENDIENTE_APROBACION' });
  });

  it('sin SOLICITUD_GESTIONAR solo queda el borrador', () => {
    expect(c()['puedeEnviar']()).toBe(false);
  });
});
