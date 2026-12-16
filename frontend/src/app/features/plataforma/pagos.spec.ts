import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { Pagos } from './pagos';

const empresa = { id: 1, razonSocial: 'Ferretería Norte S.A.S.', nombreComercial: 'Norte', estado: 'ACTIVA' };
const pagoRecibido = {
  id: 10, empresaId: 1, empresaNombre: 'Norte', valor: 150000.5, metodo: 'TRANSFERENCIA', referencia: 'TR-1', estado: 'RECIBIDO', meses: 3,
  fechaPago: '2026-12-10', periodoDesde: '2026-12-10', periodoHasta: '2027-03-10',
};
const pagoPendiente = { ...pagoRecibido, id: 11, estado: 'PENDIENTE', periodoDesde: undefined, periodoHasta: undefined };

describe('Consola: pagos de suscripción (spec 061)', () => {
  let fixture: ComponentFixture<Pagos>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const raiz = () => fixture.nativeElement as HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Pagos);
    fixture.detectChanges();
    backend.expectOne('/api/plataforma/empresas').flush([empresa]);
    const lista = backend.expectOne(r => r.url === '/api/plataforma/pagos');
    expect(lista.request.params.get('size')).toBe('20');
    lista.flush({ contenido: [pagoRecibido, pagoPendiente], pagina: 0, tamano: 20, totalElementos: 2, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/plataforma/pagos/resumen').flush({
      totales: [{ estado: 'RECIBIDO', cantidad: 1, total: 777000 }, { estado: 'PENDIENTE', cantidad: 1, total: 150000.5 }], totalRecibido: 777000,
    });
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('los totales se muestran tal como llegan, sin sumar en la pantalla', () => {
    const t = raiz().querySelector('.kpis')?.textContent ?? '';
    expect(t).toContain('777.000');
    expect(t).toContain('Total recibido');
    expect(raiz().querySelectorAll('tbody tr').length).toBe(2);
  });

  it('las acciones dependen del estado del pago', () => {
    const filas = [...raiz().querySelectorAll('tbody tr')].map(f => f.querySelector('.acciones-fila')?.textContent ?? '');
    expect(filas[0]).toContain('Anular');
    expect(filas[0]).not.toContain('Marcar recibido');
    expect(filas[1]).toContain('En proceso');
    expect(filas[1]).toContain('Marcar recibido');
  });

  it('los filtros se mandan al servidor y vuelven a pedir lista y totales', () => {
    c()['filtroEmpresa'].set(1);
    c()['filtroEstado'].set('RECIBIDO');
    c()['buscar']();
    const l = backend.expectOne(r => r.url === '/api/plataforma/pagos');
    expect(l.request.params.get('empresaId')).toBe('1');
    expect(l.request.params.get('estado')).toBe('RECIBIDO');
    l.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    const r = backend.expectOne(x => x.url === '/api/plataforma/pagos/resumen');
    expect(r.request.params.get('estado')).toBe('RECIBIDO');
    r.flush({ totales: [], totalRecibido: 0 });
  });

  describe('registrar', () => {
    beforeEach(() => {
      c()['abrirRegistro']();
      fixture.detectChanges();
    });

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
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
    });

    it('sin referencia en una transferencia no envía nada', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'TRANSFERENCIA', referencia: '' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
      c()['registrar']();
      backend.expectNone(r => r.method === 'POST');
    });

    it('la vista previa se muestra tal como llega y avisa si reactiva', () => {
      c()['form'].patchValue({ empresaId: 1 });
      const vp = backend.expectOne(r => r.url === '/api/plataforma/pagos/vista-previa');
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
      backend.expectOne(r => r.url === '/api/plataforma/pagos/vista-previa').flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-01-10', reactiva: false });
      c()['fijarMeses'](6);
      const vp = backend.expectOne(r => r.url === '/api/plataforma/pagos/vista-previa');
      expect(vp.request.params.get('meses')).toBe('6');
      vp.flush({ periodoDesde: '2026-12-10', periodoHasta: '2027-06-10', reactiva: false });
    });

    it('con 24 meses (pago adelantado) sí envía el pago', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 3600000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 24, fechaPago: '2026-12-10' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled).forEach(r => r.flush({}));
      c()['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body.meses).toBe(24);
      p.flush(pagoRecibido);
      backend.expectOne(r => r.method === 'GET' && r.url === '/api/plataforma/pagos').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
      backend.expectOne(r => r.url === '/api/plataforma/pagos/resumen').flush({ totales: [], totalRecibido: 0 });
    });

    it('con 121 meses no envía nada y muestra el porqué', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 121, fechaPago: '2026-12-10' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
      c()['registrar']();
      fixture.detectChanges();
      backend.expectNone(r => r.method === 'POST');
      expect(document.body.textContent).toContain('Máximo 120 meses (10 años).');
      expect(document.querySelector('.aviso-form')?.textContent).toContain('Meses que cubre');
    });

    it('con el formulario vacío sale el aviso con los campos a revisar', () => {
      c()['form'].patchValue({ empresaId: null, valor: null, meses: null, fechaPago: '' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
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

    it('muestra en la ventana el mensaje de error del servidor', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled);
      c()['registrar']();
      backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos')
        .flush({ mensaje: 'Datos inválidos', detalles: ['meses: máximo 120 meses (10 años)'] }, { status: 400, statusText: 'Bad Request' });
      fixture.detectChanges();
      expect(document.querySelector('.aviso-form')?.textContent).toContain('meses: máximo 120 meses (10 años)');
    });

    it('registra el pago con lo escrito y recarga la lista', () => {
      c()['form'].patchValue({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', referencia: '', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      backend.match(r => r.url === '/api/plataforma/pagos/vista-previa').filter(t => !t.cancelled).forEach(r => r.flush({}));
      c()['registrar']();
      const p = backend.expectOne(r => r.method === 'POST' && r.url === '/api/plataforma/pagos');
      expect(p.request.body).toEqual({ empresaId: 1, valor: 150000, metodo: 'EFECTIVO', estado: 'RECIBIDO', meses: 3, fechaPago: '2026-12-10' });
      p.flush(pagoRecibido);
      backend.expectOne(r => r.method === 'GET' && r.url === '/api/plataforma/pagos').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
      backend.expectOne(r => r.url === '/api/plataforma/pagos/resumen').flush({ totales: [], totalRecibido: 0 });
    });
  });

  describe('cambiar estado y anular', () => {
    it('marcar recibido manda el estado y recarga', () => {
      c()['cambiar'](pagoPendiente, 'RECIBIDO');
      const p = backend.expectOne('/api/plataforma/pagos/11/estado');
      expect(p.request.method).toBe('PATCH');
      expect(p.request.body).toEqual({ estado: 'RECIBIDO' });
      p.flush({ ...pagoPendiente, estado: 'RECIBIDO' });
      backend.expectOne(r => r.method === 'GET' && r.url === '/api/plataforma/pagos').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    });

    it('anular pide el motivo: sin motivo no envía nada', () => {
      c()['pedirAnular'](pagoRecibido);
      fixture.detectChanges();
      c()['anular']();
      backend.expectNone('/api/plataforma/pagos/10/anular');
      const boton = document.querySelector<HTMLButtonElement>('button[form="form-anular"]')!;
      expect(boton.disabled).toBe(true);

      c()['motivo'].set('Pago duplicado');
      c()['anular']();
      const p = backend.expectOne('/api/plataforma/pagos/10/anular');
      expect(p.request.body).toEqual({ motivo: 'Pago duplicado' });
      p.flush({ ...pagoRecibido, estado: 'ANULADO' });
      backend.expectOne(r => r.method === 'GET' && r.url === '/api/plataforma/pagos').flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    });
  });
});
