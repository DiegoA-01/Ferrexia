import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { IndicadoresCompras } from '../../core/api/modelos';
import { SesionService } from '../../core/sesion/sesion.service';
import { IndicadoresComprasPantalla, mesDe, tendencia } from './indicadores-compras';

const datos: IndicadoresCompras = {
  mes: '2026-11',
  indicadores: [
    { indicador: 'OTIF', nombre: 'Entregas a tiempo y completas', unidad: '%', mayorEsMejor: true, valor: 75, casos: 4, valorAnterior: 80, meta: 90, semaforo: 'ROJO' },
    { indicador: 'AHORRO', nombre: 'Ahorro en compras', unidad: '%', mayorEsMejor: true, valor: 10, secundario: 9.09, casos: 2, valorAnterior: null, meta: 3, semaforo: 'VERDE' },
    { indicador: 'DIAS_PAGO', nombre: 'Días para pagar', unidad: 'días', mayorEsMejor: false, valor: null, casos: 0, valorAnterior: null, meta: 30, semaforo: null },
  ],
};

describe('ayudas de los indicadores', () => {
  it('mesDe arma aaaa-mm', () => expect(mesDe(new Date(2026, 0, 15))).toBe('2026-01'));
  it('tendencia según convenga subir o bajar', () => {
    expect(tendencia(80, 75, true)).toBe('mejor');
    expect(tendencia(80, 75, false)).toBe('peor');
    expect(tendencia(5, 5, false)).toBe('igual');
    expect(tendencia(null, 5, true)).toBeNull();
  });
});

describe('Indicadores de compras', () => {
  let fixture: ComponentFixture<IndicadoresComprasPantalla>;
  let backend: HttpTestingController;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const botones = (t: string) => Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
    .filter(b => b.textContent?.includes(t));

  const crear = (permisos: string[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tienePermiso: (p: string) => permisos.includes(p), soloLectura: () => false } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(IndicadoresComprasPantalla);
    fixture.detectChanges();
    backend.match(r => r.url === '/api/sedes' || r.url === '/api/proveedores').forEach(r => r.flush(r.request.url === '/api/sedes' ? [] : { contenido: [] }));
  };

  afterEach(() => backend.verify());

  it('pide el mes en curso y muestra valor, semáforo, meta, mes anterior y el ahorro contra el último precio', () => {
    crear([]);
    const req = backend.expectOne(r => r.url === '/api/reportes/indicadores-compras');
    expect(req.request.params.get('mes')).toBe(mesDe());
    req.flush(datos);
    fixture.detectChanges();

    expect(texto()).toContain('Entregas a tiempo y completas');
    expect(texto()).toContain('No cumple la meta');
    expect(texto()).toContain('al menos 90');
    expect(texto()).toContain('empeoró');
    expect(texto()).toContain('Frente al último precio pagado');
    expect(texto()).toContain('Sin datos en este mes.');
    expect(texto()).toContain('como máximo 30');
    expect(botones('Cambiar meta').length).toBe(0);
  });

  it('abre el detalle de un indicador con el mismo filtro', () => {
    crear([]);
    backend.expectOne(r => r.url === '/api/reportes/indicadores-compras').flush(datos);
    fixture.detectChanges();
    botones('Ver detalle')[0].click();
    const req = backend.expectOne(r => r.url === '/api/reportes/indicadores-compras/OTIF/detalle');
    expect(req.request.params.get('mes')).toBe(mesDe());
    req.flush([{ referencia: 'OC-3', proveedor: 'B', descripcion: 'Llegó 3 día(s) tarde', valor: 3, cumple: false }]);
    fixture.detectChanges();
    expect(texto()).toContain('Llegó 3 día(s) tarde');
    expect(texto()).toContain('No ayuda');
  });

  it('quien tiene el permiso cambia la meta y se vuelven a pedir los indicadores', () => {
    crear(['META_COMPRAS_GESTIONAR']);
    backend.expectOne(r => r.url === '/api/reportes/indicadores-compras').flush(datos);
    fixture.detectChanges();
    botones('Cambiar meta')[0].click();
    fixture.detectChanges();
    const c = fixture.componentInstance as unknown as Record<string, any>;
    c['nuevaMeta'].set(85);
    botones('Guardar meta')[0].click();
    const put = backend.expectOne(r => r.method === 'PUT' && r.url === '/api/reportes/indicadores-compras/metas/OTIF');
    expect(put.request.body).toEqual({ valorMeta: 85 });
    put.flush({ indicador: 'OTIF', nombre: 'x', unidad: '%', mayorEsMejor: true, valorMeta: 85, propia: true });
    backend.expectOne(r => r.url === '/api/reportes/indicadores-compras').flush(datos);
  });

  it('exporta el resumen y el detalle con el filtro de la pantalla', () => {
    crear([]);
    backend.expectOne(r => r.url === '/api/reportes/indicadores-compras').flush(datos);
    fixture.detectChanges();
    botones('Exportar PDF')[0].click();
    const pdf = backend.expectOne(r => r.url === '/api/exportaciones/reportes/indicadores-compras');
    expect(pdf.request.params.get('formato')).toBe('pdf');
    expect(pdf.request.params.get('mes')).toBe(mesDe());
    expect(pdf.request.params.has('indicador')).toBe(false);
    pdf.flush(new Blob(['x']));

    botones('Ver detalle')[0].click();
    backend.expectOne(r => r.url === '/api/reportes/indicadores-compras/OTIF/detalle').flush([]);
    fixture.detectChanges();
    const enVentana = botones('Exportar Excel');
    enVentana[enVentana.length - 1].click();
    const xlsx = backend.expectOne(r => r.url === '/api/exportaciones/reportes/indicadores-compras');
    expect(xlsx.request.params.get('indicador')).toBe('OTIF');
    expect(xlsx.request.params.get('formato')).toBe('xlsx');
    xlsx.flush(new Blob(['x']));
  });
});
