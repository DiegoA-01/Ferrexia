import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { EstadoPlanMejora, Pagina, PlanMejora, ProcesoPeriodo } from '../../core/api/modelos';
import { FechaPipe } from '../../core/formato/formato';
import { CalificacionProveedorService } from '../../core/servicios/calificacion-proveedor.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { NOMBRE_ESTADO_PLAN } from '../../core/ui/calificacion';

/**
 * Planes de mejora (spec 059): bandeja de la empresa con los planes que abrió el proceso mensual o una persona. Quien
 * tiene PLAN_MEJORA_GESTIONAR puede procesar el mes anterior (para la demostración o si el proceso diario no corrió);
 * los planes se trabajan en la ficha de cada proveedor. El puntaje de cada mes lo calcula el servidor.
 */
@Component({
  selector: 'sc-planes-mejora',
  imports: [RouterLink, FechaPipe],
  templateUrl: './planes-mejora.html',
})
export class PlanesMejora implements OnInit {
  private readonly servicio = inject(CalificacionProveedorService);
  private readonly avisos = inject(Avisos);
  private readonly sesion = inject(SesionService);

  protected readonly estados: { valor: EstadoPlanMejora | null; texto: string }[] = [
    { valor: null, texto: 'Todos' }, { valor: 'ABIERTO', texto: 'Abiertos' }, { valor: 'EN_CURSO', texto: 'En curso' },
    { valor: 'CUMPLIDO', texto: 'Cumplidos' }, { valor: 'INCUMPLIDO', texto: 'Incumplidos' },
  ];
  protected readonly nombres = NOMBRE_ESTADO_PLAN;
  protected readonly estado = signal<EstadoPlanMejora | null>(null);
  protected readonly pagina = signal(0);
  protected readonly planes = signal<Pagina<PlanMejora> | null>(null);
  protected readonly resultado = signal<ProcesoPeriodo | null>(null);
  protected readonly trabajando = signal(false);

  protected readonly puedeProcesar = computed(() => this.sesion.tienePermiso('PLAN_MEJORA_GESTIONAR') && !this.sesion.soloLectura());

  ngOnInit(): void {
    this.cargar(0);
  }

  /** @param e estado del filtro ({@code null} = todos) */
  protected filtrar(e: EstadoPlanMejora | null): void {
    this.estado.set(e);
    this.cargar(0);
  }

  /** @param pagina página a pedir, desde 0 */
  protected cargar(pagina: number): void {
    this.pagina.set(pagina);
    this.planes.set(null);
    this.servicio.planes(this.estado(), pagina).subscribe({
      next: p => this.planes.set(p),
      error: e => {
        this.planes.set({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
        this.avisos.error(e);
      },
    });
  }

  /** Procesa el mes anterior de la empresa (nunca el mes en curso) y muestra lo que hizo el servidor. */
  protected procesar(): void {
    this.trabajando.set(true);
    this.servicio.procesarMesAnterior().subscribe({
      next: r => {
        this.trabajando.set(false);
        this.resultado.set(r);
        this.avisos.ok('Mes anterior procesado.');
        this.cargar(0);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }
}
