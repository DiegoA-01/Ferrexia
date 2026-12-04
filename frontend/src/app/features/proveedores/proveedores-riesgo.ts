import { Component, OnInit, computed, inject, signal } from '@angular/core';

import { ProveedorRiesgo } from '../../core/api/modelos';
import { NumeroPipe } from '../../core/formato/formato';
import { SesionService } from '../../core/sesion/sesion.service';
import { ClasificacionService } from '../../core/servicios/clasificacion.service';
import { Avisos } from '../../core/ui/avisos';

/** Color del chip según el nivel de riesgo. */
export const COLOR_NIVEL: Record<string, string> = { ALTO: 'rojo', MEDIO: 'ambar', BAJO: 'verde' };

/**
 * Proveedores en riesgo (spec 058): probabilidad por su evaluación, impacto por el peso de sus productos de mayor gasto.
 * Solo se muestra y se consulta con el permiso KRALJIC_VER; sin él no pide nada y no da error. Los números los calcula el
 * backend.
 */
@Component({
  selector: 'sc-proveedores-riesgo',
  imports: [NumeroPipe],
  template: `
    @if (visible()) {
      <section class="tarjeta sin-relleno" aria-label="Proveedores en riesgo">
        <div class="encabezado"><div><h2>Proveedores en riesgo</h2>
          <p class="sub">Qué tan probable es que fallen y cuánto dolería. Se calcula con sus evaluaciones y el gasto de sus productos.</p></div></div>
        <div class="tabla-contenedor">
          <table class="tabla">
            <thead><tr><th>Proveedor</th><th class="num">Órdenes</th><th class="num">Evaluación</th><th class="num">Probabilidad</th>
              <th class="num">Impacto</th><th class="num">Riesgo</th><th>Nivel</th></tr></thead>
            <tbody>
              @for (p of filas(); track p.proveedorId) {
                <tr><td><strong>{{ p.razonSocial }}</strong></td><td class="num">{{ p.ordenes }}</td>
                  <td class="num">{{ p.promedioEvaluacion == null ? '—' : (p.promedioEvaluacion | numero) }}</td>
                  <td class="num">{{ p.probabilidad }}</td><td class="num">{{ p.impacto }}</td><td class="num">{{ p.riesgo }}</td>
                  <td><span class="chip" [class]="color[p.nivel] ?? ''">{{ p.nivel }}</span></td></tr>
              } @empty {
                <tr><td colspan="7" class="vacio">{{ cargado() ? 'Ningún proveedor activo tiene compras todavía.' : 'Cargando…' }}</td></tr>
              }
            </tbody>
          </table>
        </div>
      </section>
    }
  `,
})
export class ProveedoresRiesgo implements OnInit {
  private readonly servicio = inject(ClasificacionService);
  private readonly sesion = inject(SesionService);
  private readonly avisos = inject(Avisos);

  protected readonly filas = signal<ProveedorRiesgo[]>([]);
  protected readonly cargado = signal(false);
  protected readonly color = COLOR_NIVEL;
  protected readonly visible = computed(() => this.sesion.tienePermiso('KRALJIC_VER'));

  ngOnInit(): void {
    if (!this.visible()) {
      return;
    }
    this.servicio.proveedoresEnRiesgo().subscribe({
      next: f => { this.filas.set(f); this.cargado.set(true); },
      error: e => { this.cargado.set(true); this.avisos.error(e); },
    });
  }
}
