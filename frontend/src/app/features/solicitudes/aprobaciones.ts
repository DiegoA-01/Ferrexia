import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';

import { CentroCosto, DecisionSolicitud, OfertaContrato, PasoRecorrido, Politica, Presupuesto, Solicitud, SolicitudResumen } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { CantidadLineaPipe, FechaPipe, NumeroPipe, PesosPipe, horasDesde } from '../../core/formato/formato';
import { ROLES_EMITIR_ORDEN } from '../../core/navegacion/menu';
import { ComprasService } from '../../core/servicios/compras.service';
import { OrdenesService } from '../../core/servicios/ordenes.service';
import { Avisos, descargar } from '../../core/ui/avisos';
import { SesionService } from '../../core/sesion/sesion.service';
import { EtiquetaCuadranteComponente, EtiquetasCuadrante } from '../../core/ui/etiqueta-cuadrante';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { conPermiso } from '../../core/sesion/acceso';

type Pestana = 'pendientes' | 'APROBADA' | 'todas';

/**
 * Vista 3 · Solicitudes por aprobar (UC-05). Lista a todo el ancho; el detalle y la decisión se abren en una ventana flotante.
 * El backend valida quién puede decidir (política, delegación, segregación) y lo deja en la auditoría.
 */
@Component({
  selector: 'sc-aprobaciones',
  imports: [FormsModule, RouterLink, Estado, PesosPipe, NumeroPipe, FechaPipe, CantidadLineaPipe, VentanaVidrio, EtiquetaCuadranteComponente],
  templateUrl: './aprobaciones.html',
  styleUrl: './aprobaciones.scss',
})
export class Aprobaciones implements OnInit {
  private readonly compras = inject(ComprasService);
  private readonly ordenes = inject(OrdenesService);
  private readonly avisos = inject(Avisos);
  private readonly etiquetas = inject(EtiquetasCuadrante);
  protected readonly sesion = inject(SesionService);

  /** Texto de búsqueda que llega desde el buscador del encabezado. */
  readonly texto = input<string>();

  protected readonly pestana = signal<Pestana>('pendientes');
  protected readonly lista = signal<SolicitudResumen[] | null>(null);
  protected readonly totalPendientes = signal(0);
  protected readonly seleccionada = signal<Solicitud | null>(null);
  protected readonly presupuesto = signal<Presupuesto | null>(null);
  protected readonly solicitante = signal<string | null>(null);
  protected readonly observaciones = signal('');
  protected readonly enviando = signal(false);
  /** Spec 033: recorrido de la solicitud abierta (aprobaciones, RFQ, orden, recepción, factura). */
  protected readonly recorrido = signal<PasoRecorrido[] | null>(null);
  /** Spec 033: a quién se le pidió la solicitud abierta. */
  protected readonly aQuien = computed(() => {
    const s = this.seleccionada();
    return s?.modoProveedor === 'ESPECIFICA' ? (s.proveedores ?? []).map(p => p.razonSocial).join(', ')
      : 'Abierta a todos los proveedores de la categoría';
  });
  /** Quién creó la solicitud abierta, para el subtítulo del detalle (nombre si se pudo leer; si no, "ti" o el id). */
  protected readonly quienSolicita = computed(() => {
    const s = this.seleccionada();
    return this.solicitante() ?? (this.esMia() ? (this.sesion.usuario()?.nombre ?? '') + ' (tú)' : 'el usuario #' + s?.usuarioSolicitanteId);
  });
  /** Quién debe aprobar la solicitud abierta, para el paso pendiente del recorrido. */
  protected readonly quienAprueba = computed(() => {
    const s = this.seleccionada();
    return s?.apruebaDueno ? 'el dueño de la empresa' : (this.politica()?.rolAprobadorNombre ?? this.politica()?.rolAprobador ?? 'un aprobador');
  });
  /** Spec 058-B: contratos vigentes que cubren la solicitud aprobada abierta; `null` si no se pidieron o fallaron. */
  protected readonly ofertas = signal<OfertaContrato[] | null>(null);
  /** Primera oferta emitible (el back ya las ordena: emitibles primero y la más barata antes). */
  protected readonly ofertaEmitible = computed(() => this.ofertas()?.find(o => o.puedeEmitirse) ?? null);
  /** La ruta sugerida solo se muestra con la solicitud aprobada y las ofertas ya cargadas. */
  protected readonly mostrarRuta = computed(() => this.seleccionada()?.estado === 'APROBADA' && this.ofertas() !== null);
  /** Quien mira puede emitir la orden directa: rol, módulo, no solo lectura y no es su propia solicitud (D36, salvo ADMIN_SISTEMA). */
  protected readonly puedeEmitirOrden = computed(() => this.sesion.tieneRol(ROLES_EMITIR_ORDEN) && this.sesion.tieneModulo('ORDENES_PAGOS')
    && !this.sesion.soloLectura() && !(this.esMia() && !this.sesion.tieneRol(['ADMIN_SISTEMA'])));
  /** La orden por contrato existe pero la emite otra persona (la solicitud es de quien mira). */
  protected readonly laEmiteOtro = computed(() => this.esMia() && !this.sesion.tieneRol(['ADMIN_SISTEMA']));
  private abiertaPorTexto = false;
  private readonly centros = signal<Map<number, CentroCosto>>(new Map());
  private readonly politicas = signal<Map<number, Politica>>(new Map());

