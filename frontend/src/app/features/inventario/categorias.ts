import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Categoria } from '../../core/api/modelos';
import { mensajeError } from '../../core/http/api';
import { InventarioService } from '../../core/servicios/inventario.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/**
 * Inventario › Categorías (spec 044): lista con el conteo de productos activos, alta y cambio de nombre en una ventana
 * de vidrio, y activar o desactivar por fila. Quien no tiene {@code CATALOGO_BASE_GESTIONAR} la ve en solo lectura.
 */
@Component({
  selector: 'sc-categorias',
  imports: [FormsModule, RouterLink, VentanaVidrio],
  templateUrl: './categorias.html',
  styleUrl: './categorias.scss',
})
export class Categorias implements OnInit {
  private readonly servicio = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  protected readonly lista = signal<Categoria[] | null>(null);
  protected readonly texto = signal('');
  /** Ventana abierta: {@code null} = cerrada, {@code 0} = categoría nueva, otro valor = id que se renombra. */
  protected readonly editandoId = signal<number | null>(null);
  protected readonly nombre = signal('');
  protected readonly trabajando = signal(false);
  /** Mensaje del servidor al guardar (nombre repetido, etc.), dentro de la ventana. */
  protected readonly errorVentana = signal('');
  /** Mensaje del servidor al desactivar (409 con productos activos), junto a la tabla. */
  protected readonly errorFila = signal('');

  protected readonly puedeGestionar = computed(() => this.sesion.tienePermiso('CATALOGO_BASE_GESTIONAR') && !this.sesion.soloLectura());
  protected readonly filtradas = computed(() => {
    const t = this.texto().trim().toLowerCase();
    return (this.lista() ?? []).filter(c => !t || (c.nombre ?? '').toLowerCase().includes(t));
  });

  /** Carga la lista al abrir la pantalla. */
  ngOnInit(): void {
    this.cargar();
  }

  /** Trae todas las categorías con su conteo. */
  private cargar(): void {
    this.servicio.categoriasConConteo().subscribe({ next: l => this.lista.set(l), error: e => { this.lista.set([]); this.avisos.error(e); } });
  }

  /** Abre la ventana para crear una categoría. */
  protected nueva(): void {
    this.abrirVentana(0, '');
  }

  /** @param c categoría cuyo nombre se cambia */
  protected editar(c: Categoria): void {
    this.abrirVentana(c.id!, c.nombre ?? '');
  }

  /**
   * @param id 0 si es nueva
   * @param nombre texto inicial
   */
  private abrirVentana(id: number, nombre: string): void {
    this.errorVentana.set('');
    this.nombre.set(nombre);
    this.editandoId.set(id);
  }

  /** Cierra la ventana (no mientras guarda). */
  protected cerrar(): void {
    if (!this.trabajando()) {
      this.editandoId.set(null);
    }
  }

  /** Guarda el alta o el cambio de nombre. */
  protected guardar(): void {
    const nombre = this.nombre().trim();
    const id = this.editandoId();
    if (id === null || this.trabajando()) {
      return;
    }
    if (!nombre) {
      this.errorVentana.set('Escribe el nombre de la categoría.');
      return;
    }
    this.trabajando.set(true);
    this.errorVentana.set('');
    const peticion = id === 0 ? this.servicio.crearCategoria(nombre) : this.servicio.renombrarCategoria(id, nombre);
    peticion.subscribe({
      next: c => {
        this.trabajando.set(false);
        this.editandoId.set(null);
        this.avisos.ok(id === 0 ? `Categoría ${c.nombre} creada` : 'Nombre actualizado');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.errorVentana.set(mensajeError(e));
      },
    });
  }

  /** @param c categoría que se activa o se desactiva (409 si tiene productos activos y se desactiva) */
  protected cambiarEstado(c: Categoria): void {
    this.errorFila.set('');
    this.servicio.cambiarEstadoCategoria(c.id!, !c.activo).subscribe({
      next: () => this.cargar(),
      error: e => this.errorFila.set(mensajeError(e)),
    });
  }
}
