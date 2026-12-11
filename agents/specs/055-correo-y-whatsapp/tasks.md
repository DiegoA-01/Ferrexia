# Tasks 055

- [ ] T1: Tomar D34 (servicio de correo y de WhatsApp) y conseguir credenciales de prueba
- [ ] T2: Correo SMTP real con `SmtpEmailClient`; simulado si no hay credenciales; variables en `.env.example`,
      `docker-compose.yml` y `DOCKER.md`; pruebas
- [ ] T3: V79 o la siguiente libre (reservarla en el índice; la V78 es de la 059): medio `WHATSAPP` y error en `aviso_proveedor`; canal `WHATSAPP` en `config_notificacion`
- [ ] T4: `WhatsappClient` (simulado y Cloud API) con plantillas; pruebas
- [ ] T5: Teléfono del proveedor en formato internacional y validado
- [ ] T6: `AvisoProveedorService` envía por los canales activos y registra medio y fallo; pruebas
- [ ] T7: Columna WhatsApp en Configuración → Avisos y correos; pruebas
- [ ] T8: `./mvnw verify`, `ng test`, revisión en Docker con correo y WhatsApp reales e índice actualizado
