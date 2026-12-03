# Plan 054

Rama `feature/reunion-4` (compartida con 053 y 055).

## Lo que hay hoy
- `TurnstileVerificador`: sin `app.turnstile.secret` y con `obligatorio=true` lanza `ANTIBOT_NO_CONFIGURADO`.
- `application-prod.yaml`: `obligatorio: ${TURNSTILE_OBLIGATORIO:true}`; `docker-compose.yml` pasa
  `TURNSTILE_SECRET` y `TURNSTILE_SITE_KEY` desde el `.env`.
- `cotizar-enlace.ts` carga el widget desde `challenges.cloudflare.com` con la clave del sitio que manda el backend
  (`turnstileClaveSitio`); sin clave no muestra el widget.
- `.env.example` ya trae las claves de prueba en un comentario; el `.env` local no las tiene.

## Pasos
1. Agregar las claves de prueba al `.env` local (no se sube a git) y reiniciar solo la API del stack `ferrexia`.
2. `sembrar_demo.py`: si faltan `TURNSTILE_SITE_KEY` o `TURNSTILE_SECRET` en el `.env`, se detiene con el texto que hay
   que agregar.
3. `DOCKER.md`: sección "Anti-bot del enlace del proveedor".
4. Revisar la invitación de la RFQ-000001 (invitados, categorías, estado, proveedor específico de la SOL-000002).
5. Prueba de punta a punta en Chrome: el proveedor envía, el enlace se cierra, la cotización aparece del lado del Dueño.

## Lo que se hizo (2026-12-02)
- `.env` local con las claves de prueba y API reiniciada: el aviso "TURNSTILE_SECRET no definido" ya no sale al arrancar
  y el formulario del enlace muestra el cuadro de Cloudflare ("¡Operación exitosa!").
- `sembrar_demo.py` se detiene si faltan las claves y dice qué agregar; `DOCKER.md` explica las claves de prueba y las
  reales.
- **Prueba de punta a punta:** Electro Sur envió su cotización de la RFQ-000001 desde su enlace; al volver a abrirlo dice
  "Este enlace ya no está disponible"; del lado del Dueño la RFQ muestra "1 cotizaciones recibidas" y "Ya cotizó".

## Hallazgo de T4: por qué diego zunga no quedó invitado
- La SOL-000002 se hizo para proveedores específicos con **diego zunga**.
- diego zunga está **Habilitado** pero **sin categorías** y **sin correo** (solo teléfono 3022686702).
- `RfqService.validarInvitados` exige que cada invitado cotice alguna categoría de la RFQ (`PROVEEDOR_SIN_CATEGORIA`),
  así que no pudo entrar; la RFQ quedó con los sugeridos de la categoría: solo Electro Sur.
- La invitación a Electro Sur aparece dos veces en el registro (22:45 y 22:47): el enlace se regeneró y se volvió a
  registrar; el enlace vigente es uno solo.
- **El hueco:** la solicitud deja elegir un proveedor que después la RFQ no puede invitar. Opciones: que la solicitud
  solo ofrezca proveedores que cotizan la categoría de sus productos (o avise), o que la RFQ diga claramente por qué
  quitó al elegido. Pendiente de decidir (T6).
- Aunque tuviera la categoría, sin correo su invitación solo saldría copiando el enlace a WhatsApp: eso lo resuelve 055.

