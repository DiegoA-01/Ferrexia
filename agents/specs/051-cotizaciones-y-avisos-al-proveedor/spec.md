# 051 - Flujo de cotizaciones revisado y avisos al proveedor

**Estado:** Hecha (2026-12-02; falta revisión en Docker) · **Rama:** `feature/cotizaciones-avisos` · **Depende de:** 031, 033
· **Responsable:** por asignar · **Puntos de la reunión 3:** 19, 20 · **Migración:** V66
· **Decisión:** D31 (tomada)

## Objetivo
Revisar de punta a punta el flujo de cotizaciones (solicitud → RFQ → cotizaciones → análisis → adjudicación → orden) y
definir qué aviso le llega al proveedor en cada momento.

## Comportamiento
1. **Revisión del flujo (punto 19):** documento `revision-flujo-cotizaciones.md` en esta spec con cada paso, quién lo
   hace, qué pantalla usa, qué ve el proveedor y los problemas encontrados; los arreglos pequeños se hacen aquí y los
   grandes se vuelven specs.
2. **Avisos al proveedor (punto 20, según D31).** La revisión encontró que, desde la spec 031 (proveedores sin cuenta),
   los avisos de cancelación, adjudicación y órdenes iban a usuarios del portal desactivados y **no le llegaban a nadie**.
   Ahora todos van al correo de contacto del proveedor por correo (y texto listo para copiar a WhatsApp) cuando:
   - se le invita a cotizar (ya existe con el enlace de un solo uso);
   - se cancela la RFQ o la solicitud de la que viene (nuevo): "La cotización X fue cancelada, ya no es necesario
     responder" y el enlace deja de servir;
   - se adjudica (nuevo): al ganador "Ganaste la cotización X" y a los demás "No fuiste seleccionado esta vez".
   - se le emite, actualiza o cancela la orden de compra (aviso corto automático); el PDF sigue saliendo con el botón
     "Enviar al proveedor" y también queda registrado.
3. Cada aviso queda registrado (a quién, cuándo, por qué medio) y se ve en el detalle de la RFQ.
4. Los avisos respetan la configuración de notificaciones de la empresa.

## Criterios de aceptación
- [x] Existe el documento del flujo revisado con sus hallazgos.
- [x] Al cancelar una RFQ abierta, cada invitado recibe el aviso y su enlace deja de servir.
- [x] Al adjudicar, ganador y no seleccionados reciben su aviso.
- [x] En la RFQ se ve qué se le avisó a cada proveedor.
