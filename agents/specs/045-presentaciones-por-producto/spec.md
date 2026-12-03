# 045 - Presentaciones por producto (cajas) y precio por unidad

**Estado:** En construcción (2026-12-02): hecha la parte de producto y venta; falta comprar y recibir por presentación · **Rama:** `feature/presentaciones` · **Depende de:** 001, 029, 042
(no hizo falta: las presentaciones no dependen de las unidades comunes) · **Responsable:** por asignar · **Puntos de la reunión 3:** 8, 9
· **Migración:** V67 (la V66 es de la spec 051) · **Decisión:** D27 (tomada)

## Objetivo
Que cada producto diga cuántas unidades trae su caja (o bolsa, paquete, rollo) y que el sistema calcule solo el valor por
unidad.

## Problema de hoy
Las unidades son comunes a todas las empresas y fijas: "Caja x 24" siempre son 24. Una caja de tornillos de 50 o un
paquete de 10 no se pueden representar sin crear unidades nuevas para todos.

## Comportamiento
1. **Presentaciones del producto (punto 8):** en el producto, sección "Presentaciones": nombre (Caja, Bolsa, Paquete,
   Rollo…), cuántas unidades del producto trae y código de barras propio opcional. Ejemplo: Tornillo 1" → Caja de 50.
2. **Valor por unidad (punto 9):** al fijar el precio o el costo de una presentación, el sistema muestra el valor por
   unidad (precio de la caja ÷ unidades que trae) y, al revés, sugiere el precio de la caja desde el de la unidad.
3. **Uso:** comprar y recibir por presentación (la orden convierte a unidades del producto); vender por presentación en
   el punto de venta (la línea elige "Caja de 50" y descuenta 50 unidades); el stock siempre en la unidad del producto.
4. Las unidades comunes (UND, KG, M…) siguen como están.

## Criterios de aceptación
- [x] Un producto tiene una o varias presentaciones con su cantidad propia.
- [x] El precio de una caja muestra el valor por unidad calculado por el servidor.
- [ ] Vender o recibir una caja mueve el stock en unidades del producto (vender: hecho y probado en MySQL real; recibir: pendiente).

## Fuera de alcance
- Presentaciones dentro de presentaciones (caja de 10 paquetes de 50).
