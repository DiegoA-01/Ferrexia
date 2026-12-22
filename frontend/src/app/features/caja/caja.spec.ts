import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { Turno } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { AutorizacionPin } from './autorizacion-pin';
import { CajasTurnos } from './caja';

const pendiente: Turno = {
  id: 9, cajaId: 1, caja: 'Caja 1', cajero: 'Pedro Cajero', estado: 'CERRADO', abiertoEn: '2026-11-19T08:00:00', baseApertura: 50000,
  cerradoEn: '2026-11-19T18:00:00', requiereAprobacion: true, diferencia: -5000,
  esperado: { EFECTIVO: 110000, TARJETA_DEBITO: 30000 }, contado: { EFECTIVO: 105000, TARJETA_DEBITO: 30000 },
  diferencias: { EFECTIVO: -5000, TARJETA_DEBITO: 0 },
  movimientos: [{ id: 1, tipo: 'BASE', medioPago: 'EFECTIVO', monto: 50000, creadoEn: '2026-11-19T08:00:00' },
    { id: 2, tipo: 'RETIRO', medioPago: 'EFECTIVO', monto: -20000, motivo: 'A la bóveda', autorizadoPor: 'Ana Supervisora', creadoEn: '2026-11-19T12:00:00' }],
};
const pagina = (l: Turno[]) => ({ contenido: l, pagina: 0, tamano: 20, totalElementos: l.length, totalPaginas: 1 });
const sesion = (roles: string[], permisos: string[] = [], dueno = false) => ({ provide: SesionService,
  useValue: { tieneRol: (r: string[]) => r.some(x => roles.includes(x)), tienePermiso: (p: string) => permisos.includes(p),
    soloLectura: () => false, empresa: signal(null), esDueno: () => dueno,
    usuario: signal({ id: 7, roles }) } });

