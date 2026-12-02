# Plan de la reunión 3 (2026-12-01)

Fuente: documento "Reunión 3" (20 puntos; el 21 venía vacío). Cada punto quedó en una spec nueva, numeradas de la 043 a
la 052. La 042 se deja para la spec de unidades según el material, que está en la rama `fix/grupos-cancelar-eliminar`
sin unir (allí se llamaba 038 con la decisión D22; al unirla hay que renumerarla a 042, su migración a la siguiente
libre y su decisión a una D nueva, porque develop ya usó 038, D22 y V60).

## Puntos → specs

| # | Punto de la reunión | Spec | Estado en el código hoy |
|---|---|---|---|
| 1 | Agregar buscador en productos | 043 | La lista no tiene buscador (el backend ya acepta `texto`) |
| 2 | En permisos, poner todos de una según la categoría | 047 | Permisos agrupados por módulo, sin "marcar todos" |
| 3 | Al crear un producto, ventana emergente | 043 | El formulario está en un panel arriba de la lista |
| 4 | Código opcional al crear el producto | 043 | El código es obligatorio |
| 5 | Crear categorías sin crear el producto | 044 | Solo "Nueva" al vuelo desde el producto |
| 6 | Apartado de solo categorías | 044 | No existe la pantalla (el backend sí) |
| 7 | Quitar la fecha del costo al crear el producto | 043 | El alta la pide (opcional) |
| 8 | Ajustar cuántas unidades trae la caja | 045 | "Caja x 24" es una unidad común fija |
| 9 | Calcular el valor por unidad de la caja | 045 | No se calcula |
| 10 | Cerrar cualquier turno y operar cajas abiertas, con permiso | 048 | Solo se cierra el turno propio |
| 11 | Historial de anulados en reportes con filtros | 049 | Solo conteos; Ventas filtra "Anuladas" sin motivo ni totales |
| 12 | Léxico de indicadores, balances y títulos | 052 | Títulos coloquiales ("Lo que más sale", "En qué se va la plata") |
| 13 | Paginación en productos (20 por página) | 043 | Trae hasta 100 de una vez, sin páginas |
| 14 | No sirve editar productos | 043 | Confirmado en prueba: no guarda; posible causa: el formulario inválido sale sin aviso |
| 15 | Poder eliminar productos | 046 | Solo desactivar |
| 16 | Al eliminar un producto no se borre de las ventas | 046 | Borrado lógico (D28) |
| 17 | Permitir eliminar proveedor | 046 | No existe |
| 18 | El Dueño aprueba su propia solicitud | 050 | Siempre se rechaza (segregación, D25) |
| 19 | Revisar el flujo de las cotizaciones | 051 | Revisión documentada en la spec |
| 20 | Avisos al proveedor al hacer o cancelar una solicitud | 051 | Solo se avisa al invitar |

## Decisiones nuevas (en el README de specs)
Tomadas el 2026-12-01: D29 cerrar cualquier turno con permiso · D30 el Dueño aprueba su propia solicitud · D32 léxico
de indicadores, balances y títulos. Recomendadas (por aprobar): D26 código automático · D27 presentaciones por producto ·
D28 borrado lógico · D31 avisos al proveedor.

## Orden sugerido
1. 043 y 044 (productos y categorías: lo más usado y el arreglo de "Editar").
2. 047 y 050 (cambios pequeños).
3. 046 (eliminar), 049 (anulados), 048 (cerrar cualquier turno).
4. Unir la spec de unidades (042) y luego 045 (presentaciones).
5. 051 (cotizaciones y avisos) y 052 (léxico de indicadores).
