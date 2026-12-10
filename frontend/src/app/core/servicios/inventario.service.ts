import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  Bodega, CambioVariantes, CargaMasiva, Categoria, CorreoExportacion, Cronograma, Movimiento, MovimientoLoteNuevo, MovimientoNuevo, RegistroMovimiento, RespuestaLote, StockBodega, InventarioResumen, Pagina, Producto, ProductoConVariantes, ProductoEnSede, ProductoNuevo, Proveedor, Reabastecimiento, ResumenSede, Solicitud, SugerenciaReorden, UnidadMedida, Variantes, Presentacion, PresentacionNueva } from '../api/modelos';
import { api, parametros } from '../http/api';

/** Filtros del kardex; los vacíos no se envían. */
export interface FiltroMovimientos {
  productoId?: number | null;
  bodegaId?: number | null;
  tipo?: string | null;
  desde?: string | null;
  hasta?: string | null;
}

/** Productos, stock, reorden sugerida y carga masiva. */
@Injectable({ providedIn: 'root' })
export class InventarioService {
  private readonly http = inject(HttpClient);

  /**
   * Resumen del inventario con valor y estado de cada producto (reporte de solo lectura).
   *
   * @param categoriaId    filtro opcional
   * @param soloBajoMinimo solo los que están bajo el mínimo
   */
  resumen(categoriaId: number | null, soloBajoMinimo: boolean): Observable<InventarioResumen> {
    return this.http.get<InventarioResumen>(api('/api/reportes/inventario'), { params: parametros({ categoriaId, soloBajoMinimo }) });
  }

  /**
   * @param filtros texto, categoría y estado (por defecto solo los activos); {@code agrupadores: false} deja fuera los
   *                productos generales con variantes (spec 028), para elegir lo que se compra, mueve o vende
   */
  productos(filtros: { texto?: string | null; categoriaId?: number | null; tamano?: number; activo?: boolean; agrupadores?: boolean;
    pagina?: number; bajoMinimo?: boolean }): Observable<Pagina<Producto>> {
    return this.http.get<Pagina<Producto>>(api('/api/productos'), {
      params: parametros({ texto: filtros.texto, categoriaId: filtros.categoriaId, activo: filtros.activo ?? true, agrupadores: filtros.agrupadores,
        bajoMinimo: filtros.bajoMinimo || undefined, page: filtros.pagina, size: filtros.tamano ?? 100, sort: 'nombre,asc' }),
    });
  }

  /** @param datos producto general con sus atributos y una fila por combinación (spec 028) */
  crearConVariantes(datos: ProductoConVariantes): Observable<Variantes> {
    return this.http.post<Variantes>(api('/api/productos/con-variantes'), datos);
  }

  /** @param id producto general; sus atributos y sus variantes con su stock (spec 028) */
  variantes(id: number): Observable<Variantes> {
    return this.http.get<Variantes>(api(`/api/productos/${id}/variantes`));
  }

  /** @param id producto general; @param datos valores nuevos y los datos de las combinaciones que faltan (spec 028) */
  cambiarVariantes(id: number, datos: CambioVariantes): Observable<Variantes> {
    return this.http.put<Variantes>(api(`/api/productos/${id}/variantes`), datos);
  }

  /** @param id producto; detalle para editarlo */
  producto(id: number): Observable<Producto> {
    return this.http.get<Producto>(api(`/api/productos/${id}`));
  }

  /** @param id producto; @param datos todos los campos del formulario; el stock no se toca desde aquí */
  actualizarProducto(id: number, datos: ProductoNuevo): Observable<Producto> {
    return this.http.put<Producto>(api(`/api/productos/${id}`), datos);
  }

  /** @param id producto; @param activar {@code false} lo desactiva (deja de ofrecerse; el historial se conserva) */
  cambiarEstadoProducto(id: number, activar: boolean): Observable<Producto> {
    return this.http.patch<Producto>(api(`/api/productos/${id}/${activar ? 'activar' : 'desactivar'}`), {});
  }

  /**
   * Spec 046: elimina un producto sin perder su historial (el servidor responde 409 si tiene stock o documentos abiertos).
   *
   * @param id producto; un producto general se elimina con sus variantes
   */
  eliminarProducto(id: number): Observable<void> {
    return this.http.delete<void>(api(`/api/productos/${id}`));
  }

