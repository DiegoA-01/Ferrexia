# Plan 055

Rama `feature/reunion-4` (compartida con 053 y 054). Se construye después de tomar D34.

## Lo que hay hoy
- `notificacion/email/EmailClient` (interfaz) con `enviar` y `enviarConAdjunto`; única implementación `LogEmailClient`
  (simulado). No hay `spring-boot-starter-mail` en el `pom.xml`.
- `AvisoProveedorService` (051) envía al correo de contacto del proveedor después del commit y registra en
  `aviso_proveedor` con `medio` ENUM(`EMAIL`, `SIN_CORREO`, `CORREO_DESACTIVADO`).
- `CanalNotificacion` = `EMAIL`, `INTERNA`; `config_notificacion` (evento + canal, activo).
- `Proveedor.telefono` existe (texto libre, sin formato de WhatsApp).

## Pasos (si D34 queda como se recomienda)
1. **Correo SMTP:** `spring-boot-starter-mail`; `SmtpEmailClient` activo si hay `MAIL_HOST` (si no, `LogEmailClient`);
   variables `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` en `.env.example`,
   `docker-compose.yml` y `DOCKER.md`. El backend en Docker ya sale a internet solo para lo que lo necesite.
2. **WhatsApp:** interfaz `WhatsappClient` con `LogWhatsappClient` (simulado) y `CloudApiWhatsappClient` (Meta), activo
   si hay `WHATSAPP_TOKEN` y `WHATSAPP_PHONE_ID`. Plantillas con parámetros (proveedor, consecutivo, fecha, enlace).
3. **V79 o la siguiente libre (D50; la V78 es de la 059 y la V69 no sirve):** `aviso_proveedor.medio` suma `WHATSAPP` y una columna de error; `config_notificacion.canal` suma `WHATSAPP`.
4. Teléfono del proveedor en formato internacional (+57…) al guardarlo; validación en el formulario.
5. `AvisoProveedorService.avisar` envía por los canales activos del evento y registra cada uno.
6. Configuración → Avisos y correos muestra la columna WhatsApp.
7. Pruebas: cliente simulado vs real según variables, registro de medio y fallo, fallo sin romper la operación, fuga
   entre empresas.
8. Revisión en Docker con credenciales de prueba.
