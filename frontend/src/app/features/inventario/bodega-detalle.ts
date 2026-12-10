import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Bodega, MovimientoLoteNuevo, Producto, StockBodega } from '../../core/api/modelos';
import { FILAS_MAXIMAS_LOTE, FilaLote, ModoAnexo, armarLote, validarLote } from './anexar-lote';
import { NumeroPipe } from '../../core/formato/formato';
import { mensajeError } from '../../core/http/api';
import { InventarioService } from '../../core/servicios/inventario.service';
import { conPermiso } from '../../core/sesion/acceso';
import { SesionService } from '../../core/sesion/sesion.service';
import { BuscadorProductoComponent } from '../../core/ui/buscador-producto.component';
import { Avisos, descargar } from '../../core/ui/avisos';
import { Cifra } from '../../core/ui/cifra';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/**
 * Inventario › Bodegas › detalle (spec 062): existencias de una bodega con buscador, exportación a Excel y la ventana
 * "Anexar productos", que trae productos de otra bodega o registra su existencia inicial en un solo lote (todo o nada).
 * El stock solo cambia por movimientos: la pantalla manda productos y cantidades y el servidor decide.
 */
@Component({
  selector: 'sc-bodega-detalle',
  imports: [BuscadorProductoComponent, Cifra, VentanaVidrio, FormsModule, RouterLink, NumeroPipe],
  templateUrl: './bodega-detalle.html',
  styleUrl: './bodega-detalle.scss',
})
export class BodegaDetalle implements OnInit {
  private readonly servicio = inject(InventarioService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  /** Id de la bodega (viene de la ruta). */
  readonly id = input.required<string>();

  protected readonly bodega = signal<Bodega | null>(null);
  protected readonly otras = signal<Bodega[]>([]);
  protected readonly existencias = signal<StockBodega[] | null>(null);
  protected readonly texto = signal('');
  protected readonly filas = computed(() => {
    const t = this.texto().trim().toLowerCase();
    return (this.existencias() ?? []).filter(s => (s.cantidad ?? 0) > 0).filter(s => !t || `${s.productoCodigo} ${s.productoNombre}`.toLowerCase().includes(t));
  });
  protected readonly puedeAnexar = computed(() =>
    this.sesion.tieneRol(conPermiso(['ALMACENISTA'], 'INVENTARIO_MOVER')) && !this.sesion.soloLectura() && this.bodega()?.activo === true);

  // Ventana "Anexar productos"
  protected readonly anexando = signal(false);
  protected readonly modo = signal<ModoAnexo>('traer');
  protected readonly origen = signal<number | null>(null);
  protected readonly motivo = signal('');
  protected readonly lineas = signal<FilaLote[]>([]);
  protected readonly trabajando = signal(false);
  /** Mensaje del servidor (o de la revisión previa) dentro de la ventana. */
  protected readonly errorVentana = signal('');
  protected readonly maximo = FILAS_MAXIMAS_LOTE;
  private siguienteClave = 1;

  ngOnInit(): void {
    const id = Number(this.id());
    this.servicio.bodega(id).subscribe({ next: b => this.bodega.set(b), error: e => this.avisos.error(e) });
    this.servicio.bodegas().subscribe({ next: l => this.otras.set(l.filter(b => b.id !== id)), error: () => undefined });
    this.cargar();
  }

  /** Descarga las existencias de esta bodega en Excel (la exportación que ya existe). */
  protected exportar(): void {
    this.servicio.exportarStock(Number(this.id())).subscribe({
      next: b => descargar(b, `existencias-${this.bodega()?.nombre ?? 'bodega'}.xlsx`),
      error: e => this.avisos.error(e),
    });
  }

  protected abrirAnexo(): void {
    this.anexando.set(true);
    this.modo.set('traer');
    this.origen.set(null);
    this.motivo.set('');
    this.errorVentana.set('');
    this.lineas.set([this.filaNueva()]);
  }

  /** Cierra la ventana sin guardar (no se cierra mientras se guarda). */
  protected cerrarAnexo(): void {
    if (!this.trabajando()) {
      this.anexando.set(false);
    }
  }

  /** @param m pestaña elegida; se conserva lo escrito en las filas */
  protected cambiarModo(m: ModoAnexo): void {
    this.modo.set(m);
    this.errorVentana.set('');
  }

  protected agregarFila(): void {
    if (this.lineas().length < FILAS_MAXIMAS_LOTE) {
      this.lineas.update(l => [...l, this.filaNueva()]);
    }
  }

  /** @param clave fila que se quita (siempre queda al menos una) */
  protected quitarFila(clave: number): void {
    this.lineas.update(l => (l.length > 1 ? l.filter(f => f.clave !== clave) : l));
  }

  /**
   * @param clave    fila
   * @param producto producto elegido en el buscador
   */
  protected elegirProducto(clave: number, producto: Producto | null): void {
    this.lineas.update(l => l.map(f => (f.clave === clave ? { ...f, producto } : f)));
  }

  /**
   * @param clave    fila
   * @param cantidad cantidad escrita
   */
  protected cambiarCantidad(clave: number, cantidad: number | null): void {
    this.lineas.update(l => l.map(f => (f.clave === clave ? { ...f, cantidad } : f)));
  }

  protected guardar(): void {
    const error = validarLote(this.modo(), this.origen(), this.motivo(), this.lineas());
    if (error) {
      this.errorVentana.set(error);
      return;
    }
    const datos: MovimientoLoteNuevo = armarLote(this.modo(), Number(this.id()), this.origen(), this.motivo(), this.lineas());
    this.trabajando.set(true);
    this.errorVentana.set('');
    this.servicio.moverLote(datos).subscribe({
      next: r => {
        this.trabajando.set(false);
        this.anexando.set(false);
        this.avisos.ok(`Se anexaron ${r.lineas ?? 0} productos a la bodega.`);
        this.servicio.bodega(Number(this.id())).subscribe({ next: b => this.bodega.set(b), error: () => undefined });
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.errorVentana.set(mensajeError(e));
      },
    });
  }

  private filaNueva(): FilaLote {
    return { clave: this.siguienteClave++, producto: null, cantidad: null };
  }

  private cargar(): void {
    this.existencias.set(null);
    this.servicio.stock(Number(this.id())).subscribe({
      next: l => this.existencias.set(l),
      error: e => {
        this.existencias.set([]);
        this.avisos.error(e);
      },
    });
  }
}
