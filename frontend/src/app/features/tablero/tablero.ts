import { NgTemplateOutlet } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ClaseRotacion, PeriodoTablero, Tablero, TableroVentas, TableroVentasResumen } from '../../core/api/modelos';
import { CompactoPipe, FechaPipe, NumeroPipe, PesosPipe } from '../../core/formato/formato';
import { conPermiso } from '../../core/sesion/acceso';
import { ComprasService } from '../../core/servicios/compras.service';
import { OrdenesService } from '../../core/servicios/ordenes.service';
import { PedidosService } from '../../core/servicios/pedidos.service';
import { ReportesService } from '../../core/servicios/reportes.service';
import { ReportesVentasService } from '../../core/servicios/reportes-ventas.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { SelectorSede } from '../../core/ui/selector-sede';
import { ESTADOS } from '../inventario/reabastecimiento';

/** Texto y color de cada clase de rotación (los mismos de la pantalla de rotación). */
const CLASES: Record<ClaseRotacion, { texto: string; tono: string }> = {
  ALTA: { texto: 'Rota rápido', tono: 'verde' },
  MEDIA: { texto: 'Rotación normal', tono: 'gris' },
  BAJA: { texto: 'Rota lento', tono: 'ambar' },
  SIN_MOVIMIENTO: { texto: 'Sin movimiento', tono: 'rojo' },
  AGOTADO: { texto: 'Agotado', tono: 'rojo-oscuro' },
  SIN_ACTIVIDAD: { texto: 'Sin actividad', tono: 'claro' },
};

/** Punto de color de cada medio de pago en los chips (solo adorno: el nombre y el monto vienen del backend). */
const COLORES_MEDIO: Record<string, string> = {
  EFECTIVO: '#2e9e5b', TARJETA_DEBITO: '#3b6fd4', TARJETA_CREDITO: '#6a4fd4', TRANSFERENCIA: '#e0a21b',
  BILLETERA: '#d93a8a', CREDITO: '#8a8a8a', SALDO_FAVOR: '#14a3a3',
};

/** Periodos del tablero con el texto de su pestaña. */
const PERIODOS: { codigo: PeriodoTablero; texto: string }[] = [
  { codigo: 'HOY', texto: 'Hoy' }, { codigo: 'SEMANA', texto: 'Semana' }, { codigo: 'MES', texto: 'Mes' },
];

const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

/** Longitud del anillo del medidor (2 · π · 54), para dibujar el arco. */
const ANILLO = 2 * Math.PI * 54;

/** Fila del panel oscuro "Requiere tu atención". */
interface Atencion {
  tono: 'ambar' | 'rojo' | 'gris';
  cantidad: number;
  titulo: string;
  detalle: string;
  ruta: string;
  etiqueta: string;
}

/**
 * Tablero (spec 040): saludo y pestañas Hoy / Semana / Mes, medidor de la meta de ventas, ventas por hora o por día
 * con filtro por medio de pago, los bloques de compras e inventario y el panel "Requiere tu atención". Todas las
 * cifras (ventas, ticket, porcentaje de la meta, promedio, picos, variaciones, saldo por pagar) vienen calculadas del
 * backend; aquí solo se dibujan (alto de las barras, arco del anillo).
 */
@Component({
  selector: 'sc-tablero',
  imports: [NgTemplateOutlet, RouterLink, PesosPipe, CompactoPipe, NumeroPipe, FechaPipe, SelectorSede],
  templateUrl: './tablero.html',
  styleUrl: './tablero.scss',
})
export class TableroDueno implements OnInit {
  private readonly reportes = inject(ReportesService);
  private readonly avisos = inject(Avisos);
  private readonly reportesVentas = inject(ReportesVentasService);
  private readonly pedidos = inject(PedidosService);
  private readonly compras = inject(ComprasService);
  private readonly ordenes = inject(OrdenesService);
  protected readonly sesion = inject(SesionService);

