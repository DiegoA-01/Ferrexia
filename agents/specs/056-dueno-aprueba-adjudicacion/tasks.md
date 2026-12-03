# Tasks 056

- [x] T1: Tomar D35 (recomendada: b, un clic desde la bandeja o el análisis) y D36 (recomendada: sí, pago, orden por
      contrato y factura); anotar en D25 las nuevas excepciones del Dueño; corregir spec y plan si la elección cambia
- [x] T1b: Aprobar la spec (persona)
- [x] T2: `AdjudicacionService.decidir` con la autoaprobación del Dueño (observación obligatoria, sin pasar por
      `autorizar`, auditoría `autoaprobacion` / `autodecision`) y Javadoc; pruebas P1 a P5b en `AdjudicacionServiceTest`
- [x] T3: Bandeja: `AdjudicacionRepository.pendientesPara` con `esDueno` y `AdjudicacionService.pendientes`; prueba
      P5c y prueba de fuga P6 en `AislamientoEmpresasTest`
- [x] T4 (D36): excepción del Dueño en `PagoService.registrar`, `OrdenDirectaService.emitir` y `FacturaService.aprobar`
      con su marca en la auditoría y Javadoc; pruebas en `PagoServiceTest`, `OrdenDirectaServiceTest` y
      `FacturaServiceTest` (el Dueño pasa; los demás siguen con 403)
- [x] T5: Front, bandeja de adjudicaciones: aviso de autoaprobación, observación obligatoria y botones para el Dueño;
      pruebas en `adjudicaciones.spec.ts`
- [x] T6 (D35 = b): Front, atajo "Aprobarla yo" en la tarjeta Adjudicación del análisis y paso directo a "Emitir la
      orden"; pruebas
- [ ] T7: `./mvnw verify`, `npm test`; revisión en Docker con el usuario 14 (aprobar la adjudicación 1, emitir la orden,
      registrar un anticipo, ver la auditoría) y con un usuario sin `ADMIN_SISTEMA` (sigue el 403); marcar los criterios
      de aceptación y actualizar el índice