  /** @param id producto eliminado; Spec 046: lo restaura (409 si su código ya lo usa otro) */
  restaurarProducto(id: number): Observable<Producto> {
    return this.http.post<Producto>(api(`/api/productos/${id}/restaurar`), {});
  }

  /** Spec 046: productos eliminados (con quién y cuándo). */
  productosEliminados(): Observable<Pagina<Producto>> {
    return this.http.get<Pagina<Producto>>(api('/api/productos'),
      { params: parametros({ eliminados: true, size: 100, sort: 'nombre,asc' }) });
  }

  /** Productos bajo su stock mínimo. */
  alertas(): Observable<Producto[]> {
    return this.http.get<Producto[]>(api('/api/productos/alertas-stock'));
  }

  /** @param producto datos del producto nuevo */
  crear(producto: ProductoNuevo): Observable<Producto> {
    return this.http.post<Producto>(api('/api/productos'), producto);
  }

  categorias(): Observable<Categoria[]> {
    return this.http.get<Categoria[]>(api('/api/categorias'), { params: parametros({ activo: true }) });
  }

  /** @param nombre categoría nueva, creada desde el formulario del producto (spec 026) */
  crearCategoria(nombre: string): Observable<Categoria> {
    return this.http.post<Categoria>(api('/api/categorias'), { nombre });
  }

  /** Spec 044: todas las categorías (activas e inactivas) con su conteo de productos activos. */
  categoriasConConteo(): Observable<Categoria[]> {
    return this.http.get<Categoria[]>(api('/api/categorias'));
  }

  /**
   * Spec 044: cambia el nombre de una categoría.
   *
   * @param id categoría
   * @param nombre nombre nuevo
   */
  renombrarCategoria(id: number, nombre: string): Observable<Categoria> {
    return this.http.put<Categoria>(api(`/api/categorias/${id}`), { nombre });
  }

  /**
   * Spec 044: activa o desactiva una categoría (el servidor responde 409 si tiene productos activos).
   *
   * @param id categoría
   * @param activo estado nuevo
   */
  cambiarEstadoCategoria(id: number, activo: boolean): Observable<Categoria> {
    return this.http.patch<Categoria>(api(`/api/categorias/${id}/${activo ? 'activar' : 'desactivar'}`), {});
  }

  /** Proveedores habilitados para elegir el del costo de referencia (spec 026). */
  proveedoresHabilitados(): Observable<Pagina<Proveedor>> {
    return this.http.get<Pagina<Proveedor>>(api('/api/proveedores'),
      { params: parametros({ estado: 'HABILITADO', size: 100, sort: 'razonSocial,asc' }) });
  }

  /** @param datos alta corta de un proveedor desde el producto (spec 026): solo el nombre es obligatorio */
  crearProveedor(datos: { razonSocial: string; nit?: string; correo?: string; telefono?: string; categoriaIds?: number[] }): Observable<Proveedor> {
    return this.http.post<Proveedor>(api('/api/proveedores'), datos);
  }

  /** Productos por encima de su stock máximo (spec 026, D17). */
  sobreMaximo(): Observable<Producto[]> {
    return this.http.get<Producto[]>(api('/api/productos/sobre-maximo'));
  }

  unidades(): Observable<UnidadMedida[]> {
    return this.http.get<UnidadMedida[]>(api('/api/unidades-medida'), { params: parametros({ activo: true }) });
  }

  /** Cuánto pedir por producto (lo calcula el backend: máximo − stock − por recibir − ya solicitado). */
  sugerencias(): Observable<SugerenciaReorden[]> {
    return this.http.get<SugerenciaReorden[]>(api('/api/reorden/sugerencias'));
  }

  /**
   * Plan de reabastecimiento: qué pedir, cuándo y cuánto según el consumo y el plazo de entrega (lo calcula el backend).
   *
   * @param sedeId sede (vacío = toda la empresa)
   */
  reabastecimiento(sedeId: number | null = null): Observable<Reabastecimiento> {
    return this.http.get<Reabastecimiento>(api('/api/reabastecimiento'), { params: parametros({ sedeId }) });
  }

