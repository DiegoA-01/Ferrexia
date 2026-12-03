# 054 - Anti-bot del enlace del proveedor en Docker

**Estado:** Hecha (2026-12-02, probada en Docker; falta decidir T6) · **Rama:** `feature/reunion-4` · **Depende de:** 031, 051
· **Responsable:** por asignar · **Origen:** revisión en Docker del 2026-12-02 · **Migración:** ninguna

## Objetivo
Que el proveedor pueda enviar su cotización desde el enlace `/cotizar/…` en el ambiente de Docker. Hoy sale "La
verificación anti-bot no está configurada; avise a la empresa": Docker corre con el perfil `prod`, ahí Cloudflare
Turnstile es obligatorio (`TURNSTILE_OBLIGATORIO=true`) y el `.env` no trae `TURNSTILE_SITE_KEY` ni `TURNSTILE_SECRET`.

## Comportamiento
1. Para pruebas se usan las claves de prueba de Cloudflare, que siempre pasan (`1x00000000000000000000AA` y
   `1x0000000000000000000000000000000AA`). En producción van las reales de dash.cloudflare.com → Turnstile.
2. `scripts/sembrar_demo.py` revisa el `.env` antes de sembrar: si faltan las claves de Turnstile, avisa con el texto
   exacto que hay que agregar y no siembra hasta que estén (no escribe el `.env` por su cuenta).
3. `DOCKER.md` explica las dos claves, que las de prueba son solo para pruebas y cómo reiniciar la API.
4. Se revisa por qué un proveedor elegido en la solicitud (diego zunga en la SOL-000002) sí o no quedó invitado en la
   RFQ; si es un error, se corrige aquí o se vuelve spec.

## Criterios de aceptación
- [x] Con las claves de prueba, el proveedor envía la cotización desde su enlace, el enlace se cierra y la cotización
      aparece en la RFQ.
- [x] La demo no siembra sin las claves y dice qué agregar.
- [x] `DOCKER.md` y `.env.example` explican las claves.
- [x] Queda explicado quién se invitó a la RFQ-000001 y por qué.
