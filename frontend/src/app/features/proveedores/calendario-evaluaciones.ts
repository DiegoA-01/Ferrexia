import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { EvaluacionPendiente } from '../../core/api/modelos';
import { FechaPipe } from '../../core/formato/formato';
import { CalificacionProveedorService } from '../../core/servicios/calificacion-proveedor.service';
import { Avisos } from '../../core/ui/avisos';
import { NOMBRE_CUADRANTE, NOMBRE_PERCEPCION } from '../../core/ui/calificacion';

/**
 * Calendario de evaluaciones (spec 059): cada proveedor con el cuadrante de lo que se le compra, cada cuánto se revisa y
 * cuándo toca. Los pendientes salen primero. Las fechas y el cuadrante los calcula el servidor; las revisiones se
 * registran en la pestaña "Calificación" de la ficha del proveedor.
 */
@Component({
  selector: 'sc-calendario-evaluaciones',
  imports: [RouterLink, FechaPipe],
  templateUrl: './calendario-evaluaciones.html',
})
export class CalendarioEvaluaciones implements OnInit {
  private readonly servicio = inject(CalificacionProveedorService);
  private readonly avisos = inject(Avisos);

  protected readonly filas = signal<EvaluacionPendiente[] | null>(null);
  protected readonly cuadrantes = NOMBRE_CUADRANTE;
  protected readonly percepciones = NOMBRE_PERCEPCION;

  ngOnInit(): void {
    this.servicio.calendario().subscribe({
      next: l => this.filas.set(l),
      error: e => {
        this.filas.set([]);
        this.avisos.error(e);
      },
    });
  }
}
