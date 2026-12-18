import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { EmpresaPlataforma, EstadoPagoSuscripcion, PagoSuscripcion, ResumenPagosSuscripcion } from '../../core/api/modelos';
import { Estado, etiqueta } from '../../core/formato/etiquetas';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { FiltroPagos, PlataformaService } from '../../core/servicios/plataforma.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { RegistroPago } from './registro-pago';

export { fechaNoFutura, referenciaObligatoria } from './registro-pago';

/** Todos los estados, para el filtro. */
const ESTADOS: EstadoPagoSuscripcion[] = ['PENDIENTE', 'EN_PROCESO', 'RECIBIDO', 'ANULADO'];

/**
 * Consola del dueño · Pagos de suscripción (spec 061): lista paginada de 20 con filtros, totales por estado, registrar un
 * pago (ventana {@code sc-registro-pago}, con la vista previa del periodo), pasarlo a en proceso o recibido y anularlo con
 * motivo. Solo se registra: no hay pasarela. Los valores, los totales, el nuevo vencimiento y las fechas del periodo los
 * calcula el servidor; aquí solo se muestran tal como llegan.
 */
@Component({
  selector: 'sc-pagos',
  imports: [FormsModule, Estado, FechaPipe, PesosPipe, VentanaVidrio, RegistroPago],
  templateUrl: './pagos.html',
  styleUrl: './pagos.scss',
})
export class Pagos implements OnInit {
  private readonly servicio = inject(PlataformaService);
  private readonly avisos = inject(Avisos);

  protected readonly estados = ESTADOS;
  protected readonly etiqueta = etiqueta;

  protected readonly empresas = signal<EmpresaPlataforma[]>([]);
  protected readonly pagos = signal<PagoSuscripcion[] | null>(null);
  protected readonly resumen = signal<ResumenPagosSuscripcion | null>(null);
  protected readonly pagina = signal(0);
  protected readonly totalPaginas = signal(0);
  protected readonly totalElementos = signal(0);

  protected readonly filtroEmpresa = signal<number | null>(null);
  protected readonly filtroEstado = signal<EstadoPagoSuscripcion | null>(null);
  protected readonly filtroDesde = signal('');
  protected readonly filtroHasta = signal('');

  /** Ventana de "Registrar pago" abierta. */
  protected readonly registrando = signal(false);
  protected readonly trabajando = signal(false);
  /** Pago que se está anulando (pide el motivo). */
  protected readonly anulando = signal<PagoSuscripcion | null>(null);
  protected readonly motivo = signal('');

  protected readonly nombreEmpresa = computed(() => {
    const mapa = new Map(this.empresas().map(e => [e.id, e.nombreComercial || e.razonSocial]));
    return (id: number | undefined) => (id === undefined ? '—' : (mapa.get(id) ?? `Empresa ${id}`));
  });

  ngOnInit(): void {
    this.servicio.empresas().subscribe({ next: l => this.empresas.set(l), error: () => undefined });
    this.cargar();
  }

  /** Aplica los filtros desde la primera página. */
  protected buscar(): void {
    this.pagina.set(0);
    this.cargar();
  }

  /** @param n página (desde 0) */
  protected ir(n: number): void {
    this.pagina.set(n);
    this.cargar(false);
  }

  /** Abre la ventana de registro (el filtro de empresa es la empresa inicial). */
  protected abrirRegistro(): void {
    this.registrando.set(true);
  }

  /** El pago quedó registrado: cierra la ventana y recarga la lista y los totales. */
  protected alRegistrar(): void {
    this.registrando.set(false);
    this.cargar();
  }

  /**
   * @param p      pago
   * @param estado EN_PROCESO o RECIBIDO
   */
  protected cambiar(p: PagoSuscripcion, estado: EstadoPagoSuscripcion): void {
    this.servicio.cambiarEstadoPago(p.id!, estado).subscribe({
      next: () => {
        this.avisos.ok(estado === 'RECIBIDO' ? 'Pago recibido: la suscripción se extendió.' : 'Pago en proceso.');
        this.cargar(false);
      },
      error: e => this.avisos.error(e),
    });
  }

  /** @param p pago que se va a anular (abre la ventana del motivo) */
  protected pedirAnular(p: PagoSuscripcion): void {
    this.motivo.set('');
    this.anulando.set(p);
  }

  /** Anula el pago con el motivo escrito (obligatorio). */
  protected anular(): void {
    const p = this.anulando();
    const motivo = this.motivo().trim();
    if (!p || !motivo) {
      return; // el botón ya está deshabilitado sin motivo
    }
    this.trabajando.set(true);
    this.servicio.anularPago(p.id!, motivo).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.anulando.set(null);
        this.avisos.ok('Pago anulado. Queda en la auditoría global.');
        this.cargar(false);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @returns filtros activos de la pantalla */
  private filtros(): FiltroPagos {
    return { empresaId: this.filtroEmpresa(), estado: this.filtroEstado(), desde: this.filtroDesde() || null, hasta: this.filtroHasta() || null };
  }

  /** @param conResumen si también se vuelven a pedir los totales (no hace falta al cambiar de página) */
  private cargar(conResumen = true): void {
    this.servicio.pagos(this.filtros(), this.pagina()).subscribe({
      next: r => {
        this.pagos.set(r.contenido ?? []);
        this.totalPaginas.set(r.totalPaginas ?? 0);
        this.totalElementos.set(r.totalElementos ?? 0);
      },
      error: e => {
        this.pagos.set([]);
        this.avisos.error(e);
      },
    });
    if (conResumen) {
      this.servicio.resumenPagos(this.filtros()).subscribe({ next: r => this.resumen.set(r), error: () => this.resumen.set(null) });
    }
  }
}
