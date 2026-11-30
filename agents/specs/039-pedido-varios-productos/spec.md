# 039 - Pedido interno con varios productos y buscador de productos

**Estado:** Hecha (2026-11-30; falta revisión en Docker) · **Rama:** `feature/pedido-varios-productos` (sobre la 038) ·
**Depende de:** 038 · **Responsable:** Persona 1 · **Migración:** V62

## Objetivo
Que un pedido interno ("Necesito un producto") lleve **varios productos** con su cantidad, y que el producto se elija con
un **buscador** que se abre al hacer clic y sugiere mientras se escribe (por código o por las primeras palabras del
nombre), en vez de la lista del navegador.

## Decisiones (2026-11-30)
- **Atención del pedido completo:** el pedido sigue con un solo estado (Pendiente, En gestión, Atendido, Descartado) y
  "Crear solicitud" (038) arma **una** solicitud con todas las líneas. No hay estado ni solicitud por línea.
- **Buscador reutilizable:** un componente de lista desplegable propio, usado en Pedidos internos y en los dos buscadores
  de producto de Inventario › Movimientos (formulario y kardex).

## Comportamiento
- **Formulario "Necesito productos":** una tabla de líneas. Cada línea: producto del catálogo **o** descripción libre
  ("¿No está? Descríbelo") y cantidad (opcional). Botón **"Agregar producto"** suma una línea; cada línea se puede quitar
  (mínimo una). Máximo 20 líneas. Un mismo producto del catálogo no se repite en el pedido. Sede y "Para qué o para
  cuándo" siguen siendo del pedido.
- **Tabla de pedidos:** "Qué hace falta" muestra las líneas (las primeras 3 y "+N más" si hay más).
- **Crear solicitud (038):** el formulario de solicitud se prellena con todas las líneas que traen producto, con su
  cantidad; las líneas con solo descripción salen como referencia para que compras elija el producto. Sin cambios en el
  cierre por recepción ni en la vuelta a Pendiente.
- **Buscador de producto:**
  - Al hacer clic o enfocar se abre una lista; al escribir sugiere desde el primer carácter, primero los que **empiezan
    por** el texto en código o nombre y luego los que lo **contienen**.
  - Flechas arriba y abajo para moverse, Enter para elegir, Escape para cerrar; clic para elegir. Muestra código, nombre y
    unidad. Accesible (`role="combobox"`, `listbox`, `aria-activedescendant`).
  - Mismo comportamiento en Pedidos internos y en Movimientos (formulario y kardex).
- Los pedidos ya creados (un producto) quedan como un pedido de una línea, sin perder nada.

## Criterios de aceptación
- [x] Se crea un pedido con varias líneas (producto o descripción, cantidad); "Agregar producto" y quitar línea funcionan;
  máximo 20; sin productos repetidos.
- [x] Los pedidos existentes se ven igual que antes (una línea) tras la migración.
- [x] "Crear solicitud" prellena la solicitud con todas las líneas con producto y muestra las de descripción como
  referencia.
- [x] El buscador se abre al hacer clic, sugiere por código o primeras palabras, se maneja con teclado y está en Pedidos
  internos y en Movimientos (formulario y kardex).
- [x] Prueba de fuga: las líneas de un pedido de la empresa A no se ven ni se crean desde B (404); un producto de B no se
  puede poner en una línea de A.

## Fuera de alcance
- Estado o solicitud por línea; traer unas líneas de otra sede y comprar otras.
- Cambiar el buscador de otras pantallas (POS, Solicitudes, Catálogos): se puede hacer después con el mismo componente.
