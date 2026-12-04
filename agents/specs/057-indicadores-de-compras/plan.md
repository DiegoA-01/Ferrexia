# Plan 057

Rama de construcción por decidir, sacada de `develop` actualizado. Puede ir **en paralelo con la 058**: no comparten tablas.

## Lo que hay hoy (develop d875089)
- `reporte/service/TableroService` (gasto 12 meses, por categoría, proveedor y sede), `RotacionService`,
  `reporte/repository/ReporteRepository` (consultas de reportes), `CuadreDiarioJob` (precedente de tarea diaria).
- `orden_compra.fecha_entrega_esperada` (V1) y versiones de la orden; `recepcion.recibido_en`,
  `recepcion_linea.cantidad_recibida` / `cantidad_rechazada` (V1, V18); `factura_proveedor.fecha_factura` (V19);
  `pago.fecha_pago` (V15); `contrato_proveedor` (V21); `adjudicacion`, `cotizacion_linea`.
- Estados de la orden: `EMITIDA`, `ACEPTADA_PROVEEDOR`, `RECHAZADA_PROVEEDOR`, … (V1).
- Avisos al proveedor: `aviso_proveedor` (V66, spec 051). Notificaciones internas por evento.
- Exportación a Excel y PDF ya existe.

## Base de datos (V70)
```sql
CREATE TABLE meta_compras (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id   BIGINT        NOT NULL,
    indicador    ENUM('OTIF','DIAS_SOLICITUD_ORDEN','AHORRO','COMPRAS_CONTRATO','DIAS_PAGO') NOT NULL,
    valor_meta   DECIMAL(9,2)  NOT NULL,
    vigente_desde DATETIME     NOT NULL,
    vigente_hasta DATETIME     NULL,
    usuario_id   BIGINT        NOT NULL,
    KEY ix_meta_vigente (empresa_id, indicador, vigente_hasta),
    FOREIGN KEY (empresa_id) REFERENCES empresa(id)
) ENGINE=InnoDB;
ALTER TABLE orden_compra ADD COLUMN atraso_avisado_para DATE NULL;  -- fecha esperada ya avisada
-- permisos INDICADOR_COMPRAS_VER y META_COMPRAS_GESTIONAR + rol_permiso (ADMIN_COMPRAS, AUDITOR, ADMIN_SISTEMA)
-- evento de notificación ENTREGA_ATRASADA e INDICADOR_EN_ROJO
```
Sin metas en la tabla vale la meta inicial (constante en el código, documentada).

## Backend
1. `reporte/service/IndicadoresComprasService`: un método por indicador, con `empresaId`, rango de fechas y filtros;
   consultas nuevas en `ReporteRepository` (siempre `WHERE empresa_id = :empresa`).
   - OTIF: esbozo de la guía, corregido con la versión aceptada y sin estados excluidos.
   - Días hábiles: reutilizar el cálculo de días hábiles del reabastecimiento (V26).
   - Ahorro (D37): por línea adjudicada, mediana de las ofertas válidas de esa línea y último precio pagado.
2. `MetaComprasService`: vigente por indicador, cambio con cierre de la anterior y auditoría.
3. `IndicadoresComprasController` (`/api/reportes/indicadores-compras`) y `MetaComprasController`
   (`/api/configuracion/metas-compras`) con `@RequiereModulo` y `@RequierePermiso`.
4. `EntregasAtrasadasJob` (`@Scheduled`, cron en propiedades `app.compras.atrasos-cron`): empresa por empresa con su
   contexto, marca `atraso_avisado_para`, notifica y registra el texto para el proveedor.
5. `IndicadorEnRojoJob` (primer día del mes) o dentro del mismo job mensual.
6. Calendario de pagos: consulta sobre facturas con saldo, agrupada por semana.

## Frontend
- `features/reportes/indicadores-compras` (tarjetas con semáforo, comparación con el mes anterior, detalle).
- `features/configuracion/metas-compras`.
- Pestaña "Entregas atrasadas" en `features/recepcion` y vista "Calendario" en `features/pagos`.
- Menú (`menu.ts`) y botones con `conPermiso` (053). Textos del glosario 052.

## Pruebas
- JUnit primero: un caso por indicador con datos armados a mano (a tiempo y completa, tarde, incompleta, rechazada,
  con versión nueva de fecha); ahorro con 3 ofertas (mediana) y sin compra anterior.
- Aislamiento: fuga entre empresas en `AislamientoEmpresasTest`.
- Job: avisa una vez, no avisa recibidas completas, vuelve a avisar si cambia la fecha.
- Vitest de las pantallas; `sembrar_demo.py` con órdenes a tiempo, tarde e incompletas.
