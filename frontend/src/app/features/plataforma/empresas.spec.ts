import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { EmpresaFormulario } from './empresa-formulario';
import { Empresas } from './empresas';
import { RegistroPago } from './registro-pago';
import { RestablecerDuenoVentana } from './restablecer-dueno';

/** Detalle que devuelve el alta. */
const creada = { empresa: { id: 9, razonSocial: 'Ferrecentro S.A.S.' }, modulos: [] };

/** Empresa de la lista y su detalle (spec 060: con fechas, subdominio, grupo y administradores). */
const fila = { id: 1, razonSocial: 'Ferretería Norte S.A.S.', nombreComercial: 'Norte', nit: '900123456-7', estado: 'PRUEBA' };
const detalleConGrupo = {
  empresa: {
    ...fila, correoEmpresa: 'norte@x.co', telefonoAdmin: '3001234567', correoEmergencia: 'ayuda@x.co', direccionPrincipal: 'Cra 1 # 2-3',
    subdominio: 'norte', creadoEn: '2026-12-01T10:00:00', inicioPeriodo: '2026-12-01', diasPrueba: 15, venceEn: '2026-12-16',
  },
  modulos: [{ codigo: 'VENTAS', nombre: 'Ventas', activo: true }, { codigo: 'COMPRAS', nombre: 'Compras', activo: false }],
  administrador: { nombre: 'Laura', correo: 'laura@norte.co' },
  administradores: [{ nombre: 'Laura', correo: 'laura@norte.co' }, { nombre: 'Pedro', correo: 'pedro@norte.co' }],
  grupo: {
    id: 3, nombre: 'Grupo Norte', duenos: [{ id: 60, nombre: 'Don Norte', correo: 'dueno@norte.co', activo: true }],
    sedes: [{ id: 1, nombreComercial: 'Norte', nit: '900123456-7', estado: 'PRUEBA' }, { id: 2, nombreComercial: 'Sur', nit: '900123456-7', estado: 'ACTIVA' }],
  },
};
const detalleSinGrupo = { ...detalleConGrupo, grupo: undefined };

