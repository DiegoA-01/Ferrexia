import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { Negociacion } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { NegociacionRfq } from './negociacion';

const datos = (extra: Partial<Negociacion> = {}): Negociacion => ({
  rfqId: 7, estado: 'BORRADOR', editable: true,
  lineas: [{ rfqLineaId: 11, productoId: 3, productoCodigo: 'CEM-50', productoNombre: 'Cemento gris 50 kg', unidadCodigo: 'UND', cantidad: 100, precioObjetivo: 24000, precioMaximo: 26000, ofertasSobreMaximo: [] }],
  checklist: [{ id: 1, item: 'Fijar el precio objetivo y el máximo antes de abrir', orden: 1, cumplido: false }, { id: 2, item: 'Invitar al menos tres proveedores', orden: 2, cumplido: true }],
  ...extra,
});

/** Spec 059: tarjeta Negociación. Los precios son internos y la diferencia contra el máximo la calcula el servidor. */
describe('NegociacionRfq', () => {
  let fixture: ComponentFixture<NegociacionRfq>;
  let backend: HttpTestingController;
  let recibidas: Negociacion[];
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;
  const texto = () => html().textContent ?? '';

  const montar = (permisos: string[], d: Negociacion) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).permisos.set(new Set(permisos));
    fixture = TestBed.createComponent(NegociacionRfq);
    fixture.componentRef.setInput('rfqId', 7);
    recibidas = [];
    fixture.componentInstance.cargada.subscribe(n => recibidas.push(n));
    fixture.detectChanges();
    backend.expectOne('/api/rfqs/7/negociacion').flush(d);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('en borrador, con RFQ_GESTIONAR, los precios son campos editables y se guardan', () => {
    montar(['RFQ_VER', 'RFQ_GESTIONAR'], datos());
    expect(texto()).toContain('el proveedor nunca los ve');
    expect(html().querySelectorAll('input.precio').length).toBe(2);

    c()['cambiar'](11, 'maximo', 27000);
    c()['guardar']();
    const r = backend.expectOne('/api/rfqs/7/negociacion/precios');
    expect(r.request.method).toBe('PUT');
    expect(r.request.body).toEqual({ lineas: [{ rfqLineaId: 11, precioObjetivo: 24000, precioMaximo: 27000 }] });
    r.flush(datos({ lineas: [{ ...datos().lineas![0], precioMaximo: 27000 }] }));
    expect(recibidas.length).toBe(2);
  });

  it('con la RFQ cerrada los precios no se editan aunque haya permiso', () => {
    montar(['RFQ_VER', 'RFQ_GESTIONAR'], datos({ estado: 'CERRADA', editable: false }));
    expect(html().querySelectorAll('input.precio').length).toBe(0);
    expect(texto()).toContain('Con la RFQ cerrada los precios ya no se cambian');
  });

  it('sin RFQ_GESTIONAR solo se consulta: ni campos ni casillas habilitadas', () => {
    montar(['RFQ_VER'], datos());
    expect(html().querySelectorAll('input.precio').length).toBe(0);
    expect([...html().querySelectorAll<HTMLInputElement>('input[type=checkbox]')].every(x => x.disabled)).toBe(true);
  });

  it('marcar un ítem del checklist lo manda y refleja la respuesta del servidor', () => {
    montar(['RFQ_VER', 'RFQ_GESTIONAR'], datos());
    c()['marcar'](1, true);
    const r = backend.expectOne('/api/rfqs/7/negociacion/checklist/1');
    expect(r.request.body).toEqual({ cumplido: true });
    r.flush({ id: 1, item: 'Fijar el precio objetivo y el máximo antes de abrir', orden: 1, cumplido: true });
    expect(c()['datos']().checklist[0].cumplido).toBe(true);
  });

  it('muestra "Sobre el máximo" con la diferencia que manda el servidor', () => {
    const base = datos({ estado: 'CERRADA', editable: false });
    base.lineas![0].ofertasSobreMaximo = [{ proveedorId: 50, proveedor: 'Electro Sur', precioNormalizado: 28000, diferenciaPct: 7.69 }];
    montar(['RFQ_VER'], base);

    expect(texto()).toContain('Sobre el máximo');
    expect(texto()).toContain('Electro Sur');
    expect(texto()).toContain('+7,69 %');
  });
});
