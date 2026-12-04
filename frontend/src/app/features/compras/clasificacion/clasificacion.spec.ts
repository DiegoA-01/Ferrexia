import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';

import { ClasificacionDetalle, ClasificacionFila, MatrizClasificacion } from '../../../core/api/modelos';
import { SesionService } from '../../../core/sesion/sesion.service';
import { ClasificacionPantalla } from './clasificacion';

const resumen = (cuadrante: string, nombre: string, productos: number) => ({
  cuadrante, nombre, objetivo: 'objetivo ' + nombre, estrategia: 'estrategia', accion: 'accion', productos, gasto: 1000,
  fuentesUnicas: 0, bajoMeta: 0, minimoProveedores: 2,
});
const matriz = {
  calculadoEn: '2026-12-01T02:30:00', unidades: 10, provisionales: 1, faltanCompras: false,
  cuadrantes: [resumen('ESTRATEGICO', 'Estratégico', 3), resumen('APALANCADO', 'Apalancado', 4),
    resumen('CUELLO_BOTELLA', 'Cuello de botella', 2), resumen('RUTINARIO', 'Rutinario', 1)],
} as MatrizClasificacion;
const fila = {
  productoId: 7, codigo: 'BRK-30', nombre: 'Breaker 30 A', tipoUnidad: 'SIMPLE', cuadranteCalculado: 'ESTRATEGICO', cuadrante: 'ESTRATEGICO',
  provisional: false, gasto12m: 5000, participacionGasto: 40, compras12m: 5, proveedoresActivos: 1, plazoDias: 10, puntajeRiesgo: 70,
  claseAbc: 'A', claseXyz: 'X', fuenteUnica: true, bajoMeta: true, calculadoEn: '2026-12-01T02:30:00',
} as ClasificacionFila;
const detalle = {
  fila, sinSustituto: false, objetivo: 'o', estrategia: 'e', accion: 'a', factores: [], historia: [], proveedores: [],
} as ClasificacionDetalle;
const pagina = { contenido: [fila], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 };

describe('Clasificación de productos', () => {
  let fixture: ComponentFixture<ClasificacionPantalla>;
  let backend: HttpTestingController;
  const el = () => fixture.nativeElement as HTMLElement;
  const botones = (t: string) => Array.from(el().querySelectorAll('button')).filter(b => b.textContent?.includes(t));

  const crear = (permisos: string[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: { tienePermiso: (p: string) => permisos.includes(p), soloLectura: () => false } }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ClasificacionPantalla);
    fixture.detectChanges();
    backend.expectOne('/api/compras/clasificacion/matriz').flush(matriz);
    backend.expectOne(r => r.url === '/api/compras/clasificacion/productos').flush(pagina);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  it('dibuja los cuatro cuadrantes y al tocar uno filtra la lista por ese cuadrante', () => {
    crear(['KRALJIC_VER']);
    const cuadrantes = Array.from(el().querySelectorAll('button.cuadrante'));
    expect(cuadrantes.length).toBe(4);
    const texto = el().textContent ?? '';
    ['Estratégico', 'Apalancado', 'Cuello de botella', 'Rutinario'].forEach(t => expect(texto).toContain(t));

    (cuadrantes.find(c => c.textContent?.includes('Cuello de botella')) as HTMLButtonElement).click();
    const req = backend.expectOne(r => r.url === '/api/compras/clasificacion/productos');
    expect(req.request.params.get('cuadrante')).toBe('CUELLO_BOTELLA');
    req.flush({ ...pagina, contenido: [] });
  });

  it('sin KRALJIC_GESTIONAR no muestra recalcular, umbrales ni correcciones', () => {
    crear(['KRALJIC_VER']);
    expect(botones('Recalcular ahora').length).toBe(0);
    expect(botones('Umbrales').length).toBe(0);

    (el().querySelector('tr.fila-clic') as HTMLElement).click();
    backend.expectOne('/api/compras/clasificacion/productos/7').flush(detalle);
    fixture.detectChanges();
    expect(botones('Guardar corrección').length).toBe(0);
  });

  it('con KRALJIC_GESTIONAR la corrección exige cuadrante y una justificación de 10 caracteres o más', () => {
    crear(['KRALJIC_VER', 'KRALJIC_GESTIONAR']);
    expect(botones('Recalcular ahora').length).toBe(1);
    (el().querySelector('tr.fila-clic') as HTMLElement).click();
    backend.expectOne('/api/compras/clasificacion/productos/7').flush(detalle);
    fixture.detectChanges();

    const guardar = () => botones('Guardar corrección')[0] as HTMLButtonElement;
    expect(guardar().disabled).toBe(true);
    const componente = fixture.componentInstance as unknown as {
      cuadranteNuevo: { set(v: string): void }; justificacion: { set(v: string): void };
    };
    componente.cuadranteNuevo.set('RUTINARIO');
    componente.justificacion.set('corto');
    fixture.detectChanges();
    expect(guardar().disabled).toBe(true);

    componente.justificacion.set('El proveedor es de la familia');
    fixture.detectChanges();
    expect(guardar().disabled).toBe(false);
    guardar().click();
    const req = backend.expectOne('/api/compras/clasificacion/productos/7/correccion');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ cuadrante: 'RUTINARIO', justificacion: 'El proveedor es de la familia' });
    req.flush(fila);
    const redetalle = backend.expectOne('/api/compras/clasificacion/productos/7');
    expect(redetalle.request.method).toBe('GET');
    redetalle.flush({ ...detalle, fila: { ...fila, cuadrante: 'RUTINARIO', manual: true } });
    backend.expectOne('/api/compras/clasificacion/matriz').flush(matriz);
    backend.expectOne(r => r.url === '/api/compras/clasificacion/productos').flush(pagina);
    fixture.detectChanges();
    expect(el().textContent).toContain('Breaker 30 A');
    expect(botones('Guardar corrección').length).toBe(1);
  });
});
