import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { SemaforoArqueo, Turno } from '../../../core/api/modelos';
import { Prearqueo } from './prearqueo';

/** @param resultados resultado por medio (los que no se nombran, cuadran) */
const semaforo = (resultados: Record<string, 'CUADRA' | 'NO_CUADRA'> = {}, restantes = 2): SemaforoArqueo => {
  const medios = ['EFECTIVO', 'TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA'] as const;
  const rojos = Object.values(resultados).includes('NO_CUADRA');
  return { turnoId: 4, estadoTurno: 'EN_ARQUEO', intento: 1, recuentosRestantes: restantes, todoCuadra: !rojos,
    medios: medios.map(medio => ({ medio, resultado: resultados[medio] ?? 'CUADRA', tieneSoporte: false })) };
};
const cerrado: Turno = { id: 4, estado: 'CERRADO', caja: 'Caja 1' };

describe('Prearqueo', () => {
  let fixture: ComponentFixture<Prearqueo>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const raiz = () => fixture.nativeElement as HTMLElement;
  const boton = (texto: string) => [...raiz().querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.trim() === texto);

  const crear = (enArqueo = false) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Prearqueo);
    fixture.componentRef.setInput('turnoId', 4);
    fixture.componentRef.setInput('enArqueo', enArqueo);
    fixture.detectChanges();
  };

  /** Escribe el efectivo (un billete) y los cuatro medios en 0. */
  const contarTodo = () => {
    const ef = raiz().querySelector('sc-conteo-efectivo');
    expect(ef).not.toBeNull();
    const entrada = raiz().querySelector<HTMLInputElement>('#cc-BILLETE-100000')!;
    entrada.value = '1';
    entrada.dispatchEvent(new Event('input'));
    ['TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA'].forEach(m => c()['contar'](m, 0));
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('"Enviar conteo" espera efectivo y los cuatro medios, y envía el conteo por billete y los ceros', () => {
    crear();
    expect(boton('Enviar conteo')!.disabled).toBe(true);
    const entrada = raiz().querySelector<HTMLInputElement>('#cc-BILLETE-100000')!;
    entrada.value = '1';
    entrada.dispatchEvent(new Event('input'));
    c()['contar']('TARJETA_DEBITO', 0);
    fixture.detectChanges();
    expect(boton('Enviar conteo')!.disabled).toBe(true);
    ['TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA'].forEach(m => c()['contar'](m, 0));
    fixture.detectChanges();
    expect(boton('Enviar conteo')!.disabled).toBe(false);
    let avisado: SemaforoArqueo | null = null;
    fixture.componentInstance.iniciado.subscribe(s => (avisado = s));
    c()['enviar']();
    const r = backend.expectOne('/api/turnos/4/prearqueo');
    expect(r.request.method).toBe('POST');
    expect(r.request.body.conteo).toEqual([{ tipo: 'BILLETE', valor: 100000, cantidad: 1, referencia: undefined }]);
    expect(r.request.body.contadoEfectivo).toBeNull();
    expect(r.request.body.contadoOtros).toEqual({ TARJETA_DEBITO: 0, TARJETA_CREDITO: 0, TRANSFERENCIA: 0, BILLETERA: 0 });
    r.flush(semaforo());
    expect(avisado).not.toBeNull();
  });

  it('tras la respuesta: verdes sin campo, rojos editables y vacíos, y "Recontar" manda solo los rojos', () => {
    crear();
    contarTodo();
    c()['enviar']();
    backend.expectOne('/api/turnos/4/prearqueo').flush(semaforo({ TARJETA_CREDITO: 'NO_CUADRA' }));
    fixture.detectChanges();
    expect(raiz().querySelector('[data-prueba="sello-TARJETA_DEBITO"]')?.textContent).toContain('Cuadra');
    expect(raiz().querySelector('[data-prueba="sello-TARJETA_CREDITO"]')?.textContent).toContain('No cuadra, vuelve a contar');
    expect(raiz().querySelector('#cc-TARJETA_DEBITO')).toBeNull();
    expect(raiz().querySelector('sc-conteo-efectivo')).toBeNull();
    const rojo = raiz().querySelector<HTMLInputElement>('#cc-TARJETA_CREDITO')!;
    expect(rojo.value).toBe('');
    expect(raiz().textContent).toContain('Te quedan 2 recuentos');
    expect(boton('Recontar')!.disabled).toBe(true);
    c()['contar']('TARJETA_CREDITO', 90000);
    fixture.detectChanges();
    c()['enviar']();
    const r = backend.expectOne('/api/turnos/4/prearqueo');
    expect(r.request.body.contadoOtros).toEqual({ TARJETA_CREDITO: 90000 });
    expect(r.request.body.contadoEfectivo).toBeNull();
    expect(r.request.body.conteo).toBeNull();
    r.flush(semaforo({}, 1));
  });

  it('no pinta ningún monto del servidor, ni siquiera si llegara por error', () => {
    crear();
    contarTodo();
    c()['enviar']();
    const s = { ...semaforo({ TARJETA_CREDITO: 'NO_CUADRA' }), esperado: 123456, diferencia: -7000 };
    backend.expectOne('/api/turnos/4/prearqueo').flush(s);
    fixture.detectChanges();
    const texto = raiz().textContent ?? '';
    expect(texto).not.toContain('123.456');
    expect(texto).not.toContain('7.000');
    expect(texto).not.toContain('$');
  });

  it('todo verde: "Cerrar turno" confirma el arqueo sin diferencia y entrega el turno', () => {
    crear(true);
    backend.expectOne('/api/turnos/4/prearqueo').flush(semaforo());
    fixture.detectChanges();
    expect(boton('Cerrar con diferencia')).toBeUndefined();
    let recibido: Turno | null = null;
    fixture.componentInstance.cerrado.subscribe(t => (recibido = t));
    boton('Cerrar turno')!.click();
    const r = backend.expectOne('/api/turnos/4/arqueo');
    expect(r.request.body).toEqual({ observacion: null, aceptoDiferencia: false });
    r.flush(cerrado);
    expect(recibido).not.toBeNull();
  });

  it('con un rojo: "Cerrar con diferencia" pide confirmar y manda aceptoDiferencia; sin recuentos no hay "Recontar"', () => {
    crear(true);
    backend.expectOne('/api/turnos/4/prearqueo').flush(semaforo({ BILLETERA: 'NO_CUADRA' }, 0));
    fixture.detectChanges();
    expect(boton('Recontar')).toBeUndefined();
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    boton('Cerrar con diferencia')!.click();
    backend.expectNone('/api/turnos/4/arqueo');
    boton('Cerrar con diferencia')!.click();
    const r = backend.expectOne('/api/turnos/4/arqueo');
    expect(r.request.body.aceptoDiferencia).toBe(true);
    r.flush(cerrado);
    confirmar.mockRestore();
  });

  it('"Adjuntar soporte" sube el archivo con su medio y muestra "Con soporte"', () => {
    crear();
    const archivo = new File(['%PDF'], 'datafono.pdf', { type: 'application/pdf' });
    c()['subir']('TARJETA_DEBITO', archivo);
    const r = backend.expectOne('/api/turnos/4/soportes');
    const datos = r.request.body as FormData;
    expect(datos.get('medio')).toBe('TARJETA_DEBITO');
    expect((datos.get('archivo') as File).name).toBe('datafono.pdf');
    r.flush({ id: 1, medio: 'TARJETA_DEBITO', documentoId: 9, nombreArchivo: 'datafono.pdf' });
    fixture.detectChanges();
    expect(raiz().querySelector('[data-prueba="soporte-TARJETA_DEBITO"]')?.textContent).toContain('Con soporte');
  });

  it('en arqueo pide el semáforo guardado al iniciar y lo pinta', () => {
    crear(true);
    const r = backend.expectOne('/api/turnos/4/prearqueo');
    expect(r.request.method).toBe('GET');
    r.flush(semaforo({ TRANSFERENCIA: 'NO_CUADRA' }, 1));
    fixture.detectChanges();
    expect(raiz().querySelector('[data-prueba="sello-TRANSFERENCIA"]')?.textContent).toContain('No cuadra');
    expect(raiz().querySelector('[data-prueba="sello-EFECTIVO"]')?.textContent).toContain('Cuadra');
    expect(raiz().textContent).toContain('Te quedan 1 recuento.');
  });
});
