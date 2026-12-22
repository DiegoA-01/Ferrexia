import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { TurnoAbierto } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { CajasAbiertas } from './cajas-abiertas';

const turno: TurnoAbierto = { turnoId: 4, cajaId: 1, caja: 'Caja 1', cajeroId: 9, cajero: 'Pedro Cajero',
  abiertoEn: '2026-12-02T08:00:00', baseApertura: 50000, esperadoEfectivo: 120000 };

describe('Cajas abiertas (spec 048)', () => {
  let fixture: ComponentFixture<CajasAbiertas>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const raiz = () => fixture.nativeElement as HTMLElement;
  const texto = () => raiz().textContent ?? '';

  /** @param lista turnos que responde el backend */
  const crear = (lista: TurnoAbierto[] = [turno]) => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tienePermiso: () => true, tieneModulo: () => true, soloLectura: () => false } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CajasAbiertas);
    fixture.detectChanges();
    backend.expectOne('/api/turnos/abiertos').flush(lista);
    fixture.detectChanges();
  };

  afterEach(() => {
    // los formularios de gasto, ingreso y retiro piden sus categorías (spec 021); aquí no importan
    backend.match(r => r.url === '/api/cajas/categorias-movimiento').forEach(r => r.flush([]));
    backend.verify();
  });

  it('lista cada caja abierta con su cajero, la base y el efectivo esperado', () => {
    crear();
    expect(texto()).toContain('Caja 1');
    expect(texto()).toContain('Pedro Cajero');
    expect(texto()).toContain('$ 120.000');
  });

  it('sin turnos abiertos lo dice', () => {
    crear([]);
    expect(texto()).toContain('No hay cajas con turno abierto.');
  });

  it('elegir Retiro abre el formulario de movimiento del turno elegido', () => {
    crear();
    c()['elegir'](turno, 'RETIRO');
    fixture.detectChanges();
    expect(raiz().querySelector('[role="dialog"]')!.textContent).toContain('Retiro a la bóveda');
    expect(raiz().querySelector('sc-movimiento-caja')).not.toBeNull();
    expect(raiz().querySelector('sc-prearqueo')).toBeNull();
  });

  it('un turno en arqueo sale "En arqueo" con "Continuar arqueo" y sin retiro, gasto, ingreso ni cerrar', () => {
    crear([{ ...turno, estado: 'EN_ARQUEO' }]);
    expect(texto()).toContain('En arqueo');
    const botones = [...raiz().querySelectorAll('td button')].map(b => b.textContent?.trim());
    expect(botones).toEqual(['Continuar arqueo']);
    c()['elegir']({ ...turno, estado: 'EN_ARQUEO' }, 'CONTINUAR');
    fixture.detectChanges();
    expect(raiz().querySelector('[role="dialog"]')!.textContent).toContain('Continuar arqueo');
    backend.expectOne('/api/turnos/4/prearqueo').flush({ turnoId: 4, estadoTurno: 'EN_ARQUEO', intento: 1, recuentosRestantes: 2, todoCuadra: true, medios: [] });
  });

  it('elegir Cerrar turno abre el conteo y, al cerrar, avisa y vuelve a leer las cajas', () => {
    crear();
    c()['elegir'](turno, 'CERRAR');
    fixture.detectChanges();
    expect(raiz().querySelector('sc-prearqueo')).not.toBeNull();
    c()['alCerrar']({ id: 4, estado: 'CERRADO', requiereAprobacion: false });
    fixture.detectChanges();
    expect(raiz().querySelector('[role="dialog"]')).toBeNull();
    backend.expectOne('/api/turnos/abiertos').flush([]);
    fixture.detectChanges();
    expect(texto()).toContain('No hay cajas con turno abierto.');
  });

  it('tras registrar un movimiento cierra la ventana y refresca el esperado', () => {
    crear();
    c()['elegir'](turno, 'GASTO');
    fixture.detectChanges();
    c()['alMover']();
    fixture.detectChanges();
    expect(raiz().querySelector('[role="dialog"]')).toBeNull();
    backend.expectOne('/api/turnos/abiertos').flush([{ ...turno, esperadoEfectivo: 110000 }]);
    fixture.detectChanges();
    expect(texto()).toContain('$ 110.000');
  });
});