describe('Cajas y turnos', () => {
  let fixture: ComponentFixture<CajasTurnos>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = (roles: string[], permisos: string[] = [], dueno = false) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), sesion(roles, permisos, dueno)] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CajasTurnos);
    fixture.detectChanges();
    const turnos = backend.expectOne(r => r.url === '/api/turnos');
    expect(turnos.request.params.get('pendientes')).toBe('true');
    turnos.flush(pagina([pendiente]));
    backend.expectOne(r => r.url === '/api/cajas').flush([{ id: 1, nombre: 'Caja 1', sede: 'Centro', bodega: 'Principal', prefijoConsecutivo: 'C1', topeEfectivo: 500000, activa: true, turnoAbierto: false }]);
    backend.expectOne('/api/cajas/configuracion').flush({ toleranciaDiferencia: 2000 });
    if (roles.some(r => r === 'SUPERVISOR_VENTAS' || r === 'ADMIN_SISTEMA')) {
      backend.expectOne('/api/autorizaciones/mi-pin').flush({ tienePin: false });
    }
    fixture.detectChanges();
  };

  afterEach(() => {
    // spec 066: el detalle de un turno vigente o cerrado pide sus intentos; los casos que no lo miran los dejan pasar
    backend.match(r => r.url.endsWith('/arqueo')).forEach(r => r.flush({ turnoId: 9, intentos: [] }));
    backend.verify();
  });

  it('el supervisor ve la diferencia por aprobar con el cuadre por medio y la aprueba con su explicación', () => {
    crear(['SUPERVISOR_VENTAS']);
    expect(texto()).toContain('Por aprobar');
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush(pendiente);
    fixture.detectChanges();
    expect(texto()).toContain('Tarjeta débito');
    expect(texto()).toContain('Ana Supervisora');
    c()['explicacion'].set('corto');
    c()['aprobar']();
    backend.expectNone('/api/turnos/9/aprobar');
    c()['explicacion'].set('Se pagó un domicilio sin registrarlo');
    c()['aprobar']();
    const req = backend.expectOne('/api/turnos/9/aprobar');
    expect(req.request.body).toEqual({ explicacion: 'Se pagó un domicilio sin registrarlo' });
    req.flush({ ...pendiente, estado: 'APROBADO', aprobadoPor: 'Ana Supervisora' });
    backend.expectOne(r => r.url === '/api/turnos').flush(pagina([]));
  }, 15000); // con toda la suite en paralelo pasa de los 5 s (sola tarda ~1 s)

  it('D72: un administrador que no es el dueño no ve el aviso de autoaprobación ni en su propio turno', () => {
    crear(['ADMIN_SISTEMA']);
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush({ ...pendiente, cajeroId: 7 });
    fixture.detectChanges();
    expect(texto()).not.toContain('Es tu propio turno');
  });

  it('D23: el dueño ve el aviso de autoaprobación solo en su propio turno', () => {
    crear(['ADMIN_SISTEMA'], [], true);
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush({ ...pendiente, cajeroId: 7 });
    fixture.detectChanges();
    expect(texto()).toContain('Es tu propio turno: la aprobación queda registrada como autoaprobación.');
    expect(texto()).toContain('Aprobar diferencia');
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush({ ...pendiente, cajeroId: 3 });
    fixture.detectChanges();
    expect(texto()).not.toContain('Es tu propio turno');
    expect(texto()).toContain('Aprobar diferencia');
  });

  it('"Ver" abre el detalle del turno en una ventana flotante y la X la cierra', () => {
    crear(['SUPERVISOR_VENTAS']);
    const raiz = fixture.nativeElement as HTMLElement;
    expect(raiz.querySelector('[role="dialog"]')).toBeNull();
    expect(raiz.querySelector('.tabla button')!.textContent).toContain('Ver');
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush(pendiente);
    fixture.detectChanges();
    const dialogo = raiz.querySelector('[role="dialog"]')!;
    expect(dialogo).not.toBeNull();
    expect(dialogo.querySelector('h2')!.textContent).toContain('Turno 9 · Caja 1 · Pedro Cajero');
    expect(dialogo.textContent).toContain('Aprobar diferencia');
    dialogo.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    fixture.detectChanges();
    expect(raiz.querySelector('[role="dialog"]')).toBeNull();
  });

  it('el supervisor ve lo esperado de un turno abierto (D20) y la categoría de cada movimiento', () => {
    crear(['SUPERVISOR_VENTAS']);
    const abierto: Turno = { ...pendiente, estado: 'ABIERTO', cerradoEn: undefined, esperado: undefined, contado: undefined,
      diferencias: undefined, movimientos: [{ id: 3, tipo: 'GASTO', medioPago: 'EFECTIVO', monto: -5000, motivo: 'Resma', categoria: 'Papelería' }] };
    c()['ver'](abierto);
    backend.expectOne('/api/turnos/9').flush(abierto);
    backend.expectOne('/api/turnos/9/esperado').flush({ turnoId: 9, estado: 'ABIERTO', esperado: { EFECTIVO: 45000 }, total: 45000 });
    fixture.detectChanges();
    expect(texto()).toContain('Saldo esperado en caja');
    expect(texto()).toContain('$ 45.000');
    expect(texto()).toContain('Papelería');
  });

  it('spec 066: un turno en arqueo sale "En arqueo", con su esperado y sus intentos', () => {
    crear(['SUPERVISOR_VENTAS']);
    const enArqueo: Turno = { ...pendiente, id: 9, cajeroId: 3, estado: 'EN_ARQUEO', cerradoEn: undefined, esperado: undefined, contado: undefined,
      diferencias: undefined, diferencia: undefined, requiereAprobacion: false };
    c()['ver'](enArqueo);
    backend.expectOne('/api/turnos/9').flush(enArqueo);
    backend.expectOne('/api/turnos/9/esperado').flush({ turnoId: 9, estado: 'EN_ARQUEO', esperado: { EFECTIVO: 45000 }, total: 45000 });
    fixture.detectChanges();
    backend.expectOne('/api/turnos/9/arqueo').flush({ turnoId: 9, estado: 'EN_ARQUEO', intentos: [{ id: 1, origen: 'CAJERO', numero: 1, contadoPor: 'Pedro', medios: [] }],
      soportes: [], sinSoporte: ['TARJETA_DEBITO'] });
    fixture.detectChanges();
    expect(texto()).toContain('En arqueo');
    expect(texto()).toContain('Saldo esperado en caja');
    expect(texto()).toContain('Cajero · intento 1');
    expect(texto()).toContain('Sin soporte: Tarjeta débito');
    expect(texto()).not.toContain('Cuadre por medio de pago');
  });

  it('spec 066: "Recontar" sale con el turno por aprobar de otra persona y envía el recuento', () => {
    crear(['SUPERVISOR_VENTAS']);
    const ajeno: Turno = { ...pendiente, cajeroId: 3 };
    c()['ver'](ajeno);
    backend.expectOne('/api/turnos/9').flush(ajeno);
    fixture.detectChanges();
    backend.expectOne('/api/turnos/9/arqueo').flush({ turnoId: 9, intentos: [] });
    fixture.detectChanges();
    const recontar = () => [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.trim() === 'Recontar');
    recontar()!.click();
    fixture.detectChanges();
    const r = (fixture.nativeElement as HTMLElement).querySelector('sc-recuento-supervisor');
    expect(r).not.toBeNull();
    expect(texto()).toContain('no cambia la diferencia registrada');
    const entrada = r!.querySelector<HTMLInputElement>('#cc-BILLETE-50000')!;
    entrada.value = '2';
    entrada.dispatchEvent(new Event('input'));
    ['TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA'].forEach(m => {
      const i = r!.querySelector<HTMLInputElement>('#cc-' + m)!;
      i.value = '0';
      i.dispatchEvent(new Event('input'));
    });
    fixture.detectChanges();
    [...r!.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.includes('Guardar recuento'))!.click();
    const p = backend.expectOne('/api/turnos/9/recuento');
    expect(p.request.body.conteo).toEqual([{ tipo: 'BILLETE', valor: 50000, cantidad: 2, referencia: undefined }]);
    expect(p.request.body.contadoOtros).toEqual({ TARJETA_DEBITO: 0, TARJETA_CREDITO: 0, TRANSFERENCIA: 0, BILLETERA: 0 });
    p.flush({ turnoId: 9, intentos: [] });
    fixture.detectChanges();
    expect(recontar()).toBeDefined();
    expect((fixture.nativeElement as HTMLElement).querySelector('sc-recuento-supervisor')).toBeNull();
    backend.expectOne('/api/turnos/9/arqueo').flush({ turnoId: 9, intentos: [] });
  });

  it('spec 066: no ofrece "Recontar" en el propio turno ni sin diferencia por aprobar', () => {
    crear(['SUPERVISOR_VENTAS']);
    const propio: Turno = { ...pendiente, cajeroId: 7 };
    c()['ver'](propio);
    backend.expectOne('/api/turnos/9').flush(propio);
    fixture.detectChanges();
    expect(c()['puedeRecontar'](propio)).toBe(false);
    expect(c()['puedeRecontar']({ ...pendiente, cajeroId: 3, requiereAprobacion: false })).toBe(false);
    expect(c()['puedeRecontar']({ ...pendiente, cajeroId: 3 })).toBe(true);
  });

  it('el detalle de un turno cerrado muestra el conteo por billete y moneda (spec 023)', () => {
    crear(['SUPERVISOR_VENTAS']);
    const contado: Turno = { ...pendiente, conteo: [{ tipo: 'BILLETE', valor: 50000, cantidad: 2, referencia: 'Uno roto' },
      { tipo: 'MONEDA', valor: 1000, cantidad: 5 }] };
    c()['ver'](contado);
    backend.expectOne('/api/turnos/9').flush(contado);
    fixture.detectChanges();
    expect(texto()).toContain('Arqueo de efectivo');
    expect(texto()).toContain('Billete de $ 50.000');
    expect(texto()).toContain('Moneda de $ 1.000');
    expect(texto()).toContain('Uno roto');
    expect(texto()).toContain('$ 105.000');
  });

  it('sin conteo (cierre escrito a mano) no sale la tabla del conteo', () => {
    crear(['SUPERVISOR_VENTAS']);
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush(pendiente);
    fixture.detectChanges();
    expect(texto()).not.toContain('Arqueo de efectivo');
  });

  it('spec 025: al editar una caja el dueño elige quién la usa (sin el usuario del proveedor) y lo guarda', () => {
    crear(['ADMIN_SISTEMA']);
    c()['editarCaja']({ id: 1, nombre: 'Caja 1', bodegaId: 9, prefijoConsecutivo: 'C1', topeEfectivo: 0, activa: true });
    backend.expectOne(r => r.url === '/api/bodegas').flush([]);
    backend.expectOne(r => r.url === '/api/usuarios').flush({ contenido: [{ id: 3, nombreCompleto: 'Pedro Cajero' },
      { id: 4, nombreCompleto: 'Ana Supervisora' }, { id: 8, nombreCompleto: 'Marta Proveedor', proveedorId: 2 }],
    pagina: 0, tamano: 20, totalElementos: 3, totalPaginas: 1 });
    backend.expectOne('/api/cajas/1/usuarios').flush([{ usuarioId: 3, nombre: 'Pedro Cajero' }]);
    c()['pestana'].set('cajas');
    fixture.detectChanges();
    backend.match(r => r.url === '/api/cajas/categorias-movimiento').forEach(r => r.flush([]));
    expect(texto()).toContain('Quién puede usarla');
    expect(texto()).toContain('Ana Supervisora');
    expect(texto()).not.toContain('Marta Proveedor');
    c()['marcarPersona'](4);
    c()['guardarAsignados']();
    const r = backend.expectOne(x => x.url === '/api/cajas/1/usuarios' && x.method === 'PUT');
    expect(r.request.body).toEqual({ usuarioIds: [3, 4] });
    r.flush([{ usuarioId: 3, nombre: 'Pedro Cajero' }, { usuarioId: 4, nombre: 'Ana Supervisora' }]);
  });

  it('el auditor consulta pero no aprueba ni edita cajas', () => {
    crear(['AUDITOR']);
    c()['ver'](pendiente);
    backend.expectOne('/api/turnos/9').flush(pendiente);
    fixture.detectChanges();
    expect(texto()).not.toContain('Aprobar diferencia');
    c()['pestana'].set('cajas');
    fixture.detectChanges();
    backend.expectOne(r => r.url === '/api/cajas/categorias-movimiento')
      .flush([{ id: 1, tipo: 'EGRESO', nombre: 'Papelería', activa: true }]);
    fixture.detectChanges();
    expect(texto()).toContain('Papelería');
    expect(texto()).not.toContain('Renombrar');
    expect(texto()).not.toContain('Nueva caja');
    expect(texto()).not.toContain('Mi PIN');
  });

  it('el dueño crea una caja: la sede sale de la bodega elegida', () => {
    crear(['ADMIN_SISTEMA']);
    c()['pestana'].set('cajas');
    c()['editarCaja'](null);
    backend.expectOne(r => r.url === '/api/bodegas').flush([{ id: 3, nombre: 'Principal', sedeId: 7, sedeNombre: 'Centro', activo: true }]);
    c()['cambiar']('nombre', 'Caja 2');
    c()['cambiar']('bodegaId', 3);
    c()['cambiar']('prefijo', 'C2');
    c()['cambiar']('tope', 300000);
    c()['guardarCaja']();
    const req = backend.expectOne(r => r.url === '/api/cajas' && r.method === 'POST');
    expect(req.request.body).toEqual({ nombre: 'Caja 2', sedeId: 7, bodegaId: 3, prefijoConsecutivo: 'C2', topeEfectivo: 300000, activa: true });
    req.flush({ id: 2 });
    backend.expectOne(r => r.url === '/api/cajas' && r.method === 'GET').flush([]);
  });

  /** Responde vacías las listas que la pestaña Cajas pide al abrirse (bodegas y categorías). */
  const vaciar = () => {
    backend.match(r => r.url === '/api/bodegas').forEach(p => p.flush([]));
    backend.match(r => r.url === '/api/cajas/categorias-movimiento').forEach(p => p.flush([]));
  };

  it('nueva caja y editar abren la ventana flotante; se cierra con la X y no mientras guarda', () => {
    crear(['ADMIN_SISTEMA']);
    c()['pestana'].set('cajas');
    c()['editarCaja'](null);
    fixture.detectChanges();
    const html = fixture.nativeElement as HTMLElement;
    vaciar();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Nueva caja');
    expect(html.querySelector('button[type=submit][form=form-caja]')).not.toBeNull();

    c()['guardando'].set(true);
    c()['cerrarEdicion']();
    expect(c()['edicion']()).not.toBeNull();
    c()['guardando'].set(false);
    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    fixture.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();

    c()['editarCaja']({ id: 1, nombre: 'Caja 1', bodegaId: 3, prefijoConsecutivo: 'C1', topeEfectivo: 500000, activa: true });
    vaciar();
    backend.expectOne(r => r.url === '/api/usuarios').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    backend.expectOne('/api/cajas/1/usuarios').flush([]);
    fixture.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Editar caja');
    expect(html.textContent).toContain('Quién puede usarla');
    expect(html.textContent).toContain('Guardar quién la usa');
  });

  it('el PIN pide la contraseña, son 6 dígitos y los campos se vacían al enviar', () => {
    crear(['SUPERVISOR_VENTAS']);
    c()['passwordActual'].set('Secreta123');
    c()['pinNuevo'].set('12345');
    c()['guardarPin']();
    backend.expectNone('/api/autorizaciones/mi-pin');
    c()['pinNuevo'].set('123456');
    c()['guardarPin']();
    const req = backend.expectOne(r => r.url === '/api/autorizaciones/mi-pin' && r.method === 'PUT');
    expect(req.request.body).toEqual({ passwordActual: 'Secreta123', pin: '123456' });
    expect(c()['pinNuevo']()).toBe('');
    expect(c()['passwordActual']()).toBe('');
    req.flush(null);
  });

  describe('turnos de otros (spec 048)', () => {
    const pestanas = () => [...(fixture.nativeElement as HTMLElement).querySelectorAll('[role="tab"]')].map(b => b.textContent?.trim());

    it('sin el permiso no aparece la pestaña Cajas abiertas', () => {
      crear(['ADMINISTRADOR']);
      expect(pestanas()).not.toContain('Cajas abiertas');
    });

    it('con el permiso aparece la pestaña y carga las cajas abiertas', () => {
      crear(['ADMIN_SISTEMA'], ['TURNO_OPERAR_AJENO']);
      expect(pestanas()).toContain('Cajas abiertas');
      c()['pestana'].set('abiertas');
      fixture.detectChanges();
      backend.expectOne('/api/turnos/abiertos').flush([]);
      fixture.detectChanges();
      expect(texto()).toContain('No hay cajas con turno abierto.');
    });

    it('el historial dice "Cerrado por" solo cuando lo cerró otra persona, no el cajero', () => {
      crear(['SUPERVISOR_VENTAS']);
      c()['ver'](pendiente);
      backend.expectOne('/api/turnos/9').flush({ ...pendiente, cajeroId: 3, cerradoPorId: 7, cerradoPor: 'Diana Dueña' });
      fixture.detectChanges();
      expect(texto()).toContain('Cerrado por Diana Dueña');
      c()['ver'](pendiente);
      backend.expectOne('/api/turnos/9').flush({ ...pendiente, cajeroId: 3, cerradoPorId: 3, cerradoPor: 'Pedro Cajero' });
      fixture.detectChanges();
      expect(texto()).not.toContain('Cerrado por');
    });
  });
});

