import { TipoDenominacion } from '../../../core/api/modelos';

/** Una fila del conteo del efectivo. */
export interface Denominacion {
  readonly tipo: TipoDenominacion;
  readonly valor: number;
}

/** Billetes colombianos vigentes, de mayor a menor (spec 023). Los mismos que acepta el backend. */
export const BILLETES: readonly Denominacion[] = [100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000]
  .map(valor => ({ tipo: 'BILLETE' as const, valor }));
/** Monedas colombianas vigentes, de mayor a menor. */
export const MONEDAS: readonly Denominacion[] = [1_000, 500, 200, 100, 50].map(valor => ({ tipo: 'MONEDA' as const, valor }));

/** @param d denominación @returns clave única de la fila (el $1.000 está como billete y como moneda) */
export const claveDenominacion = (d: Denominacion): string => `${d.tipo}-${d.valor}`;