  protected readonly centro = computed(() => this.centros().get(this.seleccionada()?.centroCostoId ?? -1));
  protected readonly politica = computed(() => this.politicas().get(this.seleccionada()?.politicaAprobacionId ?? -1));
  protected readonly horasLimite = computed(() => this.sesion.empresa()?.slaAprobacionHoras ?? 24);
  protected readonly esSolicitante = computed(() => this.sesion.tienePermiso('SOLICITUD_GESTIONAR') && !this.sesion.soloLectura());
  /** Solo pide, no aprueba: la página abre en sus solicitudes. */
  protected readonly soloPide = computed(() => this.esSolicitante() && !this.sesion.tieneRol(['APROBADOR', 'ADMIN_COMPRAS', 'COMPRADOR', 'AUDITOR', 'ADMIN_SISTEMA']));
  /** La solicitud abierta es del usuario de la sesión. */
  protected readonly esMia = computed(() => this.seleccionada()?.usuarioSolicitanteId === this.sesion.usuario()?.id);
  /** D30 (spec 050): es del Dueño de la sesión y está pendiente; la decide él mismo como autoaprobación. */
  protected readonly esAutoaprobacion = computed(() => this.seleccionada()?.estado === 'PENDIENTE_APROBACION'
    && this.esMia() && this.sesion.tieneRol(['ADMIN_SISTEMA']));
  protected readonly puedeDecidir = computed(() => this.seleccionada()?.estado === 'PENDIENTE_APROBACION'
    && (!this.esMia() || this.esAutoaprobacion()) && !this.sesion.soloLectura());
  /** En la autoaprobación toda decisión exige observación: el botón queda deshabilitado hasta escribirla. */
  protected readonly faltaObservacion = computed(() => this.esAutoaprobacion() && !this.observaciones().trim());
  protected readonly puedeEditar = computed(() => this.esMia() && this.esSolicitante()
    && (this.seleccionada()?.estado === 'BORRADOR' || this.seleccionada()?.estado === 'DEVUELTA'));
  protected readonly puedeCancelar = computed(() => {
    const e = this.seleccionada()?.estado;
    const abierta = e === 'BORRADOR' || e === 'DEVUELTA' || e === 'PENDIENTE_APROBACION' || e === 'APROBADA';
    return abierta && !this.sesion.soloLectura() && this.sesion.tienePermiso('SOLICITUD_CANCELAR')
      && (this.esMia() || this.sesion.tienePermiso('SOLICITUD_CANCELAR_AJENA'));
  });
  protected readonly puedeCrearRfq = computed(() => this.seleccionada()?.estado === 'APROBADA'
    && this.sesion.tieneRol(conPermiso(['COMPRADOR'], 'RFQ_GESTIONAR')) && this.sesion.tieneModulo('RFQ_COTIZACIONES') && !this.sesion.soloLectura());

  ngOnInit(): void {
    this.compras.centros().subscribe({ next: l => this.centros.set(new Map(l.map(c => [c.id!, c]))), error: () => undefined });
    this.compras.politicas().subscribe({ next: l => this.politicas.set(new Map(l.map(p => [p.id!, p]))), error: () => undefined });
    if (this.texto() || this.soloPide()) {
      this.pestana.set('todas');
    }
    this.cargar();
  }

