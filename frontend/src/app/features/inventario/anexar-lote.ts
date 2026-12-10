import { MovimientoLoteNuevo, Producto } from '../../core/api/modelos';

/** Máximo de productos por lote (el servidor rechaza más). */
export const FILAS_MAXIMAS_LOTE = 200;

/** Pestaña de la ventana "Anexar productos". */
export type ModoAnexo = 'traer' | 'inicial';

/** Una fila de la ventana: producto y cantidad escritos por la persona. */
export interface FilaLote {
  clave: number;
  producto: Producto | null;
  cantidad: number | null;
}

/**
 * Revisión rápida antes de enviar el lote (el servidor vuelve a validar todo: existencias, bodegas activas y repetidos).
 *
 * @param modo     pestaña elegida
 * @param origen   bodega de origen (solo al traer de otra bodega)
 * @param motivo   motivo (obligatorio en la existencia inicial)
 * @param lineas   filas de la ventana
 * @returns el mensaje del primer problema, o {@code null} si se puede enviar
 */
export function validarLote(modo: ModoAnexo, origen: number | null, motivo: string, lineas: readonly FilaLote[]): string | null {
  if (modo === 'traer' && !origen) {
    return 'Elige la bodega de la que se traen los productos.';
  }
  if (modo === 'inicial' && !motivo.trim()) {
    return 'El motivo de la existencia inicial es obligatorio.';
  }
  if (lineas.length === 0 || lineas.length > FILAS_MAXIMAS_LOTE) {
    return `El lote lleva de 1 a ${FILAS_MAXIMAS_LOTE} productos.`;
  }
  const vistos = new Set<number>();
  for (const f of lineas) {
    if (!f.producto?.id) {
      return 'Elige un producto en cada fila o quita las filas vacías.';
    }
    if (!f.cantidad || f.cantidad <= 0) {
      return `Escribe una cantidad mayor que cero para ${f.producto.codigo}.`;
    }
    if (vistos.has(f.producto.id)) {
      return `${f.producto.codigo} está repetido: deja una sola fila por producto.`;
    }
    vistos.add(f.producto.id);
  }
  return null;
}

/**
 * Arma lo que se manda al servidor (las filas ya pasaron por {@link validarLote}).
 *
 * @param modo    pestaña elegida
 * @param destino bodega a la que se anexan los productos (la que se está viendo)
 * @param origen  bodega de origen (solo al traer)
 * @param motivo  motivo escrito
 * @param lineas  filas de la ventana
 * @returns el cuerpo del lote
 */
export function armarLote(modo: ModoAnexo, destino: number, origen: number | null, motivo: string, lineas: readonly FilaLote[]): MovimientoLoteNuevo {
  return {
    tipo: modo === 'traer' ? 'TRASLADO' : 'AJUSTE_POSITIVO',
    bodegaOrigenId: modo === 'traer' ? origen! : undefined,
    bodegaDestinoId: destino,
    motivo: motivo.trim() || undefined,
    lineas: lineas.map(f => ({ productoId: f.producto!.id!, cantidad: f.cantidad! })),
  };
}
