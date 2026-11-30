# 038 - Crear solicitud desde un pedido interno

**Estado:** Hecha (2026-11-30; falta revisión en Docker) · **Rama:** `feature/pedido-crear-solicitud` ·
**Depende de:** pedidos internos (V28), 022, V59 · **Responsable:** Persona 1 · **Migración:** V60

## Objetivo
Hoy un pedido interno ("Necesito un producto") es solo un aviso: compras lo toma o lo marca atendido, pero la compra se
hace aparte y a mano. Esta spec une los dos: desde el pedido, compras crea la solicitud de compra con un botón, el pedido
queda ligado a esa solicitud y se cierra solo cuando llega la mercancía.

## Decisiones (D22, 2026-11-30)
- **Solicitante:** la solicitud queda a nombre de **quien pulsa** el botón (compras o el Dueño), con su centro de costo
  y su flujo de aprobación de siempre. Para pulsarlo basta con `PEDIDO_INTERNO_GESTIONAR` (no hace falta
  `SOLICITUD_GESTIONAR`). El motivo dice quién pidió el producto y el consecutivo del pedido.
- **Pedido sin producto del catálogo** (solo descripción libre): se abre el formulario con la cantidad y la descripción
  como referencia y compras elige el producto del catálogo antes de guardar.
- **Forma:** formulario de solicitud **prellenado** (producto, cantidad, motivo); compras revisa fecha requerida, unidad y
  proveedores y guarda el borrador. Se envía a aprobación como cualquier solicitud.
- **Cierre automático:** el pedido queda "En gestión" mientras avanza la compra y pasa a **Atendido al registrar la
  recepción total** de la orden que salió de esa solicitud; a quien pidió le llega el aviso. Si la solicitud se
  **rechaza o cancela**, el pedido vuelve a **Pendiente** (sin solicitud ligada) con la razón y un aviso.

- **Permisos de solicitudes (2026-11-30, al programar):** quien crea el borrador debe poder editarlo, enviarlo y
  cancelarlo. Migración V61: `SOLICITUD_GESTIONAR` para Dueño, Administrador, Admin. compras y Comprador;
  `SOLICITUD_CANCELAR` para Dueño, Administrador y Comprador. También pueden hacer solicitudes normales.

## Comportamiento
- En la tabla de Pedidos internos, un pedido Pendiente o En gestión **sin solicitud ligada** muestra el botón
  **"Crear solicitud"** a quien tiene `PEDIDO_INTERNO_GESTIONAR` (y no está en solo lectura).
- El botón abre "Nueva solicitud" en modo "desde el pedido PED-…": producto y cantidad del pedido (si trae producto),
  motivo `Pedido interno PED-000002 de Diego Pineda: <nota>`, fecha requerida vacía para que compras la ponga. Si el pedido
  no trae producto, se muestra su descripción como referencia y compras elige el producto.
- Al guardar se crea la solicitud en **Borrador** a nombre de quien la crea, el pedido queda **ligado** a ella y pasa a
  **En gestión** (si estaba Pendiente). A quien pidió le llega "compras creó la solicitud SOL-… para tu pedido".
- En la tabla, el pedido ligado muestra el consecutivo de la solicitud (enlace a la solicitud) en "Respuesta de compras".
- Un pedido solo se liga a **una** solicitud. Tomar, Atendido y Descartar a mano siguen funcionando igual.
- Al registrar la **recepción total** de una orden cuya solicitud tiene pedidos ligados En gestión: esos pedidos pasan a
  **Atendido** con la respuesta `Llegó con la recepción de la orden OC-…`, atendidos por quien recibe; aviso a quien pidió.
  La recepción parcial no cierra el pedido.
- Si la solicitud ligada se **rechaza** o se **cancela**: el pedido vuelve a **Pendiente**, se desliga y su respuesta dice
  `La solicitud SOL-… fue rechazada/cancelada: <motivo>`; aviso a quien pidió. Si la solicitud se **devuelve** para
  corregir, el pedido sigue En gestión.
- Si quien pulsa no tiene centro de costo activo, el error es el mismo de siempre al crear una solicitud.
- Todo queda en auditoría (crear solicitud desde pedido, cierre automático, vuelta a pendiente).

## Criterios de aceptación
- [x] El botón "Crear solicitud" sale solo con `PEDIDO_INTERNO_GESTIONAR`, en pedidos abiertos sin solicitud ligada.
- [x] La solicitud se crea en Borrador a nombre de quien pulsa, con el producto y la cantidad del pedido (o el producto
  elegido si el pedido era descripción libre), y el pedido queda ligado y En gestión.
- [x] El Dueño y compras pueden crearla sin `SOLICITUD_GESTIONAR`; quien no tiene `PEDIDO_INTERNO_GESTIONAR` recibe 403.
- [x] Recepción total de la orden ⇒ pedidos ligados pasan a Atendido con aviso; recepción parcial no los cierra.
- [x] Solicitud rechazada o cancelada ⇒ pedido vuelve a Pendiente, desligado, con aviso.
- [x] Compras y el Dueño editan, envían y cancelan la solicitud que crearon (V61); nadie aprueba su propia solicitud.
- [x] Prueba de fuga: un pedido de la empresa A no se liga a una solicitud de B ni se crea solicitud desde un pedido de B
  (404).

## Fuera de alcance
- Juntar varios pedidos del mismo producto en una sola solicitud.
- Traer el producto de otra sede o empresa desde el pedido (sigue por Traslados).
- Prioridad o sede en la solicitud (la solicitud no las tiene hoy).