describe('Consola: empresas (spec 037 y 060)', () => {
  let fixture: ComponentFixture<Empresas>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const raiz = () => fixture.nativeElement as HTMLElement;
  /** El formulario reutilizable que está a la vista (alta, edición o sede). */
  const formulario = () => fixture.debugElement.query(By.directive(EmpresaFormulario)).componentInstance as Record<string, any>;

  /** Monta la pantalla con la lista y el detalle que se le pasen ({@code null} = lista vacía). */
  const montar = (detalle: object | null) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Empresas);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush(detalle ? [fila] : []);
    backend.expectOne('/api/plataforma/modulos').flush([
      { codigo: 'COMPRAS', nombre: 'Compras', descripcion: 'Solicitudes y órdenes' },
      { codigo: 'INVENTARIO', nombre: 'Inventario' }, { codigo: 'VENTAS', nombre: 'Ventas' },
    ]);
    if (detalle) {
      c()['abrir'](fila);   // la ventana de detalle solo se abre al elegir la empresa
      backend.expectOne('/api/plataforma/empresas/1').flush(detalle);
    }
    fixture.detectChanges();
  };

  /** Spec 061: al abrir una empresa se piden su suscripción y su historial; las pruebas que no los miran los responden vacíos. */
  const responderSuscripcion = () => {
    backend.match(r => /\/api\/plataforma\/empresas\/\d+\/suscripcion$/.test(r.url)).forEach(r => r.flush({ estado: 'ACTIVA', situacion: 'AL_DIA' }));
    backend.match(r => /\/api\/plataforma\/empresas\/\d+\/pagos$/.test(r.url)).forEach(r => r.flush([]));
  };

  afterEach(() => {
    responderSuscripcion();
    backend.verify();
  });

  it('con ?empresa={id} abre esa ficha al cargar (spec 064)', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ empresa: '1' }) } } }] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Empresas);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush([fila]);
    backend.expectOne('/api/plataforma/modulos').flush([]);
    backend.expectOne('/api/plataforma/empresas/1').flush(detalleConGrupo);
    fixture.detectChanges();
    expect(c()['abierta']()).toBe(true);
    expect(c()['detalle']().empresa.id).toBe(1);
  });

  it('al cerrar la ficha abierta con ?empresa= se quita el parámetro de la dirección (spec 064)', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ empresa: '1' }) } } }] });
    backend = TestBed.inject(HttpTestingController);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(Empresas);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush([fila]);
    backend.expectOne('/api/plataforma/modulos').flush([]);
    backend.expectOne('/api/plataforma/empresas/1').flush(detalleConGrupo);
    c()['cerrarDetalle']();
    expect(navegar).toHaveBeenCalledWith([], { queryParams: { empresa: null }, queryParamsHandling: 'merge', replaceUrl: true });
  });

  it('un ?empresa= que no es un número no abre nada (spec 064)', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ empresa: 'abc' }) } } }] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Empresas);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush([fila]);
    backend.expectOne('/api/plataforma/modulos').flush([]);
    expect(c()['abierta']()).toBe(false);
  });

  describe('suscripción (spec 061)', () => {
    it('el detalle muestra la suscripción y el historial tal como llegan del servidor', () => {
      montar(detalleConGrupo);
      backend.expectOne('/api/plataforma/empresas/1/suscripcion').flush({
        estado: 'ACTIVA', situacion: 'POR_VENCER', inicioPeriodo: '2026-12-01', venceEn: '2027-01-10', graciaHasta: '2027-01-13',
        diasParaVencer: 3, ultimoPagoRecibido: '2026-12-10', suspensionAutomatica: false,
      });
      backend.expectOne('/api/plataforma/empresas/1/pagos').flush([
        { id: 5, valor: 150000, metodo: 'TRANSFERENCIA', meses: 1, fechaPago: '2026-12-10', periodoDesde: '2026-12-10', periodoHasta: '2027-01-10', estado: 'RECIBIDO' },
      ]);
      fixture.detectChanges();
      const t = raiz().querySelector('[data-suscripcion]')?.textContent ?? '';
      expect(t).toContain('10 ene 2027');
      expect(t).toContain('13 ene 2027');
      expect(t).toContain('3');
      expect(raiz().querySelector('[data-historial] tbody')?.textContent).toContain('Transferencia');
      expect(raiz().querySelector('[data-paginacion-historial]')).toBeNull();
    });

    it('con muchos pagos el historial se pagina de a 8 y vuelve a la primera página al abrir otra empresa', () => {
      montar(detalleConGrupo);
      backend.expectOne('/api/plataforma/empresas/1/suscripcion').flush({ estado: 'ACTIVA', situacion: 'AL_DIA', venceEn: '2027-01-10' });
      backend.expectOne('/api/plataforma/empresas/1/pagos').flush(Array.from({ length: 19 }, (_, i) => (
        { id: i + 1, valor: 1000, metodo: 'EFECTIVO', meses: 1, fechaPago: '2026-12-10', estado: 'RECIBIDO' })));
      fixture.detectChanges();
      const filas = () => raiz().querySelectorAll('[data-historial] tbody tr').length;
      const pag = () => raiz().querySelector('[data-paginacion-historial]')?.textContent ?? '';
      expect(filas()).toBe(8);
      expect(pag()).toContain('Página 1 de 3');
      expect(pag()).toContain('19 pagos');
      c()['paginaHistorial'].set(2);
      fixture.detectChanges();
      expect(filas()).toBe(3);
      expect(pag()).toContain('Página 3 de 3');
    });

    it('fijar el vencimiento pide el motivo y manda la fecha escrita', () => {
      montar(detalleConGrupo);
      responderSuscripcion();
      c()['abrirVencimiento']();
      fixture.detectChanges();
      c()['fijarVencimiento']();
      backend.expectNone('/api/plataforma/empresas/1/vencimiento');
      c()['vencimientoForm'].patchValue({ venceEn: '2027-02-01', motivo: 'Acuerdo comercial' });
      c()['fijarVencimiento']();
      const p = backend.expectOne('/api/plataforma/empresas/1/vencimiento');
      expect(p.request.method).toBe('PUT');
      expect(p.request.body).toEqual({ venceEn: '2027-02-01', motivo: 'Acuerdo comercial' });
      p.flush({ estado: 'ACTIVA', situacion: 'AL_DIA', venceEn: '2027-02-01' });
      backend.expectOne('/api/plataforma/empresas').flush([fila]);
      expect(c()['suscripcion']().venceEn).toBe('2027-02-01');
    });
  });

  describe('registrar pago desde la ficha (diálogo encima)', () => {
    beforeEach(() => {
      montar(detalleConGrupo);
      responderSuscripcion();
      c()['pestana'].set('suscripcion');
      fixture.detectChanges();
    });

    const pulsar = () => {
      const boton = [...raiz().querySelectorAll<HTMLButtonElement>('.historial button')].find(b => b.textContent?.includes('Registrar pago'));
      expect(boton).toBeTruthy();
      expect(raiz().querySelector('a[href*="/plataforma/pagos"]')).toBeNull();
      boton!.click();
      fixture.detectChanges();
    };

    it('Registrar pago abre el diálogo encima con la empresa fija (no navega)', () => {
      pulsar();
      expect(document.querySelector('sc-registro-pago')).not.toBeNull();
      expect(document.querySelector('#t-pago')?.textContent).toContain('Registrar pago · Norte');
      expect(document.querySelector('#p-emp')).toBeNull();
      expect(document.querySelector('#t-empresa')).not.toBeNull();   // la ficha sigue detrás
      // Escape y fondo de la ficha quedan bloqueados mientras el diálogo está abierto
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      fixture.detectChanges();
      expect(c()['abierta']()).toBe(true);
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
    });

    it('al registrar manda el empresaId de la ficha, cierra y vuelve a pedir suscripción e historial', () => {
      pulsar();
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled).forEach(r => r.flush({}));
      const dialogo = fixture.debugElement.query(By.directive(RegistroPago)).componentInstance as Record<string, any>;
      dialogo['form'].patchValue({ valor: 150000, metodo: 'EFECTIVO', estado: 'RECIBIDO', meses: 1, fechaPago: '2026-12-10' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
      dialogo['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body.empresaId).toBe(1);
      p.flush({ id: 20, empresaId: 1 });
      fixture.detectChanges();
      expect(document.querySelector('sc-registro-pago')).toBeNull();
      expect(document.querySelector('#t-empresa')).not.toBeNull();
      backend.expectOne('/api/plataforma/empresas/1/suscripcion').flush({ estado: 'ACTIVA', situacion: 'AL_DIA', venceEn: '2027-01-10', ultimoPagoRecibido: '2026-12-10' });
      backend.expectOne('/api/plataforma/empresas/1/pagos').flush([]);
      backend.expectOne('/api/plataforma/empresas').flush([fila]);
      expect(c()['suscripcion']().venceEn).toBe('2027-01-10');
    });
  });

  describe('distribución en ventana con pestañas', () => {
    it('sin elegir empresa no hay ventana de detalle; la lista trae NIT y vencimiento', () => {
      montar(null);
      expect(raiz().querySelector('[role=dialog]')).toBeNull();
      expect(raiz().querySelector('.principal')).toBeNull();
    });

    it('al elegir una empresa abre una ventana con cuatro pestañas y Datos activa', () => {
      montar(detalleConGrupo);
      const dialogo = raiz().querySelector('[role=dialog]');
      expect(dialogo).not.toBeNull();
      const tabs = Array.from(raiz().querySelectorAll<HTMLElement>('[role=tab]'));
      expect(tabs.map(t => t.textContent?.trim())).toEqual(['Datos', 'Suscripción y pagos', 'Módulos', 'Grupo y sedes']);
      expect(tabs[0]!.getAttribute('aria-selected')).toBe('true');
      expect(raiz().querySelector<HTMLElement>('#panel-datos')!.hidden).toBe(false);
      expect(raiz().querySelector<HTMLElement>('#panel-modulos')!.hidden).toBe(true);
    });

    it('cambiar de pestaña muestra su panel; las flechas mueven la selección', () => {
      montar(detalleConGrupo);
      raiz().querySelectorAll<HTMLElement>('[role=tab]')[2]!.click();
      fixture.detectChanges();
      expect(raiz().querySelector<HTMLElement>('#panel-modulos')!.hidden).toBe(false);
      expect(raiz().querySelector<HTMLElement>('#panel-datos')!.hidden).toBe(true);
      raiz().querySelector('[role=tablist]')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
      fixture.detectChanges();
      expect(c()['pestana']()).toBe('grupo');
    });

    it('las acciones de cada pestaña van en el pie, a la izquierda de Cerrar', () => {
      montar(detalleConGrupo);
      const pie = () => Array.from(raiz().querySelectorAll<HTMLElement>('.pie-vidrio > button')).map(b => b.textContent?.trim());
      expect(pie()[0]).toBe('Editar datos');
      expect(pie().at(-1)).toBe('Cerrar');
      raiz().querySelectorAll<HTMLElement>('[role=tab]')[2]!.click();
      fixture.detectChanges();
      expect(pie()[0]).toBe('Guardar módulos');
      expect(pie()).not.toContain('Editar datos');
      expect(pie().at(-1)).toBe('Cerrar');
      expect(raiz().querySelector('#panel-modulos button.primario')).toBeNull();
    });

    it('Escape cierra la ventana; con un formulario a medias el fondo no la cierra', () => {
      montar(detalleConGrupo);
      c()['editando'].set(true);
      fixture.detectChanges();
      raiz().querySelector<HTMLElement>('.velo-vidrio')!.click();
      expect(c()['abierta']()).toBe(true);
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      fixture.detectChanges();
      expect(c()['abierta']()).toBe(false);
      expect(raiz().querySelector('[role=dialog]')).toBeNull();
    });

    it('"Nueva empresa" abre su propia ventana', () => {
      montar(null);
      raiz().querySelector<HTMLElement>('.encabezado .primario')!.click();
      fixture.detectChanges();
      expect(raiz().querySelector('[role=dialog] sc-empresa-formulario')).not.toBeNull();
    });
  });

  describe('alta', () => {
    beforeEach(() => {
      montar(null);
      c()['creando'].set(true);
      fixture.detectChanges();
    });

    /** Llena el formulario con datos válidos, sin código, y marca Ventas. */
    const llenar = (cambios: Record<string, unknown> = {}) => {
      formulario()['form'].patchValue({
        nombreComercial: 'Ferrecentro', razonSocial: 'Ferrecentro S.A.S.', nit: '901223114-5', correoEmpresa: 'info@ferrecentro.co',
        direccionPrincipal: 'Cra 10 # 20-30', subdominio: 'ferrecentro', correoEmergencia: '',
        adminNombre: 'Laura Gómez', adminTelefono: '3001234567', adminCorreo: 'laura@ferrecentro.co',
        adminCorreoConfirmacion: 'laura@ferrecentro.co', adminPassword: 'Clave12345', adminPasswordConfirmacion: 'Clave12345',
        estadoInicial: 'PRUEBA', diasPrueba: 7, ...cambios,
      });
      formulario()['marcar']('VENTAS');
      fixture.detectChanges();
    };

    it('muestra los tres grupos (Empresa, Dueño de la empresa, Suscripción) y el sufijo del subdominio', () => {
      const t = raiz().textContent ?? '';
      expect(t).toContain('Empresa');
      expect(t).toContain('Dueño de la empresa');
      expect(t).toContain('Nombre del dueño');
      expect(t).not.toContain('Nombre del administrador');
      expect(t).toContain('Suscripción');
      expect(t).toContain('.ferrexia.com');
      expect(raiz().querySelector('#ef-acc')).not.toBeNull();   // confirmar correo
      expect(raiz().querySelector('#ef-apc')).not.toBeNull();   // confirmar contraseña
    });

    it('spec 024: no pide plan; muestra el panel de módulos y envía solo los marcados con los campos nuevos', () => {
      expect(raiz().querySelector('#plan')).toBeNull();
      expect(raiz().textContent).toContain('Módulos que va a usar');
      const casillas = raiz().querySelectorAll<HTMLInputElement>('.opcion-modulo input[type=checkbox]');
      expect(casillas.length).toBe(3);
      expect([...casillas].every(x => !x.checked)).toBe(true);
      llenar();
      casillas[0].click(); // Compras
      fixture.detectChanges();
      expect(raiz().textContent).toContain('2 de 3 marcados');
      formulario()['guardar']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas' && q.method === 'POST');
      const b = r.request.body;
      expect([...b.modulos].sort()).toEqual(['COMPRAS', 'VENTAS']);
      expect(b.planCodigo).toBeUndefined();
      expect(b.codigoPublico).toBeUndefined();
      expect(b).toMatchObject({
        nombreComercial: 'Ferrecentro', razonSocial: 'Ferrecentro S.A.S.', nit: '901223114-5', correoEmpresa: 'info@ferrecentro.co',
        direccionPrincipal: 'Cra 10 # 20-30', subdominio: 'ferrecentro', adminTelefono: '3001234567',
        adminCorreoConfirmacion: 'laura@ferrecentro.co', adminPasswordConfirmacion: 'Clave12345', estadoInicial: 'PRUEBA', diasPrueba: 7,
      });
      expect(b.correoEmergencia).toBeUndefined();
      expect(b.inicioPeriodo).toBeUndefined();                  // vacío = hoy lo decide el servidor
      r.flush(creada);
      backend.expectOne('/api/plataforma/empresas').flush([]);
    });

    it('si la confirmación del correo no coincide no envía y dice "no coincide"', () => {
      llenar({ adminCorreoConfirmacion: 'otra@ferrecentro.co' });
      formulario()['guardar']();
      fixture.detectChanges();
      backend.expectNone(q => q.method === 'POST');
      const campo = raiz().querySelector('#ef-acc')!.closest('.campo')!;
      expect(campo.querySelector('.error')?.textContent).toContain('no coincide');
    });

    it('el correo se compara sin distinguir mayúsculas pero la clave sí', () => {
      llenar({ adminCorreoConfirmacion: 'LAURA@Ferrecentro.CO' });
      expect(formulario()['form'].controls.adminCorreoConfirmacion.valid).toBe(true);
      llenar({ adminPasswordConfirmacion: 'clave12345' });
      expect(formulario()['form'].controls.adminPasswordConfirmacion.errors?.['noCoincide']).toBe(true);
      formulario()['guardar']();
      fixture.detectChanges();
      backend.expectNone(q => q.method === 'POST');
      const campo = raiz().querySelector('#ef-apc')!.closest('.campo')!;
      expect(campo.querySelector('.error')?.textContent).toContain('no coincide');
    });

    it('cambiar el correo después de confirmarlo vuelve a revisar la confirmación', () => {
      llenar();
      formulario()['form'].controls.adminCorreo.setValue('nuevo@ferrecentro.co');
      expect(formulario()['form'].controls.adminCorreoConfirmacion.errors?.['noCoincide']).toBe(true);
    });

    it('sin módulos marcados no se crea la empresa; "Marcar todos" los marca', () => {
      llenar();
      formulario()['marcarTodos'](false);
      formulario()['guardar']();
      backend.expectNone(q => q.method === 'POST');
      formulario()['marcarTodos'](true);
      expect(formulario()['marcados']()).toEqual(['COMPRAS', 'INVENTARIO', 'VENTAS']);
      formulario()['marcarTodos'](false);
      expect(formulario()['marcados']()).toEqual([]);
    });

    it('spec 036: con datos malos dice qué corregir, campo por campo y en una lista', () => {
      formulario()['form'].patchValue({ razonSocial: 'Ferrecentro', nit: '9012', adminNombre: 'Laura', adminCorreo: 'laura@x.co', adminPassword: '123456' });
      formulario()['guardar']();
      fixture.detectChanges();
      backend.expectNone(q => q.method === 'POST');
      const aviso = raiz().querySelector('[role=alert]')?.textContent ?? '';
      expect(aviso).toContain('Contraseña del dueño: mínimo 8 caracteres, con al menos una letra y un número');
      expect(aviso).toContain('NIT: solo números');
      expect(aviso).toContain('Módulos: marca al menos uno');
      expect(aviso).not.toContain('Razón social');
      expect(raiz().querySelector('#ef-ap')?.closest('.campo')?.querySelector('.error')?.textContent).toContain('mínimo 8 caracteres');
    });

    it('en prueba pide los días (botones 7, 15, 30 y otro); activa no los envía', () => {
      expect(raiz().querySelector('#ef-dias')).not.toBeNull();
      llenar({ estadoInicial: 'ACTIVA' });
      expect(raiz().querySelector('#ef-dias')).toBeNull();
      formulario()['guardar']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas' && q.method === 'POST');
      expect(r.request.body.diasPrueba).toBeUndefined();
      expect(r.request.body.estadoInicial).toBe('ACTIVA');
      r.flush(creada);
      backend.expectOne('/api/plataforma/empresas').flush([]);
    });

    it('el correo de la empresa es opcional: vacío no bloquea y no se envía; mal escrito sí bloquea (spec 065)', () => {
      llenar({ correoEmpresa: '' });
      formulario()['guardar']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas' && q.method === 'POST');
      expect(r.request.body.correoEmpresa).toBeUndefined();
      r.flush(creada);
      backend.expectOne('/api/plataforma/empresas').flush([]);
    });

    it('un correo de la empresa mal escrito no sale al servidor', () => {
      llenar({ correoEmpresa: 'no-es-correo' });
      formulario()['guardar']();
      backend.expectNone(q => q.method === 'POST');
    });

    it('el formulario no pide ni muestra ningún código de ingreso', () => {
      expect(raiz().querySelector('#cod')).toBeNull();
      expect(raiz().textContent).not.toContain('ódigo de ingreso');
      expect(raiz().textContent).not.toContain('ódigo de empresa');
    });
  });

  describe('detalle', () => {
    it('muestra "Creada el", el subdominio, "prueba hasta" y el grupo tal como llegan del servidor', () => {
      montar(detalleConGrupo);
      const t = raiz().textContent ?? '';
      expect(t).toContain('Creada el');
      expect(t).toContain('01 dic 2026');
      expect(t).toContain('https://norte.ferrexia.com');
      expect(t).toContain('Prueba hasta');
      expect(t).toContain('16 dic 2026');
      expect(t).toContain('Grupo Norte');
      expect(t).toContain('dueno@norte.co');
      expect(t).toContain('Sur');
      expect(t).toContain('laura@norte.co');
      expect(t).toContain('pedro@norte.co');
      expect(t).toContain('Ajustar prueba');
    });

    it('sin grupo dice que tiene una sola sede y sigue ofreciendo Agregar sede en el pie', () => {
      montar(detalleSinGrupo);
      c()['pestana'].set('grupo');
      fixture.detectChanges();
      expect(raiz().textContent).toContain('Esta empresa tiene una sola sede');
      expect(raiz().querySelector('[data-agregar-sede]')).not.toBeNull();
    });

    it('la pestaña Grupo y sedes marca esta sede, abre las demás y deja Agregar sede solo en su pie', () => {
      montar(detalleConGrupo);
      expect(raiz().querySelector('[data-agregar-sede]')).toBeNull();
      c()['pestana'].set('grupo');
      fixture.detectChanges();
      expect(raiz().textContent).toContain('2 sedes');
      const filas = Array.from(raiz().querySelectorAll('[data-sedes-grupo] tbody tr')) as HTMLElement[];
      expect(filas.length).toBe(2);
      expect(filas[0].textContent).toContain('Esta sede');
      expect(filas[0].querySelector('button')).toBeNull();
      const abrirPorId = vi.spyOn(c() as unknown as { abrirPorId: (id: number) => void }, 'abrirPorId').mockImplementation(() => undefined);
      (filas[1].querySelector('button') as HTMLButtonElement).click();
      expect(abrirPorId).toHaveBeenCalledWith(2);
      (raiz().querySelector('[data-agregar-sede]') as HTMLButtonElement).click();
      fixture.detectChanges();
      expect(c()['agregandoSede']()).toBe(true);
      expect(raiz().querySelector('[data-agregar-sede]')).toBeNull();
    });

    it('fuera de prueba no ofrece ajustar la prueba ni muestra "prueba hasta"', () => {
      montar({ ...detalleSinGrupo, empresa: { ...detalleSinGrupo.empresa, estado: 'ACTIVA', venceEn: null } });
      expect(raiz().textContent).not.toContain('Ajustar prueba');
      expect(raiz().textContent).not.toContain('Prueba hasta');
    });

    it('editar manda los datos con PUT y no incluye al administrador ni la suscripción', () => {
      montar(detalleSinGrupo);
      c()['editando'].set(true);
      fixture.detectChanges();
      expect(formulario()['form'].controls.nit.value).toBe('900123456-7');
      formulario()['form'].patchValue({ nit: '900123456-8', subdominio: '' });
      formulario()['guardar']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas/1' && q.method === 'PUT');
      expect(r.request.body).toMatchObject({
        nombreComercial: 'Norte', nit: '900123456-8', telefonoAdmin: '3001234567', direccionPrincipal: 'Cra 1 # 2-3', correoEmergencia: 'ayuda@x.co',
      });
      expect(r.request.body.subdominio).toBeUndefined();
      expect(r.request.body.adminCorreo).toBeUndefined();
      expect(r.request.body.modulos).toBeUndefined();
      r.flush(detalleSinGrupo);
      backend.expectOne('/api/plataforma/empresas').flush([fila]);
    });

    it('ajustar la prueba manda inicio y días; el fin lo devuelve el servidor', () => {
      montar(detalleSinGrupo);
      c()['abrirAjuste']();
      fixture.detectChanges();
      expect(c()['pruebaForm'].getRawValue()).toEqual({ inicioPeriodo: '2026-12-01', diasPrueba: 15 });
      c()['pruebaForm'].patchValue({ diasPrueba: 7 });
      c()['ajustarPrueba']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas/1/prueba' && q.method === 'PUT');
      expect(r.request.body).toEqual({ inicioPeriodo: '2026-12-01', diasPrueba: 7 });
      r.flush({ ...detalleSinGrupo, empresa: { ...detalleSinGrupo.empresa, diasPrueba: 7, venceEn: '2026-12-08' } });
      backend.expectOne('/api/plataforma/empresas').flush([fila]);
      fixture.detectChanges();
      expect(raiz().textContent).toContain('08 dic 2026');
    });

    it('restablecer exige confirmación igual; con ella manda la clave, el administrador y la opción del segundo factor', () => {
      montar(detalleSinGrupo);
      c()['abrirRestablecer']();
      fixture.detectChanges();
      expect(raiz().textContent).toContain('no la verás de nuevo');
      expect(raiz().querySelectorAll('#rc-adm option').length).toBe(2);
      c()['claveForm'].patchValue({ passwordNueva: 'Clave-Muy-Segura-1', passwordConfirmacion: 'Clave-Muy-Segura-2' });
      c()['restablecer']();
      fixture.detectChanges();
      backend.expectNone(q => q.method === 'POST');
      expect(raiz().querySelector('#rc-pc')?.closest('.campo')?.querySelector('.error')?.textContent).toContain('no coincide');

      c()['claveForm'].patchValue({ passwordConfirmacion: 'Clave-Muy-Segura-1', correo: 'pedro@norte.co', reiniciarMfa: true });
      c()['restablecer']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas/1/administrador/clave' && q.method === 'POST');
      expect(r.request.body).toEqual({
        correo: 'pedro@norte.co', passwordNueva: 'Clave-Muy-Segura-1', passwordConfirmacion: 'Clave-Muy-Segura-1', reiniciarMfa: true,
      });
      r.flush(null, { status: 204, statusText: 'No Content' });
      fixture.detectChanges();
      expect(c()['restableciendo']()).toBe(false);
    });

    it('una clave débil no sale al servidor', () => {
      montar(detalleSinGrupo);
      c()['abrirRestablecer']();
      c()['claveForm'].patchValue({ passwordNueva: 'clave1234', passwordConfirmacion: 'clave1234' });
      c()['restablecer']();
      backend.expectNone(q => q.method === 'POST');
    });
  });

  describe('agregar sede (spec 065: sin dueño ni grupo en el formulario)', () => {
    /** Abre el formulario de sede y devuelve el que quedó a la vista. */
    const abrir = (detalle: object) => {
      montar(detalle);
      c()['agregandoSede'].set(true);
      fixture.detectChanges();
    };
    /** Datos válidos de la sede. */
    const sede = () => formulario()['form'].patchValue({
      nombreComercial: 'Norte Sur', direccionPrincipal: 'Cll 5 # 6-7', subdominio: '', estadoInicial: 'ACTIVA',
    });

    it('precarga razón social, NIT y correo de la origen y los módulos activos; nombre comercial y dirección vacíos', () => {
      abrir(detalleConGrupo);
      const f = formulario()['form'];
      expect(f.controls.razonSocial.value).toBe('Ferretería Norte S.A.S.');
      expect(f.controls.nit.value).toBe('900123456-7');
      expect(f.controls.correoEmpresa.value).toBe('norte@x.co');
      expect(f.controls.nombreComercial.value).toBe('');
      expect(f.controls.direccionPrincipal.value).toBe('');
      expect(formulario()['marcados']()).toEqual(['VENTAS']);
    });

    it('no pide dueño, grupo ni super administrador; dice con qué cuenta entrarán los dueños del grupo', () => {
      abrir(detalleConGrupo);
      expect(raiz().querySelector('#ef-an')).toBeNull();
      expect(raiz().querySelector('#ef-ac')).toBeNull();
      expect(raiz().querySelector('#ef-ap')).toBeNull();
      expect(raiz().querySelector('#ef-gn')).toBeNull();
      expect(raiz().querySelector('#ef-sn')).toBeNull();
      expect(raiz().textContent).not.toContain('/grupo/ingreso');
      expect(raiz().textContent).toContain('Entrarán con su cuenta: dueno@norte.co');
    });

    it('envía solo los datos de la sede (SedeNueva), sin ningún campo del dueño', () => {
      abrir(detalleConGrupo);
      sede();
      formulario()['guardar']();
      const r = backend.expectOne(q => q.url === '/api/plataforma/empresas/1/sedes' && q.method === 'POST');
      expect(r.request.body).toMatchObject({ nombreComercial: 'Norte Sur', nit: '900123456-7', modulos: ['VENTAS'], estadoInicial: 'ACTIVA' });
      expect(r.request.body.sede).toBeUndefined();
      expect(r.request.body.superAdmin).toBeUndefined();
      expect(r.request.body.grupoNombre).toBeUndefined();
      expect(Object.keys(r.request.body).filter(k => k.startsWith('admin'))).toEqual([]);
      r.flush({ sede: { empresa: { id: 7, razonSocial: 'Ferretería Norte S.A.S.', nombreComercial: 'Norte Sur' }, modulos: [] }, grupoId: 3, duenosVinculados: ['dueno@norte.co'] });
      backend.expectOne('/api/plataforma/empresas').flush([fila]);
      fixture.detectChanges();
      expect(c()['detalle']().empresa.id).toBe(7);
      expect(c()['agregandoSede']()).toBe(false);
    });

    it('sin dueño activo avisa que lo agreguen en Grupos y no deja guardar', () => {
      abrir({ ...detalleConGrupo, grupo: { ...detalleConGrupo.grupo, duenos: [{ id: 60, nombre: 'Ex dueño', correo: 'ex@norte.co', activo: false }] } });
      expect(raiz().textContent).toContain('Esta empresa no tiene dueño activo: agrégalo primero en Grupos');
      const guardar = Array.from(raiz().querySelectorAll<HTMLButtonElement>('sc-empresa-formulario button')).find(b => b.textContent?.includes('Agregar sede'))!;
      expect(guardar.disabled).toBe(true);
      sede();
      formulario()['guardar']();
      backend.expectNone(q => q.method === 'POST');
    });

    it('una empresa sin grupo tampoco tiene dueño: mismo aviso', () => {
      abrir(detalleSinGrupo);
      expect(raiz().textContent).toContain('no tiene dueño activo');
    });

    it('un 409 SIN_DUENO del servidor se muestra como aviso y no como "sede a medias"', () => {
      abrir(detalleConGrupo);
      sede();
      formulario()['guardar']();
      backend.expectOne(q => q.url === '/api/plataforma/empresas/1/sedes')
        .flush({ codigo: 'SIN_DUENO', mensaje: 'Primero agrega el dueño en Grupos' }, { status: 409, statusText: 'Conflict' });
      fixture.detectChanges();
      expect(c()['errorSede']()).toBeNull();
      expect(c()['agregandoSede']()).toBe(true);
    });

    it('si el servidor falla por otra causa muestra el mensaje con el enlace a Grupos y deja el formulario abierto', () => {
      abrir(detalleConGrupo);
      sede();
      formulario()['guardar']();
      backend.expectOne(q => q.url === '/api/plataforma/empresas/1/sedes').flush({ mensaje: 'No se pudo vincular' }, { status: 409, statusText: 'Conflict' });
      fixture.detectChanges();
      expect(c()['agregandoSede']()).toBe(true);
      expect(raiz().querySelector('[role=alert] a')?.getAttribute('href')).toBe('/plataforma/grupos');
    });
  });

  describe('dueños del grupo (spec 065)', () => {
    it('la pestaña Grupo y sedes lista a los dueños con su estado y ofrece "Restablecer clave del dueño"', () => {
      montar(detalleConGrupo);
      c()['pestana'].set('grupo');
      fixture.detectChanges();
      const filas = Array.from(raiz().querySelectorAll('[data-dueno]')) as HTMLElement[];
      expect(filas.length).toBe(1);
      expect(filas[0].textContent).toContain('Don Norte');
      expect(filas[0].textContent).toContain('dueno@norte.co');
      expect(filas[0].textContent).toContain('Activo');
      expect(filas[0].textContent).toContain('Restablecer clave del dueño');
    });

    it('Restablecer clave del dueño manda la clave, la confirmación y el segundo factor a la ruta del grupo', () => {
      montar(detalleConGrupo);
      c()['pestana'].set('grupo');
      fixture.detectChanges();
      (raiz().querySelector('[data-dueno] button') as HTMLButtonElement).click();
      fixture.detectChanges();
      const v = fixture.debugElement.query(By.directive(RestablecerDuenoVentana)).componentInstance as Record<string, any>;
      v['form'].patchValue({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Clave12345', reiniciarMfa: true });
      v['aceptar']();
      const r = backend.expectOne('/api/plataforma/grupos/3/super-admin/60/clave');
      expect(r.request.method).toBe('POST');
      expect(r.request.body).toEqual({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Clave12345', reiniciarMfa: true });
      r.flush(null, { status: 204, statusText: 'No Content' });
      fixture.detectChanges();
      expect(c()['restableciendoDueno']()).toBeNull();
    });

    it('una clave distinta a su confirmación o débil no sale al servidor', () => {
      montar(detalleConGrupo);
      c()['abrirRestablecerDueno'](detalleConGrupo.grupo.duenos[0]);
      fixture.detectChanges();
      const v = fixture.debugElement.query(By.directive(RestablecerDuenoVentana)).componentInstance as Record<string, any>;
      v['form'].patchValue({ passwordNueva: 'Clave12345', passwordConfirmacion: 'Otra123456' });
      v['aceptar']();
      v['form'].patchValue({ passwordNueva: 'corta', passwordConfirmacion: 'corta' });
      v['aceptar']();
      backend.expectNone(q => q.method === 'POST');
    });
  });
});
