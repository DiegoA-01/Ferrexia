import { describe, expect, it } from 'vitest';

import { MENU, seccionDeRuta, seccionesVisibles } from './menu';

/**
 * Permisos de cada opción tal como estaban antes de agrupar el menú por categorías (spec 011).
 * Reordenar el menú no debe dar ni quitar acceso: si una opción cambia de rol o de módulo, esta tabla lo detecta.
 */
const PERMISOS: Record<string, { roles?: string[]; modulo?: string }> = {
  '/app/inicio': { roles: undefined, modulo: undefined },
  '/app/solicitudes': { roles: undefined, modulo: 'COMPRAS' },
  '/app/cotizaciones': { roles: ['COMPRADOR', 'ADMIN_COMPRAS', 'APROBADOR', 'AUDITOR'], modulo: 'RFQ_COTIZACIONES' },
  '/app/adjudicaciones': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'SOLICITANTE', 'COMPRADOR', 'APROBADOR', 'ALMACENISTA', 'CAJERO', 'SUPERVISOR_VENTAS', 'VENDEDOR', 'ADMINISTRATIVO', 'AUDITOR'], modulo: 'RFQ_COTIZACIONES' },
  '/app/pedidos': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'SOLICITANTE', 'COMPRADOR', 'APROBADOR', 'ALMACENISTA', 'CAJERO', 'SUPERVISOR_VENTAS', 'VENDEDOR', 'ADMINISTRATIVO', 'AUDITOR'], modulo: 'COMPRAS' },
  '/app/ordenes': { roles: ['COMPRADOR', 'ADMIN_COMPRAS', 'ALMACENISTA', 'ADMINISTRATIVO', 'APROBADOR', 'AUDITOR'], modulo: 'ORDENES_PAGOS' },
  '/app/recepcion': { roles: ['COMPRADOR', 'ADMIN_COMPRAS', 'ALMACENISTA', 'ADMINISTRATIVO', 'APROBADOR', 'AUDITOR'], modulo: 'RECEPCION' },
  '/app/pagos': { roles: ['ADMINISTRATIVO', 'ADMIN_COMPRAS', 'AUDITOR'], modulo: 'ORDENES_PAGOS' },
  '/app/inventario': { roles: undefined, modulo: 'INVENTARIO' },
  '/app/inventario/reabastecimiento': { roles: ['ADMIN_COMPRAS', 'COMPRADOR', 'ALMACENISTA', 'SOLICITANTE', 'AUDITOR', 'ADMIN_SISTEMA'], modulo: 'COMPRAS' },
  '/app/inventario/rotacion': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'COMPRADOR', 'APROBADOR', 'ADMINISTRATIVO', 'AUDITOR', 'ALMACENISTA'], modulo: 'REPORTES' },
  // spec 035: traslados entre empresas del grupo (enviar o recibir)
  '/app/inventario/traslados-grupo': { roles: ['ADMIN_SISTEMA', 'ADMINISTRADOR', 'ALMACENISTA'], modulo: 'INVENTARIO' },
  '/app/despachos': { roles: ['ALMACENISTA', 'ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR'], modulo: 'DESPACHOS' },
  '/app/inventario/movimientos': { roles: undefined, modulo: 'INVENTARIO' },
  // spec 062: bodegas con sus productos (todo interno la ve; anexar pide INVENTARIO_MOVER)
  '/app/inventario/bodegas': { roles: undefined, modulo: 'INVENTARIO' },
  // spec 044: categorías de producto (todo interno la ve; escribir pide CATALOGO_BASE_GESTIONAR)
  '/app/inventario/categorias': { roles: undefined, modulo: 'INVENTARIO' },
  '/app/proveedores': { roles: ['ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR'], modulo: 'PROVEEDORES' },
  // spec 059: calendario de evaluaciones y planes de mejora (PROVEEDOR_VER, como Proveedores)
  '/app/proveedores/calendario': { roles: ['ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR'], modulo: 'PROVEEDORES' },
  '/app/proveedores/planes-mejora': { roles: ['ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR'], modulo: 'PROVEEDORES' },
  '/app/catalogos': { roles: ['ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR', 'ADMIN_SISTEMA'], modulo: 'PROVEEDORES' },
  '/app/pos': { roles: ['CAJERO', 'SUPERVISOR_VENTAS', 'VENDEDOR'], modulo: 'VENTAS' },
  '/app/caja/mi-turno': { roles: ['CAJERO', 'SUPERVISOR_VENTAS'], modulo: 'CAJA' },
  '/app/pedidos-venta': { roles: ['VENDEDOR', 'CAJERO', 'SUPERVISOR_VENTAS', 'ADMIN_SISTEMA'], modulo: 'VENTAS' },
  '/app/ventas': { roles: ['SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'AUDITOR', 'VENDEDOR', 'CAJERO'], modulo: 'VENTAS' },
  // spec 032: domicilios (gestiona, reparte o cobra la contraentrega)
  '/app/domicilios': { roles: ['SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'CAJERO'], modulo: 'VENTAS' },
  '/app/reportes/ventas': { roles: ['SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'AUDITOR', 'VENDEDOR', 'CAJERO'], modulo: 'VENTAS' },
  '/app/reportes/anulaciones': { roles: ['ADMIN_SISTEMA', 'AUDITOR'], modulo: 'VENTAS' },
  '/app/clientes': { roles: ['CAJERO', 'VENDEDOR', 'SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'AUDITOR'], modulo: 'VENTAS' },
  '/app/cartera': { roles: ['CAJERO', 'SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'AUDITOR'], modulo: 'CARTERA' },
  '/app/caja': { roles: ['SUPERVISOR_VENTAS', 'ADMIN_SISTEMA', 'AUDITOR'], modulo: 'CAJA' },
  '/app/tablero': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'AUDITOR'], modulo: 'REPORTES' },
  '/app/reportes/indicadores-compras': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'AUDITOR'], modulo: 'REPORTES' },
  // spec 058: clasificación de productos (KRALJIC_VER)
  '/app/compras/clasificacion': { roles: ['ADMIN_SISTEMA', 'ADMINISTRADOR', 'ADMIN_COMPRAS', 'COMPRADOR', 'APROBADOR', 'AUDITOR'], modulo: 'COMPRAS' },
  '/app/precios': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'AUDITOR'], modulo: 'VENTAS' },
  '/app/reportes': { roles: ['AUDITOR', 'ADMIN_COMPRAS', 'COMPRADOR', 'APROBADOR', 'ADMINISTRATIVO'], modulo: 'REPORTES' },
  '/app/informes': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS'], modulo: 'COMPRAS' },
  '/app/delegaciones': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'SOLICITANTE', 'COMPRADOR', 'APROBADOR', 'ALMACENISTA', 'CAJERO', 'SUPERVISOR_VENTAS', 'VENDEDOR', 'ADMINISTRATIVO', 'AUDITOR'], modulo: 'COMPRAS' },
  '/app/auditoria': { roles: ['AUDITOR', 'ADMIN_SISTEMA'], modulo: 'AUDITORIA' },
  '/app/usuarios': { roles: ['ADMIN_SISTEMA', 'AUDITOR'], modulo: undefined },
  '/app/configuracion': { roles: ['ADMIN_SISTEMA', 'ADMIN_COMPRAS', 'AUDITOR', 'COMPRADOR', 'APROBADOR', 'ADMINISTRATIVO'], modulo: undefined },
  '/app/configuracion/notificaciones': { roles: ['ADMIN_SISTEMA'], modulo: undefined },
};

const opciones = () => MENU.flatMap(s => s.opciones);
const seccionDe = (ruta: string) => MENU.find(s => s.opciones.some(o => o.ruta === ruta))?.titulo;

describe('Menú lateral por categorías (spec 011)', () => {
  it('tiene los siete grupos en orden, con Inicio sola y sin título', () => {
    expect(MENU.map(s => s.titulo)).toEqual(['', 'Ventas', 'Compras', 'Inventario', 'Reportes', 'Gestión humana', 'Gestión']);
    expect(MENU[0].opciones.map(o => o.ruta)).toEqual(['/app/inicio']);
  });

  it('conserva las 41 opciones sin repetir rutas (34 + Calendario de evaluaciones y Planes de mejora de la spec 059 + Bodegas de la spec 062 + Categorías de la spec 044 + Anulaciones de la spec 049 + Indicadores de compras de la spec 057 + Clasificación de productos de la spec 058)', () => {
    const rutas = opciones().map(o => o.ruta);
    expect(rutas.length).toBe(41);
    expect(new Set(rutas).size).toBe(41);
    expect([...rutas].sort()).toEqual(Object.keys(PERMISOS).sort());
  });

  it('ninguna opción gana ni pierde acceso', () => {
    for (const o of opciones()) {
      expect({ ruta: o.ruta, roles: o.roles, modulo: o.modulo })
        .toEqual({ ruta: o.ruta, roles: PERMISOS[o.ruta].roles, modulo: PERMISOS[o.ruta].modulo });
    }
  });

  it('cada pantalla queda en el grupo acordado', () => {
    expect(seccionDe('/app/precios')).toBe('Ventas');
    expect(seccionDe('/app/tablero')).toBe('Reportes');
    expect(seccionDe('/app/reportes/ventas')).toBe('Reportes');
    expect(seccionDe('/app/inventario/rotacion')).toBe('Reportes');
    expect(seccionDe('/app/informes')).toBe('Reportes');
    expect(seccionDe('/app/proveedores')).toBe('Compras');
    expect(seccionDe('/app/catalogos')).toBe('Compras');
    expect(seccionDe('/app/usuarios')).toBe('Gestión humana');
    expect(seccionDe('/app/delegaciones')).toBe('Gestión humana');
    expect(seccionDe('/app/auditoria')).toBe('Gestión');
  });

  it('spec 019: Ventas trae Precios y margen; Reportes trae todos los reportes, incluido el informe de compras', () => {
    const titulos = (t: string) => MENU.find(s => s.titulo === t)!.opciones.map(o => o.texto);
    expect(titulos('Ventas')).toContain('Precios y margen');
    expect(titulos('Reportes')).not.toContain('Precios y margen');
    expect(titulos('Reportes')).toEqual(['Tablero del dueño', 'Indicadores de compras', 'Reportes de compras', 'Reportes de ventas', 'Anulaciones', 'Rotación de productos', 'Informe de compras']);
    expect(titulos('Ventas').some(t => t.toLowerCase().includes('reporte'))).toBe(false);
    // "Reportes de compras" no queda marcada al abrir los reportes de ventas, que cuelgan de su ruta
    expect(opciones().find(o => o.ruta === '/app/reportes')?.exacta).toBe(true);
  });

  it('"Reportes" pasa a llamarse "Reportes de compras" sin cambiar de ruta', () => {
    expect(opciones().find(o => o.ruta === '/app/reportes')?.texto).toBe('Reportes de compras');
  });

  it('los contadores siguen en sus opciones', () => {
    expect(opciones().find(o => o.ruta === '/app/solicitudes')?.contador).toBe('solicitudes');
    expect(opciones().find(o => o.ruta === '/app/inventario')?.contador).toBe('bajoMinimo');
  });

  it('cada categoría tiene su icono (spec 012) y la sección de Inicio no lleva', () => {
    expect(MENU.map(s => [s.titulo, s.icono])).toEqual([
      ['', undefined], ['Ventas', 'point_of_sale'], ['Compras', 'shopping_cart'], ['Inventario', 'inventory_2'],
      ['Reportes', 'bar_chart'], ['Gestión humana', 'groups'], ['Gestión', 'settings'],
    ]);
  });

  it('seccionesVisibles deja solo lo que el rol puede usar y quita los grupos vacíos', () => {
    const con = (roles: string[]) => (r?: readonly string[]) => !r?.length || r.some(x => roles.includes(x));
    expect(seccionesVisibles(con(['ADMIN_SISTEMA'])).map(s => s.titulo))
      .toEqual(['', 'Ventas', 'Compras', 'Inventario', 'Reportes', 'Gestión humana', 'Gestión']);
    const cajero = seccionesVisibles(con(['CAJERO']));
    expect(cajero.map(s => s.titulo)).not.toContain('Gestión');
    expect(cajero.find(s => s.titulo === 'Gestión humana')?.opciones.map(o => o.texto)).toEqual(['Delegaciones']);
  });

  it('seccionesVisibles quita las pantallas de módulos apagados y las categorías que quedan vacías (spec 061)', () => {
    const sinCompras = (m: string | undefined) => m !== 'COMPRAS';
    const secciones = seccionesVisibles(() => true, sinCompras);
    expect(secciones.length).toBeGreaterThan(0);
    expect(secciones.flatMap(s => s.opciones).some(o => o.modulo === 'COMPRAS')).toBe(false);
    expect(seccionesVisibles(() => true).flatMap(s => s.opciones).some(o => o.modulo === 'COMPRAS')).toBe(true);
  });

  it('seccionDeRuta deduce la categoría de la pantalla, también en subpáginas (spec 014)', () => {
    const todas = seccionesVisibles(() => true);
    const de = (url: string) => seccionDeRuta(todas, url)?.titulo ?? null;
    expect(de('/app/tablero')).toBe('Reportes');
    expect(de('/app/reportes/ventas')).toBe('Reportes');
    expect(de('/app/reportes')).toBe('Reportes');
    expect(de('/app/precios')).toBe('Ventas');
    expect(de('/app/ventas')).toBe('Ventas');
    expect(de('/app/ventas?desde=2026-11-01')).toBe('Ventas');
    expect(de('/app/ordenes/15')).toBe('Compras');
    expect(de('/app/inventario/rotacion')).toBe('Reportes');
    expect(de('/app/inventario/42')).toBe('Inventario');
    expect(de('/app/inicio')).toBeNull();
    expect(de('/app/perfil')).toBeNull();
  });
});
