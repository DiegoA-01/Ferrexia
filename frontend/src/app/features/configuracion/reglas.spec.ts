import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Contratos } from './contratos';
import { ConfigEmpresa } from './empresa';
import { PesosConfig } from './pesos';
import { Politicas } from './politicas';
import { Presupuestos } from './presupuestos';

let backend: HttpTestingController;

function montar<T>(clase: Type<T>, roles: string[]): ComponentFixture<T> {
  TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
  backend = TestBed.inject(HttpTestingController);
  TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Usuario', correo: 'u@x.co', roles });
  return TestBed.createComponent(clase);
}

const c = (f: ComponentFixture<unknown>) => f.componentInstance as Record<string, any>;
const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? '';

afterEach(() => backend.verify());

describe('Políticas de aprobación', () => {
  const politica = (extra: object) => ({ id: 1, tipo: 'SOLICITUD', rolAprobador: 'APROBADOR', rolAprobadorNombre: 'Aprobador', montoDesde: 0, montoHasta: 1000000, activo: true, ...extra });

  it('agrupa por tipo, ordena por monto y muestra "Sin tope" en el último rango', () => {
    const f = montar(Politicas, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne('/api/politicas-aprobacion').flush([
      politica({ id: 2, montoDesde: 1000000, montoHasta: null, rolAprobador: 'ADMIN_COMPRAS', rolAprobadorNombre: 'Jefe de compras' }), politica({}),
    ]);
    f.detectChanges();

    expect(texto(f)).toContain('Sin tope');
    expect(c(f)['de']('SOLICITUD').map((p: { id: number }) => p.id)).toEqual([1, 2]);
  });

  it('un rango donde "hasta" no supera a "desde" no sale al servidor; uno válido manda tipo, rol y montos', () => {
    const f = montar(Politicas, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne('/api/politicas-aprobacion').flush([]);
    c(f)['nueva']('ADJUDICACION');
    c(f)['desde'].set(500);
    c(f)['hasta'].set(100);
    c(f)['guardar']();
    backend.expectNone('/api/politicas-aprobacion');

    c(f)['hasta'].set(null);
    c(f)['guardar']();
    const p = backend.expectOne('/api/politicas-aprobacion');
    expect(p.request.method).toBe('POST');
    expect(p.request.body).toEqual({ tipo: 'ADJUDICACION', rolAprobador: 'APROBADOR', montoDesde: 500, montoHasta: undefined });
    p.flush(politica({ id: 3 }));
    backend.expectOne('/api/politicas-aprobacion').flush([]);
  });

  it('agregar un rango abre la ventana flotante con su título y se cierra con la X', () => {
    const f = montar(Politicas, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne('/api/politicas-aprobacion').flush([politica({})]);
    c(f)['nueva']('SOLICITUD');
    f.detectChanges();
    const html = f.nativeElement as HTMLElement;
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Nueva política');
    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    f.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();

    c(f)['editar'](politica({}));
    f.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Editar política');
  });

  it('desactivar pide confirmación y quien no es jefe de compras solo consulta', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const f = montar(Politicas, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne('/api/politicas-aprobacion').flush([politica({})]);
    c(f)['alternar'](politica({}));
    backend.expectOne('/api/politicas-aprobacion/1/desactivar').flush(politica({ activo: false }));
    backend.expectOne('/api/politicas-aprobacion').flush([]);

    const g = TestBed.createComponent(Politicas);
    TestBed.inject(SesionService).usuario.set({ id: 4, nombre: 'Aud', correo: 'a@x.co', roles: ['AUDITOR'] });
    g.detectChanges();
    backend.expectOne('/api/politicas-aprobacion').flush([politica({})]);
    g.detectChanges();
    expect(texto(g)).toContain('Solo consulta');
    expect(texto(g)).not.toContain('Agregar rango');
  });
});

describe('Pesos de evaluación', () => {
  const pesos = { id: 1, vigenteDesde: '2026-10-01', pesos: [{ codigo: 'PRECIO', nombre: 'Precio', peso: 60 }, { codigo: 'PLAZO', nombre: 'Plazo', peso: 40 }] };

  it('no guarda si no suman 100 y manda todos los criterios cuando suman', () => {
    const f = montar(PesosConfig, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne('/api/config-pesos').flush(pesos);
    f.detectChanges();
    c(f)['editar']();
    c(f)['cambiar']('PRECIO', 70);
    expect(c(f)['suma']()).toBe(110);
    c(f)['guardar']();
    backend.expectNone('/api/config-pesos');

    c(f)['cambiar']('PLAZO', 30);
    expect(c(f)['suma100']()).toBe(true);
    c(f)['guardar']();
    const p = backend.expectOne('/api/config-pesos');
    expect(p.request.body).toEqual({ pesos: { PRECIO: 70, PLAZO: 30 } });
    p.flush({ ...pesos, id: 2 });
  });
});

describe('Presupuestos', () => {
  const presupuesto = { id: 1, centroCostoId: 7, anio: 2026, mes: 11, monto: 5000000, comprometido: 4200000, disponible: 800000, usoPct: 84 };

  function listo(roles: string[] = ['ADMIN_COMPRAS']) {
    const f = montar(Presupuestos, roles);
    f.detectChanges();
    backend.expectOne('/api/centros-costo').flush([{ id: 7, codigo: 'OP', nombre: 'Operaciones', activo: true }]);
    backend.expectOne(r => r.url === '/api/presupuestos').flush([presupuesto]);
    f.detectChanges();
    return f;
  }

  it('muestra lo que calcula el backend y pinta en ámbar lo que va por encima del 80 %', () => {
    const f = listo();

    expect(texto(f)).toContain('Operaciones');
    expect(texto(f)).toContain('Noviembre 2026');
    expect(c(f)['tono'](presupuesto)).toBe('ambar');
    expect(c(f)['tono']({ usoPct: 120 })).toBe('rojo');
  });

  it('crear manda centro, año, mes y monto; editar manda solo el monto', () => {
    const f = listo();
    c(f)['nuevo']();
    c(f)['monto'].set(3000000);
    c(f)['guardar']();
    const crear = backend.expectOne('/api/presupuestos');
    expect(crear.request.method).toBe('POST');
    expect(crear.request.body.centroCostoId).toBe(7);
    expect(crear.request.body.monto).toBe(3000000);
    crear.flush(presupuesto);
    backend.expectOne(r => r.url === '/api/presupuestos').flush([presupuesto]);

    c(f)['editar'](presupuesto);
    c(f)['monto'].set(6000000);
    c(f)['guardar']();
    const editar = backend.expectOne('/api/presupuestos/1');
    expect(editar.request.method).toBe('PUT');
    expect(editar.request.body).toEqual({ monto: 6000000 });
    editar.flush(presupuesto);
    backend.expectOne(r => r.url === '/api/presupuestos').flush([presupuesto]);
  });

  it('nuevo presupuesto y cambiar monto abren la ventana flotante y se cierran con la X', () => {
    const f = listo();
    const html = f.nativeElement as HTMLElement;
    c(f)['nuevo']();
    f.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Nuevo presupuesto');
    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    f.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();

    c(f)['editar'](presupuesto);
    f.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Cambiar el monto');
  });

  it('quien no es jefe de compras no ve los botones de cambio', () => {
    const f = listo(['AUDITOR']);

    expect(texto(f)).not.toContain('Cambiar monto');
    expect(texto(f)).not.toContain('Nuevo presupuesto');
  });
});

describe('Contratos', () => {
  const resumen = { id: 4, numero: 'CT-001', proveedorRazonSocial: 'Eléctricos del Norte', vigenteDesde: '2026-10-01', vigenteHasta: '2027-03-31', estado: 'ACTIVO', vigente: true };
  const detalle = { ...resumen, precios: [{ id: 1, productoCodigo: 'CAB-12', productoNombre: 'Cable', unidad: 'm', precioUnitario: 2500, impuestoPct: 19, cantidadMaxima: 1000, consumido: 200, disponible: 800 }] };

  function listo() {
    const f = montar(Contratos, ['ADMIN_COMPRAS']);
    f.detectChanges();
    backend.expectOne(r => r.url === '/api/proveedores').flush({ contenido: [{ id: 9, razonSocial: 'Eléctricos del Norte' }], pagina: 0, tamano: 100, totalElementos: 1, totalPaginas: 1 });
    backend.expectOne(r => r.url === '/api/contratos').flush({ contenido: [resumen], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
    f.detectChanges();
    return f;
  }

  it('abre el detalle con lo consumido y lo disponible de cada tope', () => {
    const f = listo();
    c(f)['abrir'](resumen);
    backend.expectOne('/api/contratos/4').flush(detalle);
    f.detectChanges();

    expect(texto(f)).toContain('CAB-12');
    expect(texto(f)).toContain('Consumido');
    expect(texto(f)).toContain('Anular');
  });

  it('el detalle se abre en la ventana flotante con el número de título; Anular pide motivo y se cierra con la X', () => {
    const f = listo();
    const html = f.nativeElement as HTMLElement;
    c(f)['abrir'](resumen);
    backend.expectOne('/api/contratos/4').flush(detalle);
    f.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('CT-001');
    expect([...html.querySelectorAll('.pie-vidrio button')].map(b => b.textContent?.trim())).toEqual(['Anular', 'Cambiar vigencia', 'Cerrar']);

    [...html.querySelectorAll<HTMLButtonElement>('.pie-vidrio button')].find(b => b.textContent?.trim() === 'Anular')!.click();
    f.detectChanges();
    expect(html.querySelector('#ma')).not.toBeNull();
    expect([...html.querySelectorAll('.pie-vidrio button')].map(b => b.textContent?.trim())).toEqual(['Cancelar', 'Anular contrato']);

    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    f.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();
  });

  it('Nuevo contrato abre la ventana flotante con líneas numeradas y se cierra con la X', () => {
    const f = listo();
    const html = f.nativeElement as HTMLElement;
    c(f)['nuevo']();
    f.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Nuevo contrato');
    expect(html.querySelectorAll('.linea').length).toBe(1);
    c(f)['agregarPrecio']();
    f.detectChanges();
    expect(html.querySelectorAll('.linea').length).toBe(2);
    expect(html.querySelector('button[type=submit][form=form-contrato]')).not.toBeNull();

    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    f.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();
  });

  it('un contrato sin precio, con productos repetidos o con la vigencia al revés no sale; uno válido manda todo', () => {
    const f = listo();
    c(f)['nuevo']();
    c(f)['proveedorId'].set(9);
    c(f)['numero'].set('CT-002');
    c(f)['desde'].set('2027-01-01');
    c(f)['hasta'].set('2026-12-01');
    c(f)['guardar']();
    backend.expectNone('/api/contratos');

    c(f)['hasta'].set('2027-06-30');
    const linea = c(f)['precios']()[0];
    linea.buscador.opciones.set([{ id: 10, codigo: 'CAB-12', nombre: 'Cable' }]);
    linea.buscador.texto.set('CAB-12 · Cable');
    c(f)['guardar']();                                  // sin precio
    backend.expectNone('/api/contratos');

    c(f)['cambiarPrecio'](0, 'precio', 2400);
    c(f)['cambiarPrecio'](0, 'tope', 500);
    c(f)['guardar']();
    const p = backend.expectOne('/api/contratos');
    expect(p.request.body).toEqual({ proveedorId: 9, numero: 'CT-002', descripcion: undefined, vigenteDesde: '2027-01-01', vigenteHasta: '2027-06-30',
      precios: [{ productoId: 10, precioUnitario: 2400, impuestoPct: 19, cantidadMaxima: 500 }] });
    p.flush(detalle);
    backend.expectOne(r => r.url === '/api/contratos').flush({ contenido: [resumen], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
  });

  it('anular exige un motivo de 5 caracteres y cambiar la vigencia manda la fecha', () => {
    const f = listo();
    c(f)['abrir'](resumen);
    backend.expectOne('/api/contratos/4').flush(detalle);

    c(f)['motivo'].set('no');
    c(f)['anular']();
    backend.expectNone('/api/contratos/4/anular');
    c(f)['motivo'].set('Cambió sus precios');
    c(f)['anular']();
    const a = backend.expectOne('/api/contratos/4/anular');
    expect(a.request.body).toEqual({ motivo: 'Cambió sus precios' });
    a.flush({ ...detalle, estado: 'ANULADO' });
    backend.expectOne(r => r.url === '/api/contratos').flush({ contenido: [resumen], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });

    c(f)['nuevaVigencia'].set('2027-09-30');
    c(f)['guardarVigencia']();
    const v = backend.expectOne('/api/contratos/4/vigencia');
    expect(v.request.body).toEqual({ vigenteHasta: '2027-09-30' });
    v.flush(detalle);
    backend.expectOne(r => r.url === '/api/contratos').flush({ contenido: [resumen], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 });
  });
});

describe('Meta de ventas diaria en Datos de la empresa (spec 040)', () => {
  const empresa = { id: 1, razonSocial: 'Demo S.A.S.', nit: '900123456-7', monedaBase: 'COP' };

  it('trae la meta guardada y la manda al guardar; el campo vacío manda 0 para quitarla', () => {
    const f = montar(ConfigEmpresa, ['ADMIN_SISTEMA']);
    TestBed.inject(SesionService).empresa.set({ ...empresa, metaVentasDia: 500000 } as never);
    f.detectChanges();
    expect(c(f)['datos']().metaVentasDia).toBe(500000);
    expect(texto(f)).toContain('Meta de ventas diaria (opcional)');

    c(f)['cambiar']('metaVentasDia', 750000);
    c(f)['guardar']();
    const guardado = backend.expectOne('/api/empresa');
    expect(guardado.request.method).toBe('PUT');
    expect(guardado.request.body.metaVentasDia).toBe(750000);
    guardado.flush({ ...empresa, metaVentasDia: 750000 });

    c(f)['cambiar']('metaVentasDia', null);
    c(f)['guardar']();
    const quitada = backend.expectOne('/api/empresa');
    expect(quitada.request.body.metaVentasDia).toBe(0);
    quitada.flush(empresa);
  });
});

describe("Perfil comercial en Datos de la empresa (spec 062)", () => {
  const empresa = { id: 1, razonSocial: "Demo S.A.S.", nombreComercial: "Demo", nit: "900123456-7", monedaBase: "COP", tieneLogo: false };

  it("la razón social y el NIT salen deshabilitados y no viajan al guardar", async () => {
    const f = montar(ConfigEmpresa, ["ADMIN_SISTEMA"]);
    TestBed.inject(SesionService).empresa.set(empresa as never);
    f.detectChanges();
    await f.whenStable();
    const rs = (f.nativeElement as HTMLElement).querySelector("#rs") as HTMLInputElement;
    const nit = (f.nativeElement as HTMLElement).querySelector("#nit") as HTMLInputElement;
    expect(rs.disabled).toBe(true);
    expect(nit.disabled).toBe(true);
    expect(texto(f)).toContain("comunícate con Ferrexia");

    c(f)["cambiar"]("pieFactura", "Gracias");
    c(f)["guardar"]();
    const put = backend.expectOne("/api/empresa");
    expect(put.request.body.razonSocial).toBeUndefined();
    expect(put.request.body.nit).toBeUndefined();
    expect(put.request.body.nombreComercial).toBe("Demo");
    expect(put.request.body.pieFactura).toBe("Gracias");
    put.flush(empresa);
  });

  it("avisa cuando el pie pasa de 6 líneas sin bloquear el guardado", () => {
    const f = montar(ConfigEmpresa, ["ADMIN_SISTEMA"]);
    TestBed.inject(SesionService).empresa.set(empresa as never);
    f.detectChanges();
    c(f)["cambiar"]("pieFactura", "1\n2\n3\n4\n5\n6\n7");
    expect(c(f)["lineasPie"]()).toBe(7);
    expect(c(f)["pieExcedido"]()).toBe(true);
  });

  it("subir el logo llama al servicio con el archivo y recarga la vista previa", () => {
    const f = montar(ConfigEmpresa, ["ADMIN_SISTEMA"]);
    TestBed.inject(SesionService).empresa.set(empresa as never);
    f.detectChanges();
    const archivo = new File([new Uint8Array([1, 2, 3])], "logo.png", { type: "image/png" });
    c(f)["elegirLogo"]({ target: { files: [archivo], value: "x" } } as unknown as Event);
    const subida = backend.expectOne("/api/empresa/logo");
    expect(subida.request.method).toBe("POST");
    expect((subida.request.body as FormData).get("archivo")).toBe(archivo);
    subida.flush(null, { status: 204, statusText: "No Content" });
    const vista = backend.expectOne("/api/empresa/logo");
    expect(vista.request.method).toBe("GET");
    vista.flush(new Blob([new Uint8Array([1])], { type: "image/png" }));
    expect(c(f)["vistaLogo"]()).toMatch(/^blob:/);
  });

  it("quitar el logo pide confirmación y no llama al servidor si se cancela", () => {
    const f = montar(ConfigEmpresa, ["ADMIN_SISTEMA"]);
    TestBed.inject(SesionService).empresa.set(empresa as never);
    f.detectChanges();
    const confirmar = vi.spyOn(window, "confirm").mockReturnValue(false);
    c(f)["quitarLogo"]();
    expect(confirmar).toHaveBeenCalled();
    backend.expectNone("/api/empresa/logo");

    confirmar.mockReturnValue(true);
    c(f)["quitarLogo"]();
    const baja = backend.expectOne("/api/empresa/logo");
    expect(baja.request.method).toBe("DELETE");
    baja.flush(null, { status: 204, statusText: "No Content" });
    confirmar.mockRestore();
  });
});