  protected readonly periodos = PERIODOS;
  protected readonly anillo = ANILLO;

  /** Ventas del mes (spec 009): más vendidos, cajeros, margen y turnos por aprobar. */
  protected readonly ventas = signal<TableroVentas | null>(null);
  /** Resumen por periodo (spec 040): medidor, serie y totales por medio. */
  protected readonly resumen = signal<TableroVentasResumen | null>(null);
  protected readonly periodo = signal<PeriodoTablero>('HOY');
  /** Medio de pago de la gráfica; {@code null} = todos. */
  protected readonly medio = signal<string | null>(null);
  /** Quien tiene el permiso del bloque de ventas del dueño y el módulo de ventas ve el medidor y la gráfica. */
  protected readonly veVentas = computed(() =>
    this.sesion.tieneModulo('VENTAS') && this.sesion.tieneRol(conPermiso(['ADMIN_SISTEMA', 'AUDITOR'], 'REPORTE_VENTAS_DUENO')));

  protected readonly datos = signal<Tablero | null>(null);
  protected readonly error = signal(false);
  /** Sede del tablero; {@code null} = toda la empresa. */
  protected readonly sede = signal<number | null>(null);
  protected readonly clases = Object.keys(CLASES) as ClaseRotacion[];

  // Conteos del panel de atención: {@code null} = no se pidió (sin permiso o sin módulo) o aún no llega.
  protected readonly pedidosPendientes = signal<number | null>(null);
  protected readonly solicitudesPorAprobar = signal<number | null>(null);
  protected readonly facturasRevision = signal<number | null>(null);

  /** Saludo según la hora y el primer nombre de la persona. */
  protected readonly saludo = computed(() => {
    const h = new Date().getHours();
    const nombre = (this.sesion.usuario()?.nombre ?? '').split(' ')[0];
    return `${h < 12 ? 'Buen día' : h < 19 ? 'Buenas tardes' : 'Buenas noches'}, ${nombre}`;
  });

  /** Fecha de hoy en letras, para el encabezado. */
  protected readonly fechaHoy = new Intl.DateTimeFormat('es-CO', { weekday: 'long', day: 'numeric', month: 'long' }).format(new Date());

  /** Largo del arco del anillo según el avance que calculó el backend (tope 100 % solo para dibujar). */
  protected readonly arco = computed(() => {
    const avance = Number(this.resumen()?.avancePct ?? 0);
    return (Math.min(Math.max(avance, 0), 100) / 100) * ANILLO;
  });

  /** Barras de la gráfica: el alto es proporcional a la barra más alta (solo dibujo). */
  protected readonly barrasVentas = computed(() => {
    const r = this.resumen();
    const serie = r?.serie ?? [];
    const max = Math.max(1, ...serie.map(p => Number(p.neto ?? 0)));
    const pico = r?.pico?.clave;
    return serie.map((p, i) => ({
      clave: p.clave ?? '', etiqueta: p.etiqueta ?? '', total: Number(p.neto ?? 0),
      alto: (Number(p.neto ?? 0) / max) * 100, pico: p.clave === pico, mostrar: i % (serie.length > 16 ? 3 : 1) === 0,
    }));
  });

  /** Barras del gasto por mes: el alto es proporcional al mes más alto (solo dibujo). */
  protected readonly barras = computed(() => {
    const meses = this.datos()?.gastoPorMes ?? [];
    const max = Math.max(1, ...meses.map(m => Number(m.total ?? 0)));
    return meses.map((m, i) => ({
      etiqueta: this.nombreMes(m.periodo),
      total: Number(m.total ?? 0),
      alto: (Number(m.total ?? 0) / max) * 100,
      actual: i === meses.length - 1,
    }));
  });

  /** Total de productos para repartir la barra de rotación (conteo, no dinero). */
  protected readonly totalClases = computed(() =>
    this.clases.reduce((s, c) => s + Number(this.datos()?.productosPorClase?.[c] ?? 0), 0));

