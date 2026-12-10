# Tasks 062

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde. Dos PR: 062-A
(bodegas, sin migración) y 062-B (perfil comercial, V77, después de la 060 y la 061).

## Antes de programar
- [x] T0a: D58 = (a) (razón social y NIT solo desde la consola) y D59 = (a) (sin tabla nueva, anexar = movimientos en
      lote) tomadas el 2026-12-10; spec y plan corregidos; V77 reservada
- [x] T0b (2026-12-10): La persona aprueba la spec

## Entrega 062-A: bodegas con sus productos (sin migración)
- [x] T1: Conteo de productos con existencia por bodega (`StockProductoBodegaRepository`, `BodegaResponse`,
      `BodegaService`); pruebas
- [x] T2: `registrarLote` en `MovimientoInventarioService` (tipos, origen y destino, repetidos, orden de bloqueo, todo
      o nada, auditoría `INVENTARIO_LOTE`) y `POST /api/inventario/movimientos/lote` con `INVENTARIO_MOVER`; pruebas
      unitarias, de controlador y `elLoteEsTodoONada` con MySQL real
- [x] T3: Fugas en `AislamientoEmpresasTest` (lote con bodega o producto de otra empresa; conteo por bodega)
- [x] T4: Front: Inventario › Bodegas (lista, detalle con existencias y exportar, ventana "Anexar productos" con las dos
      pestañas), opción de menú, catálogo de bodegas por permiso; Vitest

## Entrega 062-B: perfil comercial (V77)
- [x] T5: `V77__perfil_comercial_empresa.sql`; campos en `Empresa`, `EmpresaResponse` y `EmpresaRequest` (sin razón
      social ni NIT, D58); `EmpresaService.actualizar`; `./mvnw clean`; pruebas
- [x] T6: Logo: subir, quitar y leer (`POST`/`DELETE`/`GET /api/empresa/logo` con `EMPRESA_GESTIONAR`), firma PNG/JPEG,
      256 KB, archivos sin huérfanos, auditoría `EMPRESA_LOGO`; `LogoEmpresaServiceTest`
- [x] T7: Tiquete con perfil y logo (`TiqueteResponse`, `VentaService.tiquete`, `htmlTiquete` con la validación del data
      URL y el pie escapado); pruebas back y Vitest
- [x] T8: PDF de la orden y de tablas con logo y teléfonos (`OrdenPdfGenerador`, `TablaPdfGenerador`,
      `ExportacionService`); pruebas (PDF válido, logo corrupto no rompe)
- [x] T9: Fuga `elLogoYElPerfilSonDeCadaEmpresa` en `AislamientoEmpresasTest`
- [x] T10: Front: Configuración › Datos de la empresa con razón social y NIT de solo lectura y la sección Perfil
      comercial (logo con vista previa); `npm run api:tipos`; Vitest
- [x] T10-bis (revisión del arquitecto, 2026-12-10):
  - (importante) `LogoEmpresaService.subir` (≈línea 80): además de la firma, leer **solo la cabecera** con
    `ImageIO.getImageReaders` (`reader.getWidth(0)`/`getHeight(0)`, sin decodificar) y rechazar con 400
    `LOGO_DIMENSIONES` si no se puede leer o pasa de 2000×2000 px. Motivo: un PNG de 256 KB puede declarar
    50000×50000 y descomprimirse a GB en `Image.getInstance` (OpenPDF) al exportar; el `catch (Exception)` de `LogoPdf`
    no atrapa `OutOfMemoryError` y tumba la JVM de todas las empresas. Prueba en `LogoEmpresaServiceTest`: PNG con
    IHDR de 50000×50000 → 400; PNG real pequeño (generado con `ImageIO.write`) → se guarda. Ajustar el `PNG_PEQUENO` de
    `AislamientoEmpresasTest` (hoy es solo la firma + IHDR truncado) a un PNG real de 1×1.
  - (menor) `LogoEmpresaService.logo` (≈línea 127): atrapar `RuntimeException` (además de `IOException`) para que una
    clave inválida (`IllegalArgumentException` del storage) o un `UncheckedIOException` no rompan la impresión del
    tiquete ni el PDF; sigue el `log.warn` y `Optional.empty()`.
  - (menor) Carrera de escrituras en `empresa`: `Empresa` no tiene `@DynamicUpdate` ni `@Version`, así que un
    `PUT /api/empresa` concurrente con una subida de logo reescribe `logo_clave` con el valor viejo (logo roto y archivo
    nuevo huérfano). Arreglo: `@DynamicUpdate` en `Empresa` (solo actualiza columnas cambiadas). Sin migración.
  - (menor) `VentaServiceTest`: una prueba de `tiquete` con perfil (nombre comercial, teléfonos unidos con " · ", uno
    solo, ninguno → `null`, pie, `logo` de `logoDataUrl()` simulado) y sin logo (`logo = null`).
- [ ] T11: `./mvnw verify`, `npm test`; revisión en Docker (bodega externa con productos anexados, tiquete y copia con
      logo y pie, PDF de orden y de reporte); marcar criterios de aceptación y el índice
