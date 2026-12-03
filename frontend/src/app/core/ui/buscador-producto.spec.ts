import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { Producto } from '../api/modelos';
import { InventarioService } from '../servicios/inventario.service';
import { BuscadorProducto } from './buscador-producto';

describe('BuscadorProducto', () => {
  const tornillo = { id: 6, codigo: 'TOR-006', nombre: 'Tornillo autoperforante' } as Producto;
  let productos: ReturnType<typeof vi.fn>;
  let buscador: BuscadorProducto;

  beforeEach(() => {
    vi.useFakeTimers();
    productos = vi.fn(() => of({ contenido: [tornillo] }));
    buscador = new BuscadorProducto({ productos } as unknown as InventarioService);
  });

  afterEach(() => vi.useRealTimers());

  it('elegir una opción de la lista la deja elegida sin volver a buscar', () => {
    buscador.escribir('TOR');
    vi.advanceTimersByTime(300);
    expect(productos).toHaveBeenCalledTimes(1);

    buscador.escribir('TOR-006 · Tornillo autoperforante'); // lo que pone la lista al elegir
    vi.advanceTimersByTime(300);

    expect(productos).toHaveBeenCalledTimes(1);
    expect(buscador.producto()?.id).toBe(6);
  });

  it('un texto que no es opción sí busca', () => {
    buscador.escribir('TOR');
    vi.advanceTimersByTime(300);
    buscador.escribir('TORN');
    vi.advanceTimersByTime(300);

    expect(productos).toHaveBeenCalledTimes(2);
    expect(buscador.producto()).toBeNull();
  });
});
