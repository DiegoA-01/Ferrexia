import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Bodega } from '../../core/api/modelos';
import { InventarioService } from '../../core/servicios/inventario.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';

/**
 * Inventario › Bodegas (spec 062): lista de bodegas con su sede, su estado y cuántos productos tienen existencia. Cada
 * una abre su detalle. Crear o editar bodegas sigue en Configuración (permiso {@code BODEGA_GESTIONAR}). Solo muestra
 * lo que dice el servidor: no calcula existencias.
 */
@Component({
  selector: 'sc-bodegas',
  imports: [RouterLink],
  templateUrl: './bodegas.html',
  styleUrl: './bodegas.scss',
})
export class Bodegas implements OnInit {
  private readonly servicio = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  protected readonly lista = signal<Bodega[] | null>(null);
  /** La columna de sede (local) solo sale si las bodegas están en más de un local; con uno solo no dice nada. */
  protected readonly variasSedes = computed(() => new Set((this.lista() ?? []).map(b => b.sedeNombre ?? '')).size > 1);

  ngOnInit(): void {
    this.servicio.bodegasConConteo().subscribe({
      next: l => this.lista.set(l),
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
  }
}