  /** Lo que pide acción de la persona, solo de lo que puede ver por sus permisos y módulos. */
  protected readonly atencion = computed<Atencion[]>(() => {
    const filas: Atencion[] = [];
    const turnos = this.veVentas() ? Number(this.ventas()?.turnosPorAprobar ?? 0) : 0;
    if (turnos > 0) {
      filas.push({ tono: 'rojo', cantidad: turnos, etiqueta: 'Caja', ruta: '/app/caja',
        titulo: `${turnos} ${turnos === 1 ? 'turno con diferencia' : 'turnos con diferencia'}`, detalle: 'Esperan tu aprobación.' });
    }
    const d = this.datos();
    const bajo = d && d.sedeId == null && this.sesion.tieneModulo('INVENTARIO') ? Number(d.bajoMinimo ?? 0) : 0;
    if (bajo > 0) {
      filas.push({ tono: Number(d?.agotados ?? 0) > 0 ? 'rojo' : 'ambar', cantidad: bajo, etiqueta: 'Inventario', ruta: '/app/inventario',
        titulo: `${bajo} ${bajo === 1 ? 'producto bajo' : 'productos bajo'} el mínimo`,
        detalle: `${d?.agotados ?? 0} agotados que se vendían.` });
    }
    const pedidos = this.pedidosPendientes() ?? 0;
    if (pedidos > 0) {
      filas.push({ tono: 'gris', cantidad: pedidos, etiqueta: 'Pedidos', ruta: '/app/pedidos',
        titulo: `${pedidos} ${pedidos === 1 ? 'pedido interno' : 'pedidos internos'} por tomar`, detalle: 'Nadie de compras los ha tomado.' });
    }
    const solicitudes = this.solicitudesPorAprobar() ?? 0;
    if (solicitudes > 0) {
      filas.push({ tono: 'gris', cantidad: solicitudes, etiqueta: 'Solicitudes', ruta: '/app/solicitudes',
        titulo: `${solicitudes} ${solicitudes === 1 ? 'solicitud' : 'solicitudes'} por aprobar`, detalle: 'Esperan tu decisión.' });
    }
    const facturas = this.facturasRevision() ?? 0;
    if (facturas > 0) {
      filas.push({ tono: 'ambar', cantidad: facturas, etiqueta: 'Facturas', ruta: '/app/ordenes',
        titulo: `${facturas} ${facturas === 1 ? 'factura' : 'facturas'} en revisión`, detalle: 'No cuadran con lo recibido.' });
    }
    return filas;
  });

  /** Total que lleva la insignia roja del panel de atención. */
  protected readonly totalAtencion = computed(() => this.atencion().reduce((s, a) => s + a.cantidad, 0));

  ngOnInit(): void {
    this.cargar();
    if (this.veVentas()) {
      this.reportesVentas.tablero().subscribe({ next: v => this.ventas.set(v), error: () => undefined });
      this.cargarResumen();
    }
    this.cargarPendientes();
  }

  /** @param id sede elegida ({@code null} = toda la empresa); vuelve a pedir el tablero */
  protected cambiarSede(id: number | null): void {
    this.sede.set(id);
    this.datos.set(null);
    this.cargar();
    if (this.veVentas()) {
      this.cargarResumen();
    }
  }

  /** @param p periodo de la pestaña; se quita el filtro de medio y se vuelve a pedir el resumen */
  protected cambiarPeriodo(p: PeriodoTablero): void {
    if (p === this.periodo()) {
      return;
    }
    this.periodo.set(p);
    this.medio.set(null);
    this.cargarResumen();
  }

  /** @param m medio de pago del chip ({@code null} = todos); vuelve a pedir la gráfica */
  protected cambiarMedio(m: string | null): void {
    this.medio.set(m);
    this.cargarResumen();
  }

  private cargar(): void {
    this.error.set(false);
    this.reportes.tablero(this.sede()).subscribe({
      next: d => this.datos.set(d),
      error: e => {
        this.error.set(true);
        this.avisos.error(e);
      },
    });
  }

