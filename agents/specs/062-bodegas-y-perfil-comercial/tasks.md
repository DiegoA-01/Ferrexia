# Tasks 062

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde. Dos PR: 062-A
(bodegas, sin migración) y 062-B (perfil comercial, V77, después de la 060 y la 061).

## Antes de programar
- [x] T0a: D58 = (a) (razón social y NIT solo desde la consola) y D59 = (a) (sin tabla nueva, anexar = movimientos en
      lote) tomadas el 2026-12-10; spec y plan corregidos; V77 reservada
- [x] T0b (2026-12-10): La persona aprueba la spec

## Entrega 062-A: bodegas con sus productos (sin migración)
- [ ] T1: Conteo de productos con existencia por bodega (`StockProductoBodegaRepository`, `BodegaResponse`,
      `BodegaService`); pruebas
- [ ] T2: `registrarLote` en `MovimientoInventarioService` (tipos, origen y destino, repetidos, orden de bloqueo, todo
      o nada, auditoría `INVENTARIO_LOTE`) y `POST /api/inventario/movimientos/lote` con `INVENTARIO_MOVER`; pruebas
      unitarias, de controlador y `elLoteEsTodoONada` con MySQL real
- [ ] T3: Fugas en `AislamientoEmpresasTest` (lote con bodega o producto de otra empresa; conteo por bodega)
- [ ] T4: Front: Inventario › Bodegas (lista, detalle con existencias y exportar, ventana "Anexar productos" con las dos
      pestañas), opción de menú, catálogo de bodegas por permiso; Vitest

## Entrega 062-B: perfil comercial (V77)
- [ ] T5: `V77__perfil_comercial_empresa.sql`; campos en `Empresa`, `EmpresaResponse` y `EmpresaRequest` (sin razón
      social ni NIT, D58); `EmpresaService.actualizar`; `./mvnw clean`; pruebas
- [ ] T6: Logo: subir, quitar y leer (`POST`/`DELETE`/`GET /api/empresa/logo` con `EMPRESA_GESTIONAR`), firma PNG/JPEG,
      256 KB, archivos sin huérfanos, auditoría `EMPRESA_LOGO`; `LogoEmpresaServiceTest`
- [ ] T7: Tiquete con perfil y logo (`TiqueteResponse`, `VentaService.tiquete`, `htmlTiquete` con la validación del data
      URL y el pie escapado); pruebas back y Vitest
- [ ] T8: PDF de la orden y de tablas con logo y teléfonos (`OrdenPdfGenerador`, `TablaPdfGenerador`,
      `ExportacionService`); pruebas (PDF válido, logo corrupto no rompe)
- [ ] T9: Fuga `elLogoYElPerfilSonDeCadaEmpresa` en `AislamientoEmpresasTest`
- [ ] T10: Front: Configuración › Datos de la empresa con razón social y NIT de solo lectura y la sección Perfil
      comercial (logo con vista previa); `npm run api:tipos`; Vitest
- [ ] T11: `./mvnw verify`, `npm test`; revisión en Docker (bodega externa con productos anexados, tiquete y copia con
      logo y pie, PDF de orden y de reporte); marcar criterios de aceptación y el índice
