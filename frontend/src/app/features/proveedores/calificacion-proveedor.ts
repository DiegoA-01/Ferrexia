import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  EvaluacionPendiente, Pagina, PercepcionProveedor, PeriodoProveedor, PlanMejora, Proveedor, RevisionProveedor, Usuario,
} from '../../core/api/modelos';
import { FechaPipe, PuntajePipe } from '../../core/formato/formato';
import { CalificacionProveedorService } from '../../core/servicios/calificacion-proveedor.service';
import { UsuariosService } from '../../core/servicios/usuarios.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { NOMBRE_CUADRANTE, NOMBRE_ESTADO_PLAN, NOMBRE_PERCEPCION, mesDe } from '../../core/ui/calificacion';

/**
 * Pestaña "Calificación" de la ficha de un proveedor (spec 059): puntaje de cada mes, planes de mejora (abrir, editar,
 * comunicar, cerrar) y revisiones con la percepción. El puntaje, el mínimo y las fechas de revisión los calcula el
 * servidor; aquí solo se muestran y se envían las decisiones de la persona.
 */
@Component({
  selector: 'sc-calificacion-proveedor',
  imports: [FormsModule, FechaPipe, PuntajePipe],
  templateUrl: './calificacion-proveedor.html',
  styles: [`
    .bloque-plan { border: 1px solid var(--sc-borde); border-radius: 12px; padding: 12px; margin-bottom: 10px; display: flex; flex-direction: column; gap: 8px; p { margin: 0; } }
    .fila { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .campos { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
    .ancho { grid-column: 1 / -1; }
    .sub { display: block; font-size: 12px; color: var(--sc-texto-2); }
    @media (max-width: 640px) { .campos { grid-template-columns: 1fr; } }
  `],
})
export class CalificacionProveedor implements OnInit {
  private readonly servicio = inject(CalificacionProveedorService);
  private readonly usuariosServicio = inject(UsuariosService);
  private readonly avisos = inject(Avisos);
  private readonly sesion = inject(SesionService);

  /** Proveedor de la ficha. */
  readonly proveedor = input.required<Proveedor>();
  /** Avisa que algo cambió en el proveedor (por ejemplo, se quitó la observación). */
  readonly cambio = output<void>();

  protected readonly nombresCuadrante = NOMBRE_CUADRANTE;
  protected readonly nombresEstado = NOMBRE_ESTADO_PLAN;
  protected readonly nombresPercepcion = NOMBRE_PERCEPCION;
  protected readonly percepciones = Object.keys(NOMBRE_PERCEPCION) as PercepcionProveedor[];
  protected readonly mes = mesDe;

  protected readonly periodos = signal<PeriodoProveedor[] | null>(null);
  protected readonly planes = signal<Pagina<PlanMejora> | null>(null);
  protected readonly revisiones = signal<Pagina<RevisionProveedor> | null>(null);
  protected readonly fila = signal<EvaluacionPendiente | null>(null);
  protected readonly usuarios = signal<Usuario[]>([]);
  protected readonly trabajando = signal(false);

  // formularios
  protected readonly hallazgo = signal('');
  protected readonly editando = signal<number | null>(null);
  protected readonly accion = signal('');
  protected readonly fecha = signal('');
  protected readonly responsable = signal<number | null>(null);
  protected readonly comunicando = signal<PlanMejora | null>(null);
  protected readonly cerrando = signal<{ plan: PlanMejora; resultado: 'CUMPLIDO' | 'INCUMPLIDO' } | null>(null);
  protected readonly observacion = signal('');
  protected readonly nota = signal('');
  protected readonly percepcion = signal<PercepcionProveedor | null>(null);

  /** Spec 053: planes, revisiones y observación van por permiso. */
  protected readonly puedeGestionar = computed(() => this.sesion.tienePermiso('PLAN_MEJORA_GESTIONAR') && !this.sesion.soloLectura());
  /** La percepción solo aplica a estratégicos y cuellos de botella (el servidor lo vuelve a validar). */
  protected readonly admitePercepcion = computed(() => ['ESTRATEGICO', 'CUELLO_BOTELLA'].includes(this.fila()?.cuadrante ?? ''));
  protected readonly hoy = new Date().toISOString().slice(0, 10);