  /** Cancela la solicitud abierta (el solicitante las suyas; compras cualquiera abierta). */
  protected cancelar(): void {
    const s = this.seleccionada();
    if (!s?.id || !window.confirm(`¿Cancelar ${s.consecutivo}? No se puede deshacer.`)) {
      return;
    }
    this.compras.cancelar(s.id).subscribe({
      next: r => {
        this.seleccionada.set(r);
        this.refrescarRecorrido(r.id!);
        this.avisos.ok(`${r.consecutivo} cancelada.`);
        this.cargar();
      },
      error: e => this.avisos.error(e),
    });
  }

  /** Cierra la ventana del detalle. */
  protected cerrarDetalle(): void {
    this.seleccionada.set(null);
  }

  /** @param s solicitud de la lista @returns nombre del centro de costo */
  protected centroDe(s: SolicitudResumen): string {
    return this.centros().get(s.centroCostoId ?? -1)?.nombre ?? '#' + s.centroCostoId;
  }

  /** @param s solicitud de la lista @returns "Tú" si es del usuario de la sesión; vacío en los demás casos (no se conoce el nombre) */
  protected solicitanteDe(s: SolicitudResumen): string {
    return s.usuarioSolicitanteId === this.sesion.usuario()?.id ? 'Tú' : '';
  }

  /** @param id solicitud abierta; vuelve a pedir su recorrido */
  private refrescarRecorrido(id: number): void {
    this.compras.recorrido(id).subscribe({ next: l => this.recorrido.set(l), error: () => undefined });
  }

  /** @param p pestaña */
  protected cambiar(p: Pestana): void {
    this.seleccionada.set(null);
    this.pestana.set(p);
    this.cargar();
  }

  /** @param s solicitud de la lista */
  protected abrir(s: SolicitudResumen): void {
    this.observaciones.set('');
    this.presupuesto.set(null);
    this.solicitante.set(null);
    this.recorrido.set(null);
    this.ofertas.set(null);
    this.compras.recorrido(s.id!).subscribe({ next: l => this.recorrido.set(l), error: () => this.recorrido.set([]) });
    this.compras.obtener(s.id!).subscribe({
      next: sol => {
        this.seleccionada.set(sol);
        this.cargarOfertas(sol);
        this.etiquetas.cargar((sol.lineas ?? []).map(l => l.productoId));
        this.cargarPresupuesto(sol);
        if (this.sesion.tieneRol(conPermiso(['ADMIN_SISTEMA', 'AUDITOR'], 'USUARIO_VER'))) {
          this.compras.usuario(sol.usuarioSolicitanteId!).pipe(catchError(() => of(null)))
            .subscribe(u => this.solicitante.set(u?.nombreCompleto ?? null));
        }
      },
      error: e => this.avisos.error(e),
    });
  }

  /**
   * Pide una sola vez las ofertas de contrato de la solicitud aprobada, solo con permiso y módulo; si falla, no muestra
   * el bloque (sin aviso de error).
   * @param sol solicitud abierta
   */
  private cargarOfertas(sol: Solicitud): void {
    this.ofertas.set(null);
    if (sol.estado !== 'APROBADA' || !sol.id || !this.sesion.tienePermiso('CONTRATO_OFERTAS') || !this.sesion.tieneModulo('COMPRAS')) {
      return;
    }
    // una respuesta tardía de otra solicitud no se pinta en la que está abierta ahora
    const esLaAbierta = () => this.seleccionada()?.id === sol.id;
    this.ordenes.ofertasContrato(sol.id).subscribe({
      next: l => { if (esLaAbierta()) { this.ofertas.set(l); } },
      error: () => { if (esLaAbierta()) { this.ofertas.set(null); } },
    });
  }

  /**
   * @param o primera oferta de contrato, la que no se puede emitir
   * @returns por qué no se puede, leído de los booleanos que calcula el servidor
   */
  protected motivoSinContrato(o: OfertaContrato): string {
    if (!o.cubreTodo) {
      return 'no cubre todos los productos';
    }
    if (o.dentroDelTope === false) {
      return 'pasa el tope del contrato';
    }
    if (o.dentroDeLoAprobado === false) {
      return 'supera lo aprobado';
    }
    if (o.proveedorHabilitado === false) {
      return 'el proveedor no está habilitado';
    }
    return 'no se puede emitir';
  }

