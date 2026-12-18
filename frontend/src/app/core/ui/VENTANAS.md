# Ventanas flotantes: estilo "opción A"

Todas las ventanas usan `<sc-ventana-vidrio>` (`ventana-vidrio.ts`). Piloto de referencia: el detalle de la solicitud en
`features/solicitudes/aprobaciones.html`. Las clases viven en `src/styles.scss` (sección "ventanas flotantes").

## Anatomía (de arriba a abajo)

1. Encabezado con línea divisoria: título (19 px, peso 600) + chip de estado, subtítulo gris, cifra clave a la derecha y X.
2. Franja de datos clave (gris suave, de borde a borde).
3. Cuerpo en secciones (`.seccion-vidrio`), separación uniforme.
4. Pie fijo: peligro a la izquierda, "Cerrar" y acción principal a la derecha.

## Slots de `sc-ventana-vidrio` (todos opcionales; vacíos no ocupan espacio)

| Slot | Uso |
|---|---|
| `[etiqueta]` | chip de estado junto al título (`<sc-estado etiqueta ...>`) |
| `[subtitulo]` | texto pequeño gris: `<span subtitulo>Creada el 01 dic por ana</span>` |
| `[cifra]` | `<div cifra><span>Monto estimado</span><strong>{{ x \| pesos }}</strong></div>` |
| `[acciones]` | botones junto a la X |
| `[franja]` | `<div franja class="franja-datos">…</div>` |
| `[pie]` | botones del pie (`<button pie …>`) |

En celular (<= 600 px) la cifra baja debajo del título y la franja pasa a 2 columnas.

## Clases globales

- `.franja-datos` con hijos `.dato`: `<div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event</span><span class="etq">Fecha</span><strong>valor</strong></div>`
- `.seccion-vidrio`: `<section class="seccion-vidrio"><h3>Título</h3>…</section>`
- `.nota-vidrio`: texto largo (justificación, notas) en cajita gris.
- `.tabla-vidrio`: junto a `.tabla-contenedor` para tablas con borde fino y radio; total en `<tfoot>`. El subtotal por línea
  solo se muestra si la API lo trae (la UI no calcula dinero).
- `.linea-tiempo`: `<ol>` con `<li><strong>Paso</strong><span class="texto-chico texto-2">fecha</span></li>`; `li.pendiente`
  pinta el punto punteado gris del paso que falta.
- `.rejilla-form`: formulario en 2 columnas (1 en celular); `.ancho` en un hijo lo estira a las dos.

## Pie

`.peligro` (acción destructiva) queda a la izquierda sola (`margin-right: auto`); después "Cerrar" (secundario) y la acción
principal (`.boton.primario`) a la derecha. En formularios: "Cancelar" (secundario) + "Guardar"/"Registrar" (primario).
Un segundo botón rojo en el pie no debe llevar `.peligro` (usa otra clase, p. ej. `.rechazar` con texto rojo).
Si el pie lleva varias acciones a la izquierda (p. ej. "Editar datos" en una pestaña), el último botón de ese grupo lleva
`.izquierda` (o `.peligro`): empuja lo demás a la derecha, donde queda "Cerrar".

## Ejemplo de detalle

```html
<sc-ventana-vidrio [abierta]="true" titulo="SOL-000003" (cerrar)="cerrar()">
  <sc-estado etiqueta [valor]="x.estado" />
  <span subtitulo>Creada el {{ x.creadoEn | fecha: 'hora' }} por {{ quien }}</span>
  <div cifra><span>Monto estimado</span><strong>{{ x.monto | pesos }}</strong></div>
  <div franja class="franja-datos">
    <div class="dato"><span class="material-symbols-outlined" aria-hidden="true">event</span><span class="etq">Fecha requerida</span><strong>{{ x.fecha | fecha }}</strong></div>
  </div>
  <section class="seccion-vidrio"><h3>Justificación</h3><p class="nota-vidrio">{{ x.motivo }}</p></section>
  <section class="seccion-vidrio"><h3>Recorrido</h3>
    <ol class="linea-tiempo"><li><strong>Creada</strong></li><li class="pendiente"><strong>Esperando aprobación</strong></li></ol></section>
  <button pie type="button" class="boton peligro" (click)="cancelar()">Cancelar</button>
  <button pie type="button" class="boton" (click)="cerrar()">Cerrar</button>
  <button pie type="button" class="boton primario" (click)="aprobar()">Aprobar</button>
</sc-ventana-vidrio>
```

## Ejemplo de formulario

```html
<sc-ventana-vidrio [abierta]="abierta()" titulo="Registrar pago" [bloquearCierre]="enviando()" (cerrar)="cerrar()">
  <span subtitulo>Anota el pago recibido; no se procesa ninguna tarjeta.</span>
  @if (error()) { <div class="aviso rojo">{{ error() }}</div> }
  <section class="seccion-vidrio">
    <h3>Datos del pago</h3>
    <div class="rejilla-form">
      <div class="campo"><label for="monto">Monto</label><input id="monto" class="entrada" /></div>
      <div class="campo"><label for="fecha">Fecha</label><input id="fecha" class="entrada" type="date" /></div>
      <div class="campo ancho"><label for="nota">Nota</label><textarea id="nota" class="entrada"></textarea></div>
    </div>
  </section>
  <button pie type="button" class="boton" (click)="cerrar()">Cancelar</button>
  <button pie type="button" class="boton primario" [disabled]="enviando()" (click)="guardar()">Registrar</button>
</sc-ventana-vidrio>
```

Con más de ~5 campos, agrúpalos en varias `.seccion-vidrio` con título. Los avisos de error van arriba del formulario.
