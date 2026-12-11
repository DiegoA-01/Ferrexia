import { Cuadrante, EstadoPlanMejora, PercepcionProveedor, PesosIndicadores } from '../api/modelos';

/** Cuadrantes en el orden en que se muestran (spec 059). */
export const CUADRANTES: readonly Cuadrante[] = ['ESTRATEGICO', 'CUELLO_BOTELLA', 'APALANCADO', 'RUTINARIO'];

/** Nombre de cada cuadrante. */
export const NOMBRE_CUADRANTE: Record<Cuadrante, string> = {
  ESTRATEGICO: 'Estratégico', CUELLO_BOTELLA: 'Cuello de botella', APALANCADO: 'Apalancado', RUTINARIO: 'Rutinario',
};

/** Los seis indicadores de la calificación de un proveedor, con su texto. */
export const INDICADORES: readonly { clave: keyof PesosIndicadores; texto: string }[] = [
  { clave: 'puntualidad', texto: 'Puntualidad' }, { clave: 'cantidad', texto: 'Cantidad' }, { clave: 'calidad', texto: 'Calidad' },
  { clave: 'precio', texto: 'Precio' }, { clave: 'respuesta', texto: 'Respuesta' }, { clave: 'incidencias', texto: 'Incidencias' },
];

/** Texto de la percepción que compras tiene del proveedor. */
export const NOMBRE_PERCEPCION: Record<PercepcionProveedor, string> = {
  NUCLEO: 'Núcleo', DESARROLLO: 'Desarrollo', EXPLOTAR: 'Explotar', MOLESTIA: 'Molestia',
};

/** Texto del estado de un plan de mejora. */
export const NOMBRE_ESTADO_PLAN: Record<EstadoPlanMejora, string> = {
  ABIERTO: 'Abierto', EN_CURSO: 'En curso', CUMPLIDO: 'Cumplido', INCUMPLIDO: 'Incumplido',
};

const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

/**
 * @param fecha fecha ISO ({@code 2026-11-01})
 * @returns el mes y el año, por ejemplo "nov 2026" ("—" si no hay fecha)
 */
export function mesDe(fecha: string | null | undefined): string {
  if (!fecha) {
    return '—';
  }
  const [anio, mes] = fecha.split('-');
  return `${MESES[Number(mes) - 1] ?? mes} ${anio}`;
}