  ngOnInit(): void {
    const id = this.proveedor().id!;
    this.servicio.periodos(id).subscribe({ next: p => this.periodos.set(p), error: () => this.periodos.set([]) });
    this.cargarPlanes();
    this.cargarRevisiones();
    this.servicio.calendario().subscribe({ next: l => this.fila.set(l.find(f => f.proveedorId === id) ?? null), error: () => undefined });
    if (this.sesion.tienePermiso('USUARIO_VER')) {
      this.usuariosServicio.buscar({ activo: true }).subscribe({ next: u => this.usuarios.set(u.contenido ?? []), error: () => undefined });
    }
  }

  /** @param id usuario @returns su nombre, o el número si no se conoce */
  protected nombreUsuario(id: number | undefined): string {
    return id == null ? '—' : this.usuarios().find(u => u.id === id)?.nombreCompleto ?? `Usuario ${id}`;
  }

  /** Abre un plan de mejora a mano con el hallazgo escrito. */
  protected abrirPlan(): void {
    const h = this.hallazgo().trim();
    if (!h) {
      return;
    }
    this.ejecutar(this.servicio.abrirPlan(this.proveedor().id!, h), 'Plan de mejora abierto.', () => this.hallazgo.set(''));
  }

  /** @param p plan que se empieza a editar */
  protected editar(p: PlanMejora): void {
    this.editando.set(p.id!);
    this.accion.set(p.accion ?? '');
    this.fecha.set(p.fechaCompromiso ?? '');
    this.responsable.set(p.responsableUsuarioId ?? null);
  }

  /**
   * @param p plan editado; guarda acción, fecha y responsable. El servidor reemplaza todo: "Sin responsable" manda
   *          {@code null} y lo quita; solo si no se puede elegir (sin la lista de usuarios) se reenvía el actual
   */
  protected guardarPlan(p: PlanMejora): void {
    const puedeElegir = this.usuarios().length > 0;
    this.ejecutar(this.servicio.actualizarPlan(this.proveedor().id!, p.id!, {
      accion: this.accion().trim() || undefined, fechaCompromiso: this.fecha() || undefined,
      responsableUsuarioId: puedeElegir ? this.responsable() : p.responsableUsuarioId,
    }), 'Plan actualizado.', () => this.editando.set(null));
  }

  /** Envía el plan al proveedor (el servidor arma el mensaje con lo que hay que mejorar, la acción y la fecha). */
  protected comunicar(): void {
    const p = this.comunicando();
    if (!p) {
      return;
    }
    this.ejecutar(this.servicio.comunicar(this.proveedor().id!, p.id!), 'Plan comunicado al proveedor.', () => this.comunicando.set(null));
  }

  /** Cierra el plan con la observación escrita (obligatoria). */
  protected cerrar(): void {
    const c = this.cerrando();
    if (!c || !this.observacion().trim()) {
      return;
    }
    this.ejecutar(this.servicio.cerrarPlan(this.proveedor().id!, c.plan.id!, c.resultado, this.observacion().trim()),
      'Plan cerrado.', () => { this.cerrando.set(null); this.observacion.set(''); this.cambio.emit(); });
  }

  /** Registra la revisión del proveedor con su nota y, si aplica, la percepción. */
  protected revisar(): void {
    const nota = this.nota().trim();
    if (!nota) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.revisar(this.proveedor().id!, nota, this.admitePercepcion() ? this.percepcion() : null).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.nota.set('');
        this.percepcion.set(null);
        this.avisos.ok('Revisión registrada.');
        this.cargarRevisiones();
        this.servicio.calendario().subscribe({ next: l => this.fila.set(l.find(f => f.proveedorId === this.proveedor().id) ?? null), error: () => undefined });
        this.cambio.emit();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  private ejecutar(peticion: ReturnType<CalificacionProveedorService['abrirPlan']>, mensaje: string, despues: () => void): void {
    this.trabajando.set(true);
    peticion.subscribe({
      next: () => {
        this.trabajando.set(false);
        despues();
        this.avisos.ok(mensaje);
        this.cargarPlanes();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  private cargarPlanes(): void {
    this.servicio.planesDe(this.proveedor().id!, 0).subscribe({ next: p => this.planes.set(p), error: () => this.planes.set(null) });
  }

  private cargarRevisiones(): void {
    this.servicio.revisiones(this.proveedor().id!, 0).subscribe({ next: r => this.revisiones.set(r), error: () => this.revisiones.set(null) });
  }
}