  private cargarResumen(): void {
    this.reportesVentas.resumenTablero(this.periodo(), this.medio(), this.sede()).subscribe({
      next: r => this.resumen.set(r),
      error: e => this.avisos.error(e),
    });
  }

  /** Pide solo los conteos que la persona puede ver (permiso y módulo), igual que el Inicio. */
  private cargarPendientes(): void {
    if (this.sesion.tieneModulo('COMPRAS')) {
      if (this.sesion.tienePermiso('PEDIDO_INTERNO_VER_TODOS')) {
        this.pedidos.listar(false, 'PENDIENTE').subscribe({ next: p => this.pedidosPendientes.set(p.totalElementos), error: () => undefined });
      }
      this.compras.pendientes(1).subscribe({ next: p => this.solicitudesPorAprobar.set(p.totalElementos), error: () => undefined });
    }
    if (this.sesion.tieneRol(conPermiso(['ADMINISTRATIVO', 'ADMIN_COMPRAS', 'AUDITOR'], 'FACTURA_BUSCAR')) && this.sesion.tieneModulo('ORDENES_PAGOS')) {
      this.ordenes.facturasPorEstado('EN_REVISION').subscribe({ next: p => this.facturasRevision.set(p.totalElementos), error: () => undefined });
    }
  }

  /** @param codigo medio de pago; color del punto del chip */
  protected colorMedio(codigo: string | undefined): string {
    return COLORES_MEDIO[codigo ?? ''] ?? '#a8a8a8';
  }

  /** @param periodo año-mes (2026-11); nombre corto del mes */
  protected nombreMes(periodo: string | undefined): string {
    if (!periodo) {
      return '';
    }
    const [anio, mes] = periodo.split('-');
    return `${MESES[Number(mes) - 1]}${mes === '01' ? ' ' + anio.slice(2) : ''}`;
  }

  /**
   * @param valor cifra de una lista
   * @param lista cifras de la misma lista
   * @return ancho de la barra en % respecto al mayor (solo dibujo)
   */
  protected ancho(valor: number | string | undefined, lista: (number | string | undefined)[]): number {
    const max = Math.max(1, ...lista.map(v => Number(v ?? 0)));
    return (Number(valor ?? 0) / max) * 100;
  }

  /** @param c clase; cuántos productos tiene */
  protected cuenta(c: ClaseRotacion): number {
    return Number(this.datos()?.productosPorClase?.[c] ?? 0);
  }

  /** @param c clase; parte de la barra en % (solo dibujo) */
  protected parte(c: ClaseRotacion): number {
    return this.totalClases() ? (this.cuenta(c) / this.totalClases()) * 100 : 0;
  }

  /** @param c clase; texto */
  protected textoClase(c: ClaseRotacion): string {
    return CLASES[c].texto;
  }

  /** @param c clase; color */
  protected tonoClase(c: ClaseRotacion): string {
    return CLASES[c].tono;
  }

  /** @param e estado de reabastecimiento; texto y color */
  protected estado(e: string | undefined): { texto: string; tono: string } {
    return e && e in ESTADOS ? ESTADOS[e as keyof typeof ESTADOS] : { texto: '—', tono: 'gris' };
  }

  /** @param lista items con total; cifras para calcular el ancho */
  protected totales(lista: { total?: number | string }[] | undefined): (number | string | undefined)[] {
    return (lista ?? []).map(i => i.total);
  }

  /** @param lista items con salidas; cifras para calcular el ancho */
  protected salidas(lista: { salidas?: number | string }[] | undefined): (number | string | undefined)[] {
    return (lista ?? []).map(i => i.salidas);
  }

  /** @param lista items con valor; cifras para calcular el ancho */
  protected valores(lista: { valorStock?: number | string | null }[] | undefined): (number | string | undefined)[] {
    return (lista ?? []).map(i => i.valorStock ?? 0);
  }
}
