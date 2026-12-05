# Tasks 057

- [x] T1: Tomar D37 (ahorro) y D38 (fecha esperada); aprobar la spec y reservar la V70 en el índice
- [x] T2: V70: `meta_compras`, `orden_compra.atraso_avisado_para`, permisos (con ADMIN_SISTEMA) y eventos
- [x] T3: Pruebas JUnit de los 5 indicadores con datos a mano (antes del código)
- [x] T4: `IndicadoresComprasService` (SQL de solo lectura con `empresa_id` a mano, como 046) y
      `CalculadoraIndicadoresCompras`; controlador con módulo y permiso
- [x] T5: Metas: `MetaComprasService`, controlador, auditoría y semáforo
- [x] T6: `EntregasAtrasadasJob` y aviso mensual de indicadores en rojo; pruebas del job
- [x] T7: Calendario de pagos (consulta y vista en Pagos)
- [x] T8: Front: pantalla de indicadores, metas, entregas atrasadas; menú y botones por permiso; Vitest
- [x] T9: Exportar a Excel y PDF (`GET /api/exportaciones/reportes/indicadores-compras`: resumen, y en PDF el detalle
      de cada indicador; con `indicador`, solo su detalle); glosario 052 con los términos nuevos (2026-12-04)
- [ ] T10: Demo con órdenes a tiempo, tarde e incompletas; `./mvnw verify`, `ng test`, revisión en Docker
      (Dueño y jefe de compras) e índice actualizado. Hecho (2026-12-04): `verify`, `ng test`, demo en
      `sembrar_demo.py --historia`, migración aplicada en Docker y prueba de que el calendario cuadra con el estado de
      cuenta. Falta: correr la demo en una base limpia y la revisión en pantalla con el Dueño y el jefe de compras

> Detalle de lo que falta y dónde quedó cada pieza: sección "Pendiente para quien siga" de `spec.md`.
