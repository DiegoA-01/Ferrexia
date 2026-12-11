# 055 - Correo y WhatsApp reales

**Estado:** Por aprobar (falta D34) · **Rama:** `feature/reunion-4` · **Depende de:** 051 (avisos al proveedor),
notificaciones por evento · **Responsable:** por asignar · **Punto de la reunión 4:** 1 · **Migración:** V79 o la siguiente libre al empezar (D50; la V78 es de la 059 y la V69 no sirve)
· **Decisión:** D34 (abierta)

## Objetivo
Que los avisos salgan de verdad. Hoy el único enviador es `LogEmailClient`: escribe `[EMAIL simulado]` en el log y no
manda nada. WhatsApp no existe: si el proveedor no tiene correo, compras copia el enlace a mano.

## Comportamiento
1. **Correo real:** todo lo que hoy pasa por `EmailClient` (invitación a cotizar, cancelación, adjudicación, órdenes y su
   PDF, informes, notificaciones por correo de los usuarios, recuperación de clave) sale por el servicio elegido en D34.
   Sin credenciales configuradas sigue el modo simulado (desarrollo y pruebas).
2. **WhatsApp:** los avisos al proveedor que hoy dicen "copie el enlace para WhatsApp" se envían por la API de WhatsApp
   al teléfono del proveedor, con plantillas aprobadas por Meta (invitación a cotizar, cancelación, adjudicación, orden
   emitida). Si el proveedor no tiene teléfono o la empresa no tiene WhatsApp configurado, queda como hoy (copiar a mano).
3. Cada envío queda en el registro de avisos de la RFQ con su medio (`EMAIL`, `WHATSAPP`, `SIN_CORREO`…) y si falló.
4. Un envío fallido no deshace la operación del negocio (igual que hoy): se registra y se puede reintentar.
5. La empresa elige en Configuración → Avisos y correos qué eventos salen por correo y cuáles por WhatsApp.
6. Las credenciales van en variables de entorno (`.env`), nunca en el código ni en la base.

## Decisión abierta D34: ¿con qué servicio?
- **Correo** — recomendado: SMTP estándar (Spring Mail), que sirve con Gmail/Google Workspace, Brevo, SendGrid,
  Amazon SES o el servidor de la empresa, sin atarse a uno. Alternativa: API HTTP de un proveedor (Brevo/SendGrid).
- **WhatsApp** — recomendado: WhatsApp Cloud API de Meta (oficial, gratis las primeras conversaciones de servicio,
  exige número verificado y plantillas aprobadas). Alternativa: Twilio (más simple de empezar, cobra por mensaje).
- Hace falta: cuenta y credenciales de prueba del servicio elegido, y un número de WhatsApp de prueba.

## Criterios de aceptación
- [ ] D34 tomada y credenciales de prueba disponibles.
- [ ] Con credenciales, la invitación a cotizar llega al correo real del proveedor; sin ellas, sigue simulada.
- [ ] Con WhatsApp configurado, la invitación llega al WhatsApp del proveedor con su enlace.
- [ ] El registro de avisos muestra el medio y los fallos.
- [ ] Un fallo del servicio no rompe la operación.
- [ ] Revisado en Docker con un correo y un WhatsApp reales de prueba.