  /** @param tipo tipo del paso del recorrido @returns icono de Material Symbols */
  protected icono(tipo: string | undefined): string {
    return ({ SOLICITUD: 'description', APROBACION: 'how_to_reg', RFQ: 'request_quote', COTIZACION: 'mail',
      ADJUDICACION: 'gavel', ORDEN: 'receipt_long', RECEPCION: 'inventory', FACTURA: 'payments' } as Record<string, string>)[tipo ?? ''] ?? 'circle';
  }

  /** @param s solicitud; horas desde que se envió */
  protected horas(s: SolicitudResumen): number | null {
    return s.estado === 'PENDIENTE_APROBACION' ? horasDesde(s.enviadoEn) : null;
  }

  /** @param d decisión elegida */
  protected decidir(d: DecisionSolicitud): void {
    const sol = this.seleccionada();
    if (!sol?.id) {
      return;
    }
    if (this.faltaObservacion()) {
      this.avisos.ok('Escribe las observaciones: al decidir tu propia solicitud explicar el motivo es obligatorio.');
      return;
    }
    if (d !== 'APROBADA' && !this.observaciones().trim()) {
      this.avisos.ok('Escribe las observaciones: son obligatorias al devolver o rechazar.');
      return;
    }
    this.enviando.set(true);
    this.compras.decidir(sol.id, d, this.observaciones().trim()).subscribe({
      next: r => {
        this.enviando.set(false);
        this.avisos.ok(`${r.consecutivo}: ${d === 'APROBADA' ? 'aprobada' : d === 'DEVUELTA' ? 'devuelta al solicitante' : 'rechazada'}.`);
        this.seleccionada.set(r);
        this.cargarOfertas(r);
        this.refrescarRecorrido(r.id!);
        this.cargar();
      },
      error: e => {
        this.enviando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Estado y texto que está usando la lista, para exportar lo mismo que se ve. */
  private filtrosActuales(): { estado: string | null; texto: string | undefined } {
    const p = this.pestana();
    return { estado: p === 'pendientes' ? 'PENDIENTE_APROBACION' : p === 'todas' ? null : p, texto: this.texto() };
  }

  protected exportarExcel(): void {
    this.compras.exportarSolicitudes(this.filtrosActuales()).subscribe({
      next: b => descargar(b, 'solicitudes.xlsx'),
      error: e => this.avisos.error(e),
    });
  }

  protected exportarPorCorreo(): void {
    this.compras.solicitudesPorCorreo(this.filtrosActuales()).subscribe({
      next: r => this.avisos.ok(`Enviamos ${r.archivo ?? 'el Excel'} a ${r.para}.`),
      error: e => this.avisos.error(e),
    });
  }

  private cargar(): void {
    this.lista.set(null);
    const p = this.pestana();
    const peticion = p === 'pendientes' ? this.compras.pendientes()
      : this.compras.buscar({ estado: p === 'todas' ? null : p, texto: this.texto() });
    peticion.subscribe({
      next: r => {
        const l = r.contenido ?? [];
        this.lista.set(l);
        if (p === 'pendientes') {
          this.totalPendientes.set(r.totalElementos ?? l.length);
        }
        const abierta = this.seleccionada();
        if (abierta && p !== 'todas' && !l.some(x => x.id === abierta.id)) {
          // la solicitud salió de la pestaña: se cierra la ventana
          this.seleccionada.set(null);
        } else if (!abierta && !this.abiertaPorTexto && this.texto() && l.length) {
          // llegó desde el buscador: abre la primera coincidencia
          this.abiertaPorTexto = true;
          this.abrir(l[0]!);
        }
      },
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
    if (p !== 'pendientes') {
      this.compras.pendientes(1).subscribe({ next: r => this.totalPendientes.set(r.totalElementos ?? 0), error: () => undefined });
    }
  }

  private cargarPresupuesto(sol: Solicitud): void {
    if (!sol.centroCostoId || !sol.fechaRequerida || !this.sesion.tieneRol(conPermiso(['ADMIN_COMPRAS', 'COMPRADOR', 'APROBADOR', 'ADMINISTRATIVO', 'AUDITOR'], 'PRESUPUESTO_VER'))) {
      return;
    }
    const [anio, mes] = sol.fechaRequerida.split('-').map(Number);
    this.compras.presupuestos(sol.centroCostoId, anio!).subscribe({
      next: l => this.presupuesto.set(l.find(p => p.mes === mes) ?? null),
      error: () => undefined,
    });
  }
}
