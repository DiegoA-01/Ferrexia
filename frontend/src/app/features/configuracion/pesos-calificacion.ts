import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Cuadrante, ItemPlantilla, ItemPlantillaNuevo, Pagina, PesosCalificacion, PesosVigentes } from '../../core/api/modelos';
import { FechaPipe, NumeroPipe } from '../../core/formato/formato';
import { CalificacionProveedorService } from '../../core/servicios/calificacion-proveedor.service';
import { NegociacionService } from '../../core/servicios/negociacion.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { CUADRANTES, INDICADORES, NOMBRE_CUADRANTE } from '../../core/ui/calificacion';
import { Cifra } from '../../core/ui/cifra';

/**
 * Pesos para calificar proveedores (spec 059): cuánto cuenta cada indicador (puntualidad, cantidad, calidad, precio,
 * respuesta, incidencias) en el puntaje de un proveedor, según el cuadrante de lo que se le compra. Además del puntaje
 * mínimo y de la plantilla del checklist de negociación. La pantalla no suma ni calcula: el servidor valida que cada
 * cuadrante sume 100 y su mensaje (PESOS_NO_SUMAN_100) se muestra tal cual.
 */
@Component({
  selector: 'sc-pesos-calificacion',
  imports: [Cifra, FormsModule, RouterLink, FechaPipe, NumeroPipe],
  templateUrl: './pesos-calificacion.html',
  styleUrl: './pesos-calificacion.scss',
})
export class PesosCalificacionConfig implements OnInit {
  private readonly servicio = inject(CalificacionProveedorService);
  private readonly negociacion = inject(NegociacionService);
  private readonly avisos = inject(Avisos);
  private readonly sesion = inject(SesionService);

  protected readonly cuadrantes = CUADRANTES;
  protected readonly nombres = NOMBRE_CUADRANTE;
  protected readonly indicadores = INDICADORES;

  protected readonly vigentes = signal<PesosVigentes | null>(null);
  protected readonly editando = signal<Cuadrante | null>(null);
  protected readonly valores = signal<Record<string, number | null>>({});
  protected readonly trabajando = signal(false);
  protected readonly minimo = signal<number | null>(null);

  protected readonly historial = signal<Pagina<PesosCalificacion> | null>(null);
  protected readonly filtroHistorial = signal<Cuadrante | null>(null);
  protected readonly paginaHistorial = signal(0);

  protected readonly plantilla = signal<ItemPlantillaNuevo[] | null>(null);
  protected readonly plantillaDisponible = signal(false);

  /** Spec 053: cambiar pesos, mínimo y plantilla va por permiso, no por rol. */
  protected readonly puedeEditar = computed(() => this.sesion.tienePermiso('PESOS_PROVEEDOR_GESTIONAR') && !this.sesion.soloLectura());

  ngOnInit(): void {
    this.cargar();
    this.cargarHistorial(0);
    if (this.sesion.tienePermiso('RFQ_VER') && this.sesion.tieneModulo('RFQ_COTIZACIONES')) {
      this.plantillaDisponible.set(true);
      this.negociacion.plantilla().subscribe({
        next: l => this.plantilla.set(l.map((i: ItemPlantilla) => ({ cuadrante: i.cuadrante, item: i.item ?? '' }))),
        error: e => this.avisos.error(e),
      });
    }
  }

  /** @param c cuadrante @returns la versión activa de sus pesos, si existe */
  protected de(c: Cuadrante): PesosCalificacion | undefined {
    return this.vigentes()?.pesos?.find(p => p.cuadrante === c);
  }

  /** @param c cuadrante cuyos pesos se van a cambiar */
  protected editar(c: Cuadrante): void {
    const p = this.de(c)?.pesos;
    this.valores.set(Object.fromEntries(INDICADORES.map(i => [i.clave, p?.[i.clave] ?? 0])));
    this.editando.set(c);
  }

  /** @param clave indicador @param valor peso escrito */
  protected cambiar(clave: string, valor: number | null): void {
    this.valores.update(v => ({ ...v, [clave]: valor }));
  }

  /** Envía los pesos escritos; si no suman 100 el servidor responde y su mensaje se muestra. */
  protected guardar(): void {
    const c = this.editando();
    if (!c) {
      return;
    }
    const v = this.valores();
    const pesos = Object.fromEntries(INDICADORES.map(i => [i.clave, Number(v[i.clave] ?? 0)])) as unknown as Parameters<CalificacionProveedorService['cambiarPesos']>[1];
    this.trabajando.set(true);
    this.servicio.cambiarPesos(c, pesos).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.editando.set(null);
        this.avisos.ok('Pesos guardados. Aplican a las calificaciones nuevas; las anteriores no cambian.');
        this.cargar();
        this.cargarHistorial(0);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Guarda el puntaje mínimo escrito (el servidor valida 0 a 100). */
  protected guardarMinimo(): void {
    const m = this.minimo();
    if (m === null) {
      this.avisos.ok('Escribe el puntaje mínimo.');
      return;
    }
    this.trabajando.set(true);
    this.servicio.cambiarMinimo(m).subscribe({
      next: v => {
        this.trabajando.set(false);
        this.vigentes.set(v);
        this.minimo.set(v.puntajeMinimo ?? null);
        this.avisos.ok('Puntaje mínimo guardado.');
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param c cuadrante del filtro ({@code null} = todos) */
  protected filtrarHistorial(c: Cuadrante | null): void {
    this.filtroHistorial.set(c);
    this.cargarHistorial(0);
  }

  /** @param pagina página del historial, desde 0 */
  protected cargarHistorial(pagina: number): void {
    this.paginaHistorial.set(pagina);
    this.servicio.historial(this.filtroHistorial(), pagina).subscribe({ next: h => this.historial.set(h), error: () => this.historial.set(null) });
  }

  /** Agrega un ítem general vacío a la plantilla del checklist. */
  protected agregarItem(): void {
    this.plantilla.update(l => [...(l ?? []), { cuadrante: undefined, item: '' }]);
  }

  /** @param i posición del ítem que se quita */
  protected quitarItem(i: number): void {
    this.plantilla.update(l => (l ?? []).filter((_, j) => j !== i));
  }

  /** @param i posición @param cambio campos nuevos del ítem */
  protected cambiarItem(i: number, cambio: Partial<ItemPlantillaNuevo>): void {
    this.plantilla.update(l => (l ?? []).map((x, j) => (j === i ? { ...x, ...cambio } : x)));
  }

  /** Reemplaza la plantilla por la lista escrita; el servidor valida el texto de cada ítem. */
  protected guardarPlantilla(): void {
    this.trabajando.set(true);
    this.negociacion.guardarPlantilla((this.plantilla() ?? []).map(i => ({ cuadrante: i.cuadrante || undefined, item: i.item.trim() }))).subscribe({
      next: l => {
        this.trabajando.set(false);
        this.plantilla.set(l.map(i => ({ cuadrante: i.cuadrante, item: i.item ?? '' })));
        this.avisos.ok('Plantilla guardada. Aplica a las RFQ que se abran desde ahora.');
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  private cargar(): void {
    this.servicio.pesos().subscribe({
      next: v => {
        this.vigentes.set(v);
        this.minimo.set(v.puntajeMinimo ?? null);
      },
      error: e => this.avisos.error(e),
    });
  }
}