  /**
   * Cronograma de compras de los próximos meses: compras previstas con su valor estimado y contratos por vencer (lo
   * calcula el backend).
   *
   * @param meses cuántos meses mostrar, de 1 a 6
   */
  cronograma(meses = 3): Observable<Cronograma> {
    return this.http.get<Cronograma>(api('/api/reabastecimiento/cronograma'), { params: parametros({ meses }) });
  }

  /** Comparación de sedes: productos por pedir y traslados posibles en cada una (lo calcula el backend). */
  resumenSedes(): Observable<ResumenSede[]> {
    return this.http.get<ResumenSede[]>(api('/api/reabastecimiento/sedes'));
  }

  /** @param productoId producto; su stock y sus límites en cada sede */
  productoEnSedes(productoId: number): Observable<ProductoEnSede[]> {
    return this.http.get<ProductoEnSede[]>(api(`/api/productos/${productoId}/sedes`));
  }

  /**
   * Fija el mínimo y el máximo de un producto en una sede.
   *
   * @param productoId  producto
   * @param sedeId      sede
   * @param stockMinimo mínimo en la sede (0 = sin mínimo propio)
   * @param stockMaximo máximo en la sede (vacío = sin máximo)
   */
  guardarLimitesSede(productoId: number, sedeId: number, stockMinimo: number, stockMaximo: number | null): Observable<ProductoEnSede> {
    return this.http.put<ProductoEnSede>(api(`/api/productos/${productoId}/sedes/${sedeId}`), { stockMinimo, stockMaximo });
  }

  /**
   * Deja un borrador de solicitud con las cantidades del plan de reabastecimiento.
   *
   * @param fechaRequerida fecha requerida (ISO)
   * @param productoIds    productos elegidos
   * @param sedeId         sede del plan (vacío = toda la empresa)
   */
  borradorReabastecimiento(fechaRequerida: string, productoIds: number[], sedeId: number | null = null): Observable<Solicitud> {
    return this.http.post<Solicitud>(api('/api/reabastecimiento/borrador'), { fechaRequerida, productoIds, sedeId });
  }

  /**
   * Cambia los días hábiles de entrega y de seguridad de un producto (vacío = el de la empresa).
   *
   * @param id               producto
   * @param plazoEntregaDias días hábiles que tarda el proveedor
   * @param diasSeguridad    días hábiles de colchón
   */
  cambiarPlazo(id: number, plazoEntregaDias: number | null, diasSeguridad: number | null): Observable<Producto> {
    return this.http.patch<Producto>(api(`/api/productos/${id}/plazo`), { plazoEntregaDias, diasSeguridad });
  }

  /**
   * Deja un borrador de solicitud con las cantidades sugeridas; el solicitante decide si lo envía.
   *
   * @param fechaRequerida fecha requerida (ISO)
   * @param productoIds    productos elegidos (vacío = todos los sugeridos)
   */
  borradorReorden(fechaRequerida: string, productoIds: number[]): Observable<Solicitud> {
    return this.http.post<Solicitud>(api('/api/reorden/borrador'), { fechaRequerida, productoIds });
  }

  /**
   * Carga masiva por Excel: primero se valida y luego se aplica (todo o nada).
   *
   * @param archivo     .xlsx
   * @param soloValidar {@code true} para revisar sin guardar
   */
  cargaMasiva(archivo: File, soloValidar: boolean): Observable<CargaMasiva> {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post<CargaMasiva>(api('/api/productos/carga-masiva'), datos, { params: parametros({ soloValidar }) });
  }

  /** Plantilla de Excel para la carga masiva. */
  plantilla(): Observable<Blob> {
    return this.http.get(api('/api/productos/carga-masiva/plantilla'), { responseType: 'blob' });
  }

  /** Bodegas activas. */
  bodegas(): Observable<Bodega[]> {
    return this.http.get<Bodega[]>(api('/api/bodegas'), { params: parametros({ activo: true }) });
  }

  /** Todas las bodegas (activas e inactivas) con su conteo de productos con existencia (spec 062). */
  bodegasConConteo(): Observable<Bodega[]> {
    return this.http.get<Bodega[]>(api('/api/bodegas'));
  }

