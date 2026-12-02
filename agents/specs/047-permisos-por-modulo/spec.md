# 047 - Permisos: marcar todos los de un módulo de una vez

**Estado:** Aprobada (2026-12-02) · **Rama:** `feature/permisos-por-modulo` · **Depende de:** 022
· **Responsable:** DiegoA-01 · **Puntos de la reunión 3:** 2 · **Migración:** no

## Objetivo
Dar o quitar todos los permisos de una categoría (módulo) con un solo clic, en roles y en permisos por persona.

## Comportamiento
1. En la ventana de permisos de un usuario y en el formulario de roles propios, cada grupo (Ventas, Caja, Compras,
   Inventario…) tiene un interruptor "Todos" que marca o quita todos los permisos de ese grupo.
2. El interruptor muestra el estado del grupo: todos, ninguno o algunos (estado intermedio).
3. Se guarda igual que hoy (un solo envío con la lista final) y queda en la auditoría.
4. Los permisos que el rol trae de base se siguen viendo como hoy (en permisos por persona, "Todos" ajusta sobre el rol).

## Criterios de aceptación
- [x] "Todos" en un grupo marca todos sus permisos; volver a pulsarlo los quita.
- [x] Un grupo con algunos marcados se ve en estado intermedio.
- [x] Funciona en roles propios y en permisos por persona.
