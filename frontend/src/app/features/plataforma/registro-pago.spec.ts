import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { RegistroPago } from './registro-pago';

const empresa = { id: 1, razonSocial: 'Ferretería Norte S.A.S.', nombreComercial: 'Norte', estado: 'ACTIVA' };
const pagoRecibido = {
  id: 10, empresaId: 1, empresaNombre: 'Norte', valor: 150000.5, metodo: 'TRANSFERENCIA', referencia: 'TR-1', estado: 'RECIBIDO', meses: 3,
  fechaPago: '2026-12-10', periodoDesde: '2026-12-10', periodoHasta: '2027-03-10',
};
const URL_PREVIA = '/api/plataforma/pagos/vista-previa';

describe('Registrar pago de suscripción (spec 061, ventana reutilizable)', () => {
  let fixture: ComponentFixture<RegistroPago>;
  let backend: HttpTestingController;
  let registrados: number;
  let cierres: number;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  /** Vacía las vistas previas pendientes (las que no se cancelaron). */
  const soltarPrevias = () => backend.match(r => r.url === URL_PREVIA).filter(t => !t.cancelled);

  /** Monta la ventana con las entradas dadas. */
  const montar = (entradas: Record<string, unknown> = { empresas: [empresa] }) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RegistroPago);
    for (const [k, v] of Object.entries(entradas)) {
      fixture.componentRef.setInput(k, v);
    }
    registrados = 0;
    cierres = 0;
    fixture.componentInstance.registrado.subscribe(() => registrados++);
    fixture.componentInstance.cerrar.subscribe(() => cierres++);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  describe('con selector de empresa', () => {
    beforeEach(() => montar());

    it('la referencia es obligatoria salvo en efectivo', () => {
      const f = c()['form'];
      f.patchValue({ empresaId: 1, valor: 150000, metodo: 'TRANSFERENCIA', referencia: '' });
      expect(f.controls.referencia.valid).toBe(false);
      f.patchValue({ referencia: 'TR-9' });
      expect(f.controls.referencia.valid).toBe(true);
      f.patchValue({ metodo: 'EFECTIVO', referencia: '' });
      expect(f.controls.referencia.valid).toBe(true);
      f.patchValue({ metodo: 'OTRO' });
      expect(f.controls.referencia.valid).toBe(false);
      soltarPrevias();
    });

    it('muestra el selector de empresa y el título general', () => {
      fixture.detectChanges();
      expect(document.querySelector('#p-emp')).not.toBeNull();
      expect(document.querySelector('#t-pago')?.textContent).toContain('Registrar pago de suscripción');
    });

    it('sin referencia en una transferencia no envía nada', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'TRANSFERENCIA', referencia: '' });
      soltarPrevias();
      c()['registrar']();
      backend.expectNone(r => r.method === 'POST');
    });

    it('la vista previa se muestra tal como llega y avisa si reactiva', () => {
      c()['form'].patchValue({ empresaId: 1 });
      const vp = backend.expectOne(r => r.url === URL_PREVIA);
      expect(vp.request.params.get('empresaId')).toBe('1');
      expect(vp.request.params.get('meses')).toBe('1');
      vp.flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-01-10', reactiva: true });
      fixture.detectChanges();
      const t = document.querySelector('.vista-previa')?.textContent ?? '';
      expect(t).toContain('10 dic 2026');
      expect(t).toContain('10 ene 2027');
      expect(t).toContain('Reactiva la empresa');
    });

    it('cambiar los meses pide otra vista previa', () => {
      c()['form'].patchValue({ empresaId: 1 });
      backend.expectOne(r => r.url === URL_PREVIA).flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-01-10', reactiva: false });
      c()['fijarMeses'](6);
      const vp = backend.expectOne(r => r.url === URL_PREVIA);
      expect(vp.request.params.get('meses')).toBe('6');
      vp.flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-06-10', reactiva: false });
    });

    it('con 24 meses (pago adelantado) sí envía el pago', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 3600000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 24, fechaPago: '2026-12-10' });
      soltarPrevias().forEach(r => r.flush({}));
      c()['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body.meses).toBe(24);
      p.flush(pagoRecibido);
      expect(registrados).toBe(1);
    });

    it('con 121 meses no envía nada y muestra el porqué', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 121, fechaPago: '2026-12-10' });
      soltarPrevias();
      c()['registrar']();
      fixture.detectChanges();
      backend.expectNone(r => r.method === 'POST');
      expect(document.body.textContent).toContain('Máximo 120 meses (10 años).');
      expect(document.querySelector('.aviso-form')?.textContent).toContain('Meses que cubre');
    });

    it('con el formulario vacío sale el aviso con los campos a revisar', () => {
      c()['form'].patchValue({ empresaId: null, valor: null, meses: null, fechaPago: '' });
      soltarPrevias();
      c()['registrar']();
      fixture.detectChanges();
      backend.expectNone(r => r.method === 'POST');
      const aviso = document.querySelector('.aviso-form')?.textContent ?? '';
      expect(aviso).toContain('Revisa los campos marcados');
      expect(aviso).toContain('Empresa');
      expect(aviso).toContain('Valor pagado');
      expect(aviso).toContain('Meses que cubre');
      expect(aviso).toContain('Fecha del pago');
      expect(document.body.textContent).toContain('Elige la empresa que pagó.');
    });

    it('muestra en la ventana el mensaje de error del servidor y no emite registrado', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      soltarPrevias();
      c()['registrar']();
      backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos')
        .flush({ mensaje: 'Datos inválidos', detalles: ['meses: máximo 120 meses (10 años)'] }, { status: 400, statusText: 'Bad Request' });
      fixture.detectChanges();
      expect(document.querySelector('.aviso-form')?.textContent).toContain('meses: máximo 120 meses (10 años)');
      expect(registrados).toBe(0);
    });

    it('registra el pago con lo escrito y emite registrado', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      soltarPrevias().forEach(r => r.flush({}));
      c()['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body).toEqual({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      p.flush(pagoRecibido);
      expect(registrados).toBe(1);
    });

    it('Cancelar emite cerrar', () => {
      fixture.detectChanges();
      (document.querySelector('.pie-vidrio button') as HTMLButtonElement).click();
      expect(cierres).toBe(1);
    });
  });

  describe('con empresa fija', () => {
    beforeEach(() => montar({ empresaFija: empresa }));

    it('no muestra el selector, pone el nombre en el título y pide la vista previa de esa empresa', () => {
      const vp = backend.expectOne(r => r.url === URL_PREVIA);
      expect(vp.request.params.get('empresaId')).toBe('1');
      vp.flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-01-10', reactiva: false });
      fixture.detectChanges();
      expect(document.querySelector('#p-emp')).toBeNull();
      expect(document.querySelector('#t-pago')?.textContent).toContain('Registrar pago · Norte');
    });

    it('manda el empresaId fijo', () => {
      soltarPrevias();
      c()['form'].patchValue({ valor: 150000, metodo: 'EFECTIVO', estado: 'RECIBIDO', meses: 1, fechaPago: '2026-12-10' });
      soltarPrevias();
      c()['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body.empresaId).toBe(1);
      p.flush(pagoRecibido);
    });
  });

  describe('con empresa inicial', () => {
    it('la preselecciona pero deja el selector', () => {
      montar({ empresas: [empresa], empresaInicial: 1 });
      expect(c()['form'].controls.empresaId.value).toBe(1);
      soltarPrevias();
      fixture.detectChanges();
      expect(document.querySelector('#p-emp')).not.toBeNull();
    });
  });
});