describe('Autorización con PIN', () => {
  let fixture: ComponentFixture<AutorizacionPin>;
  let backend: HttpTestingController;
  const a = () => fixture.componentInstance as unknown as Record<string, any>;

  it('envía correo y PIN en el cuerpo, borra el PIN del campo y entrega el permiso', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AutorizacionPin);
    fixture.componentRef.setInput('accion', 'RETIRO');
    fixture.componentRef.setInput('turnoId', 9);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('el retiro de efectivo');
    let recibido: { token: string; supervisor: string } | null = null;
    (fixture.componentInstance.autorizado as any).subscribe((v: { token: string; supervisor: string }) => (recibido = v));
    a()['correo'].set(' ana@ferreteria.co ');
    a()['pin'].set('12a456');
    a()['enviar']();
    backend.expectNone('/api/autorizaciones');
    a()['pin'].set('123456');
    a()['enviar']();
    const req = backend.expectOne('/api/autorizaciones');
    expect(req.request.url).not.toContain('123456');
    expect(req.request.body).toEqual({ correo: 'ana@ferreteria.co', pin: '123456', accion: 'RETIRO', turnoId: 9, referenciaId: null });
    expect(a()['pin']()).toBe('');
    req.flush({ token: 'permiso-1', venceEn: '2026-11-19T12:02:00', supervisor: 'Ana' });
    expect(recibido).toEqual({ token: 'permiso-1', supervisor: 'Ana' });
    backend.verify();
  });
});