  /** @param id bodega; detalle con su conteo de productos con existencia (spec 062) */
  bodega(id: number): Observable<Bodega> {
    return this.http.get<Bodega>(api(`/api/bodegas/${id}`));
  }

  /**
   * Spec 062: anexa varios productos a una bodega en una sola operación (traslado o existencia inicial). Es todo o
   * nada: si una línea falla el servidor no cambia nada y dice cuál producto falló.
   *
   * @param datos tipo, bodegas, motivo y líneas (el stock solo cambia por movimientos)
   */
  moverLote(datos: MovimientoLoteNuevo): Observable<RespuestaLote> {
    return this.http.post<RespuestaLote>(api('/api/inventario/movimientos/lote'), datos);
  }

  /** @param bodegaId filtro opcional; existencia de cada producto en cada bodega (las cantidades las calcula el backend) */
  stock(bodegaId?: number | null): Observable<StockBodega[]> {
    return this.http.get<StockBodega[]>(api('/api/inventario/stock'), { params: parametros({ bodegaId }) });
  }

  /**
   * Kardex: movimientos de stock, los más recientes primero.
   *
   * @param f      producto, bodega, tipo y rango de fechas (ISO)
   * @param pagina número de página desde 0
   */
  movimientos(f: FiltroMovimientos, pagina: number): Observable<Pagina<Movimiento>> {
    return this.http.get<Pagina<Movimiento>>(api('/api/inventario/movimientos'),
      { params: parametros({ ...f, page: pagina, size: 25, sort: 'creadoEn,desc' }) });
  }

  /** @param datos salida por consumo, ajuste o traslado; el stock solo cambia por movimientos con motivo */
  registrarMovimiento(datos: MovimientoNuevo): Observable<RegistroMovimiento> {
    return this.http.post<RegistroMovimiento>(api('/api/inventario/movimientos'), datos);
  }

  /** @param f producto (obligatorio), bodega, tipo y fechas; kardex en Excel */
  kardexExcel(f: FiltroMovimientos): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/inventario/kardex'), { params: parametros({ ...f, formato: 'xlsx' }), responseType: 'blob' });
  }

  /** @param f mismos filtros del Excel; lo envía al correo del usuario de la sesión */
  kardexPorCorreo(f: FiltroMovimientos): Observable<CorreoExportacion> {
    return this.http.post<CorreoExportacion>(api('/api/exportaciones/inventario/kardex/correo'), {}, { params: parametros({ ...f, formato: 'xlsx' }) });
  }

  /** Envía las existencias en Excel al correo del usuario de la sesión. */
  stockPorCorreo(): Observable<CorreoExportacion> {
    return this.http.post<CorreoExportacion>(api('/api/exportaciones/inventario/stock/correo'), {}, { params: parametros({ formato: 'xlsx' }) });
  }

  /** @param bodegaId bodega ({@code null} = todas); existencias en Excel */
  exportarStock(bodegaId?: number | null): Observable<Blob> {
    return this.http.get(api('/api/exportaciones/inventario/stock'), { params: parametros({ formato: 'xlsx', bodegaId }), responseType: 'blob' });
  }

  /** @param productoId producto @returns sus presentaciones con el valor por unidad (spec 045) */
  presentaciones(productoId: number): Observable<Presentacion[]> {
    return this.http.get<Presentacion[]>(api(`/api/productos/${productoId}/presentaciones`));
  }

  /** @param productoId producto; @param datos presentación nueva */
  crearPresentacion(productoId: number, datos: PresentacionNueva): Observable<Presentacion> {
    return this.http.post<Presentacion>(api(`/api/productos/${productoId}/presentaciones`), datos);
  }

  /** @param productoId producto; @param id presentación; @param datos cambios */
  actualizarPresentacion(productoId: number, id: number, datos: PresentacionNueva): Observable<Presentacion> {
    return this.http.put<Presentacion>(api(`/api/productos/${productoId}/presentaciones/${id}`), datos);
  }

  /** @param productoId producto; @param id presentación; @param activa {@code false} deja de ofrecerse */
  estadoPresentacion(productoId: number, id: number, activa: boolean): Observable<Presentacion> {
    return this.http.patch<Presentacion>(api(`/api/productos/${productoId}/presentaciones/${id}/${activa ? 'activar' : 'desactivar'}`), {});
  }
}