describe('Autorización con PIN según el rol (D24)', () => {
  /** @param roles roles de la sesión */
  const crear = (roles: string[], dueno = false) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(),
      { provide: SesionService, useValue: { usuario: signal({ id: 7, roles, dueno }), esDueno: () => dueno } }] });
    const f = TestBed.createComponent(AutorizacionPin);
    f.componentRef.setInput('accion', 'ANULAR_VENTA');
    f.componentRef.setInput('turnoId', 9);
    const emitidos: { token: string; supervisor: string }[] = [];
    (f.componentInstance.autorizado as any).subscribe((v: { token: string; supervisor: string }) => emitidos.push(v));
    f.detectChanges();
    return { f, emitidos, el: f.nativeElement as HTMLElement };
  };

  it('el dueño no ve correo ni PIN y entrega la autorización vacía sin llamar al servidor', async () => {
    const { el, emitidos } = crear(['ADMIN_SISTEMA'], true);
    await Promise.resolve();
    expect(el.querySelector('#ap-pin')).toBeNull();
    expect(el.textContent).toContain('Como dueño, lo autorizas tú.');
    expect(emitidos).toEqual([{ token: '', supervisor: 'Dueño' }]);
    TestBed.inject(HttpTestingController).expectNone('/api/autorizaciones');
  });

  it('D72: un administrador que no es el dueño sí pide el PIN y no autoriza solo', async () => {
    const { el, emitidos } = crear(['ADMIN_SISTEMA']);
    await Promise.resolve();
    expect(el.querySelector('#ap-pin')).not.toBeNull();
    expect(emitidos).toEqual([]);
  });

  it('otro rol sigue viendo el PIN y no autoriza solo', async () => {
    const { el, emitidos } = crear(['CAJERO']);
    await Promise.resolve();
    expect(el.querySelector('#ap-pin')).not.toBeNull();
    expect(el.textContent).toContain('Nadie autoriza lo suyo');
    expect(emitidos).toEqual([]);
  });
});
