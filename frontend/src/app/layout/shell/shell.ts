import { NgTemplateOutlet } from '@angular/common';
import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, DestroyRef, ElementRef, HostListener, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';

import { Notificacion, Proveedor, SedeDueno } from '../../core/api/modelos';
import { FechaPipe, iniciales } from '../../core/formato/formato';
import { Estado, nombreRol } from '../../core/formato/etiquetas';
import { mensajeError } from '../../core/http/api';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { SeccionMenu, seccionDeRuta, seccionesVisibles } from '../../core/navegacion/menu';
import { ComprasService } from '../../core/servicios/compras.service';
import { InventarioService } from '../../core/servicios/inventario.service';
import { NotificacionesService } from '../../core/servicios/notificaciones.service';
import { ReportesService } from '../../core/servicios/reportes.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { conPermiso } from '../../core/sesion/acceso';

/** Clave de {@code localStorage} con las categorías del menú que el usuario dejó abiertas. */
const CLAVE_ABIERTAS = 'sc.menu.abiertas';
/** Clave de {@code localStorage} que recuerda si el usuario dejó el menú fijo abierto. */
const CLAVE_FIJO = 'sc.menu.fijo';

/** Marco de la empresa: menú lateral según roles y módulos, buscador, notificaciones y usuario. */
@Component({
  selector: 'sc-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, FormsModule, MatMenuModule, MatTooltipModule, FechaPipe, NgTemplateOutlet, VentanaVidrio, Estado],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell implements OnInit {
  protected readonly sesion = inject(SesionService);
  protected readonly notificaciones = inject(NotificacionesService);
  private readonly compras = inject(ComprasService);
  private readonly inventario = inject(InventarioService);
  private readonly reportes = inject(ReportesService);
  private readonly router = inject(Router);
  private readonly destruir = inject(DestroyRef);

  /** Pantalla angosta: el menú se vuelve un panel que se abre con el botón. */
  protected readonly movil = toSignal(inject(BreakpointObserver).observe('(max-width: 1023px)').pipe(map(r => r.matches)), { initialValue: false });
  protected readonly menuAbierto = signal(false);
  /** El riel de íconos (con su panel de módulos) es el menú de escritorio; en celular es el cajón con nombres. */
  protected readonly modoRiel = computed(() => !this.movil());
  protected readonly busqueda = signal('');
  protected readonly recientes = signal<Notificacion[]>([]);
  protected readonly contadores = signal<Record<string, number>>({});
  /** Proveedores que se registraron y esperan que alguien los acepte o rechace. */
  protected readonly pendientes = signal<Proveedor[]>([]);
  protected readonly rechazando = signal<number | null>(null);
  protected readonly motivo = signal('');
  protected readonly errorDecision = signal('');
  /** Lo que muestra la campana: avisos sin leer más decisiones pendientes. */
  protected readonly totalAvisos = computed(() => this.notificaciones.noLeidas() + this.pendientes().length);

  /** Secciones con solo las opciones que el rol del usuario puede usar. */
  protected readonly secciones = computed(() => seccionesVisibles(r => this.sesion.tieneRol(r), m => this.sesion.tieneModulo(m)));

  /** Dirección de la pantalla actual; se actualiza en cada navegación. */
  private readonly url = signal(this.router.url);
  /** Categoría de la pantalla actual, para la fila de pestañas (spec 014); {@code null} en Inicio o fuera del menú. */
  protected readonly categoriaActual = computed(() => seccionDeRuta(this.secciones(), this.url()));

  /** Categoría del menú lateral que está desplegada: a lo sumo una (spec 017, reemplaza las varias de la 013). */
  protected readonly abiertas = signal<ReadonlySet<string>>(this.leerAbiertas());
  /** Al bajar, la fila de pestañas queda pegada arriba en una versión más delgada (spec 017). */
  protected readonly pestanasCompactas = signal(false);
  private readonly anclaPestanas = viewChild<ElementRef<HTMLElement>>('anclaPestanas');
  /** Fila deslizable de pestañas: una sola línea que se mueve de lado cuando no caben todas. */
  private readonly pistaPestanas = viewChild<ElementRef<HTMLElement>>('pistaPestanas');
  /** Hay pestañas escondidas a la izquierda (muestra la flecha y el desvanecido de ese lado). */
  protected readonly hayPestanasIzq = signal(false);
  /** Hay pestañas escondidas a la derecha (muestra la flecha y el desvanecido de ese lado). */
  protected readonly hayPestanasDer = signal(false);

  /** Revisa si la fila de pestañas tiene contenido escondido a cada lado. */
  protected medirPestanas(): void {
    const el = this.pistaPestanas()?.nativeElement;
    const izq = !!el && el.scrollLeft > 2;
    const der = !!el && el.scrollLeft + el.clientWidth < el.scrollWidth - 2;
    if (izq !== this.hayPestanasIzq()) this.hayPestanasIzq.set(izq);
    if (der !== this.hayPestanasDer()) this.hayPestanasDer.set(der);
  }

  /** @param sentido -1 hacia la izquierda, 1 hacia la derecha: mueve la fila casi un ancho visible */
  protected desplazarPestanas(sentido: -1 | 1): void {
    const el = this.pistaPestanas()?.nativeElement;
    el?.scrollBy?.({ left: sentido * el.clientWidth * 0.7, behavior: 'smooth' });
  }

  /**
   * Con el cursor sobre la fila, la rueda vertical la mueve de lado; si la fila ya llegó a ese extremo, la página baja
   * normalmente.
   *
   * @param e evento de la rueda del mouse
   */
  protected ruedaPestanas(e: WheelEvent): void {
    const el = this.pistaPestanas()?.nativeElement;
    if (!el || el.scrollWidth <= el.clientWidth || Math.abs(e.deltaX) >= Math.abs(e.deltaY)) {
      return;
    }
    const puede = e.deltaY > 0 ? el.scrollLeft + el.clientWidth < el.scrollWidth - 1 : el.scrollLeft > 0;
    if (puede) {
      el.scrollLeft += e.deltaY;
      e.preventDefault();
    }
  }

  /** Al cambiar de pantalla: lleva la pestaña activa a la vista y recalcula las flechas. */
  private acomodarPestanas(): void {
    setTimeout(() => {
      const activa = this.pistaPestanas()?.nativeElement.querySelector<HTMLElement>('.pestana.activa');
      activa?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' });
      this.medirPestanas();
    });
  }

  /** Al cambiar el tamaño de la ventana cambia cuántas pestañas caben. */
  @HostListener('window:resize')
  protected alRedimensionar(): void {
    this.medirPestanas();
  }

  protected readonly iniciales = computed(() => iniciales(this.sesion.usuario()?.nombre));
  protected readonly rolPrincipal = computed(() => {
    const roles = this.sesion.usuario()?.roles ?? [];
    return roles.length ? `${nombreRol(roles[0], this.sesion.esDueno())} · ${roles[0]}` : '';
  });

  /** El dueño con más de una sede ve "Cambiar de sede" y "Tablero de mis sedes" (spec 065). */
  protected readonly variasSedes = computed(() => this.sesion.esDueno() && this.sesion.sedes().length > 1);
  /** Ventana con la lista de sedes del dueño. */
  protected readonly eligiendoSede = signal(false);
  /** Sede a la que se está pasando (bloquea los demás botones). */
  protected readonly cambiandoSede = signal<number | null>(null);
  protected readonly errorSede = signal<string | null>(null);

  /** Abre la lista de sedes del dueño. */
  protected abrirSedes(): void {
    this.errorSede.set(null);
    this.cerrarPanel();
    this.eligiendoSede.set(true);
  }

  /**
   * Pasa a otra sede sin pedir la clave y abre su inicio; si ya está en el inicio lo vuelve a crear para que lea los datos
   * de la sede nueva.
   *
   * @param s sede elegida (no la actual)
   */
  protected cambiarSede(s: SedeDueno): void {
    if (s.id === undefined || s.id === this.sesion.empresa()?.id) {
      return;
    }
    this.cambiandoSede.set(s.id);
    this.errorSede.set(null);
    this.sesion.cambiarSede(s.id).subscribe({
      next: () => {
        this.cambiandoSede.set(null);
        this.eligiendoSede.set(false);
        const recargar = this.router.url.startsWith('/app/inicio');
        const destino = () => void this.router.navigateByUrl('/app/inicio');
        if (recargar) {
          void this.router.navigateByUrl('/app/perfil', { skipLocationChange: true }).then(destino);
        } else {
          destino();
        }
      },
      error: e => {
        this.cambiandoSede.set(null);
        this.errorSede.set(mensajeError(e));
      },
    });
  }

  ngOnInit(): void {
    this.router.events.pipe(filter(e => e instanceof NavigationEnd), takeUntilDestroyed(this.destruir))
      .subscribe(e => {
        const url = (e as NavigationEnd).urlAfterRedirects;
        this.menuAbierto.set(false);
        this.cerrarPanel();
        this.url.set(url);
        this.abrirLaDe(url);
        this.acomodarPestanas();
      });
    this.abrirLaDe(this.router.url);
    this.acomodarPestanas();
    this.destruir.onDestroy(() => this.cancelarCierrePanel());
    this.notificaciones.contar();
    this.cargarContadores();
    this.cargarPendientes();
  }

  /** Panel desplegable con todos los módulos, que se abre al pasar el cursor por el riel o al enfocar el logo. */
  protected readonly panelAbierto = signal(false);
  /**
   * Menú fijo: el panel queda abierto y corre el contenido (no se esconde al quitar el cursor ni al navegar). Se recuerda
   * en este navegador.
   */
  protected readonly fijo = signal(this.leerFijo());
  /** El panel se ve si está fijo o si el cursor (o el foco) lo abrió; abierto por el cursor flota sobre el contenido. */
  protected readonly panelVisible = computed(() => this.fijo() || this.panelAbierto());

  /** Fija el menú abierto o lo suelta; al soltarlo sigue abierto hasta que el cursor salga. */
  protected alternarFijo(): void {
    const fijo = !this.fijo();
    this.fijo.set(fijo);
    this.panelAbierto.set(!fijo);
    try {
      if (fijo) {
        localStorage.setItem(CLAVE_FIJO, '1');
      } else {
        localStorage.removeItem(CLAVE_FIJO);
      }
    } catch {
      // sin almacenamiento: se pierde solo el recuerdo entre visitas
    }
  }

  /** @return {@code true} si el usuario dejó el menú fijo en este navegador */
  private leerFijo(): boolean {
    try {
      return localStorage.getItem(CLAVE_FIJO) === '1';
    } catch {
      return false;
    }
  }
  private temporizadorPanel: ReturnType<typeof setTimeout> | null = null;

  /** Abre el panel de módulos de inmediato y cancela un cierre pendiente. */
  protected abrirPanel(): void {
    this.cancelarCierrePanel();
    this.panelAbierto.set(true);
  }

  /** Cancela el cierre pendiente: el cursor sigue sobre el riel o el panel. */
  protected mantenerPanel(): void {
    this.cancelarCierrePanel();
  }

  /** Programa el cierre del panel con un pequeño retraso para que no parpadee al cruzar del riel al panel. */
  protected soltarPanel(): void {
    this.cancelarCierrePanel();
    this.temporizadorPanel = setTimeout(() => {
      this.temporizadorPanel = null;
      this.panelAbierto.set(false);
    }, Shell.RETRASO_CIERRE_PANEL);
  }

  /**
   * Cierra el panel cuando el foco sale del riel y del panel.
   *
   * @param evento pérdida de foco; {@code relatedTarget} es el elemento que lo recibe
   */
  protected alPerderFoco(evento: FocusEvent): void {
    const destino = evento.relatedTarget as Element | null;
    if (!destino?.closest?.('.lateral, .panel-modulos')) {
      this.soltarPanel();
    }
  }

  /** Cierra el panel de inmediato (al elegir una pantalla o con Escape). */
  @HostListener('document:keydown.escape')
  protected cerrarPanel(): void {
    this.cancelarCierrePanel();
    this.panelAbierto.set(false);
  }

  private cancelarCierrePanel(): void {
    if (this.temporizadorPanel !== null) {
      clearTimeout(this.temporizadorPanel);
      this.temporizadorPanel = null;
    }
  }

  /** Milisegundos que espera el panel antes de cerrarse al salir el cursor. */
  private static readonly RETRASO_CIERRE_PANEL = 250;

  /**
   * @param seccion categoría del menú
   * @return su ícono; Inicio (sin ícono propio) usa el de su única pantalla
   */
  protected iconoDe(seccion: SeccionMenu): string {
    return seccion.icono ?? seccion.opciones[0]?.icono ?? 'home';
  }

  /**
   * @param seccion categoría del menú
   * @return pantalla a la que lleva su ícono en el riel: la primera de la categoría
   */
  protected destinoDe(seccion: SeccionMenu): string {
    return seccion.opciones[0].ruta;
  }

  /**
   * @param seccion categoría del menú
   * @return {@code true} si es la categoría de la pantalla actual (Inicio, sin título, cuando se está en el inicio)
   */
  protected categoriaActiva(seccion: SeccionMenu): boolean {
    return seccion.titulo ? this.categoriaActual() === seccion : this.url().startsWith('/app/inicio');
  }

  /**
   * Despliega o recoge una categoría del menú y lo recuerda en este navegador.
   *
   * @param titulo nombre de la categoría
   */
  protected alternar(titulo: string): void {
    // spec 017: abrir una categoría recoge la que estaba abierta
    this.abiertas.set(this.abiertas().has(titulo) ? new Set() : new Set([titulo]));
    this.guardarAbiertas();
  }

  /**
   * Marca las pestañas como compactas cuando su lugar original ya salió por arriba de la pantalla.
   *
   * <p>Con histéresis: pasan a compactas cuando el ancla salió más de {@link Shell.ENTRAR_COMPACTA} px y vuelven a la
   * versión normal solo cuando el ancla vuelve a verse ({@code top >= 0}). La versión compacta es unos 16 px más baja;
   * sin ese margen, en una página corta desplazada hasta el fondo, encoger la fila acorta la página, el navegador sube
   * el desplazamiento, el ancla vuelve a verse y la fila crece otra vez, en un bucle que nunca deja quieto el contenido
   * (lo encontró el e2e `venta-completa`: el botón "Anular (pide PIN)" no se estabilizaba).
   */
  @HostListener('window:scroll')
  protected alBajar(): void {
    const ancla = this.anclaPestanas()?.nativeElement;
    if (!ancla) {
      if (this.pestanasCompactas()) {
        this.pestanasCompactas.set(false);
      }
      return;
    }
    const top = ancla.getBoundingClientRect().top;
    if (!this.pestanasCompactas() && top < Shell.ENTRAR_COMPACTA) {
      this.pestanasCompactas.set(true);
    } else if (this.pestanasCompactas() && top >= 0) {
      this.pestanasCompactas.set(false);
    }
  }

  /** Cuánto debe salir el ancla por arriba (px) para pasar a compactas: el doble de lo que se encoge la fila. */
  private static readonly ENTRAR_COMPACTA = -32;

  /**
   * @param seccion categoría del menú
   * @return {@code true} si está desplegada; la sección sin título (Inicio) siempre lo está
   */
  protected abierta(seccion: SeccionMenu): boolean {
    return !seccion.titulo || this.abiertas().has(seccion.titulo);
  }

  /**
   * @param seccion categoría del menú
   * @return suma de los contadores de sus opciones, para verla con la categoría recogida
   */
  protected contadorDe(seccion: SeccionMenu): number {
    const c = this.contadores();
    return seccion.opciones.reduce((total, o) => total + (o.contador ? c[o.contador] ?? 0 : 0), 0);
  }

  /**
   * Deja abierta solo la categoría que contiene la pantalla actual ({@link seccionDeRuta}); cierra las demás (spec 017).
   *
   * @param url dirección actual
   */
  private abrirLaDe(url: string): void {
    const titulo = seccionDeRuta(this.secciones(), url)?.titulo;
    // spec 017: al navegar queda abierta solo la categoría de la pantalla actual
    if (titulo && !(this.abiertas().size === 1 && this.abiertas().has(titulo))) {
      this.abiertas.set(new Set([titulo]));
    }
  }

  /** @return categorías guardadas en este navegador (vacío si no hay o no se puede leer) */
  private leerAbiertas(): ReadonlySet<string> {
    try {
      const guardado = JSON.parse(localStorage.getItem(CLAVE_ABIERTAS) ?? '[]');
      const titulos = Array.isArray(guardado) ? guardado.filter((x): x is string => typeof x === 'string') : [];
      return new Set(titulos.slice(0, 1));
    } catch {
      return new Set();
    }
  }

  /** Guarda las categorías abiertas; si el navegador no deja guardar, el menú sigue funcionando. */
  private guardarAbiertas(): void {
    try {
      localStorage.setItem(CLAVE_ABIERTAS, JSON.stringify([...this.abiertas()]));
    } catch {
      // sin almacenamiento: se pierde solo el recuerdo entre visitas
    }
  }

  /** Busca por consecutivo: OC-…, SOL-… o RFQ-… abre el listado filtrado. */
  protected buscar(): void {
    const texto = this.busqueda().trim();
    if (!texto) {
      return;
    }
    const t = texto.toUpperCase();
    const ruta = t.startsWith('SOL') ? '/app/solicitudes' : t.startsWith('RFQ') ? '/app/cotizaciones' : '/app/ordenes';
    void this.router.navigate([ruta], { queryParams: { texto } });
    this.busqueda.set('');
  }

  /** Pantalla a la que lleva cada aviso (si la hay). */
  protected rutaDe(n: Notificacion): string | undefined {
    switch (n.evento) {
      case 'PROVEEDOR_PENDIENTE': return '/app/proveedores';
      case 'COTIZACION_RECIBIDA': case 'RFQ_CERRADA': case 'EXTRACCION_REQUIERE_REVISION': return '/app/cotizaciones';
      case 'ADJUDICACION_PENDIENTE_APROBACION': case 'ADJUDICACION_DECIDIDA': case 'COTIZACION_SELECCIONADA': return '/app/adjudicaciones';
      case 'SOLICITUD_PENDIENTE_APROBACION': case 'SOLICITUD_DECIDIDA': case 'SOLICITUD_APROBADA':
      case 'SOLICITUD_SLA_POR_VENCER': case 'SOLICITUD_ESCALADA': return '/app/solicitudes';
      case 'ORDEN_EMITIDA': case 'ORDEN_ACTUALIZADA': case 'ORDEN_RESPUESTA_PROVEEDOR': case 'ORDEN_DESPACHADA': return '/app/ordenes';
      case 'STOCK_BAJO_MINIMO': return '/app/inventario';
      case 'REABASTECIMIENTO_DIARIO': return '/app/inventario/reabastecimiento';
      case 'STOCK_BAJO_SEDE': return '/app/inventario/reabastecimiento';
      case 'PEDIDO_INTERNO':
      case 'PEDIDO_INTERNO_RESPONDIDO': return '/app/pedidos';
      case 'CATALOGO_ACTUALIZADO': return '/app/catalogos';
      case 'PRECIO_BAJO_COSTO': return '/app/ventas';
      case 'CREDITO_BLOQUEADO': return '/app/cartera';
      case 'ALERTA_CAJERO': return '/app/reportes/ventas';
      case 'INFORME_PEDIDO': case 'INFORME_RECIBIDO': return '/app/informes';
      case 'TURNO_DIFERENCIA': return '/app/caja';
      case 'CUADRE_DESCUADRE': return '/app/reportes/ventas';
      default: return undefined;
    }
  }

  /** Filtro con el que se abre la pantalla de destino del aviso. */
  protected paramsDe(n: Notificacion): Record<string, string> | undefined {
    return n.evento === 'PROVEEDOR_PENDIENTE' ? { estado: 'PENDIENTE' } : undefined;
  }

  /** @param id proveedor pendiente que se quiere rechazar */
  protected pedirMotivo(id: number): void {
    this.motivo.set('');
    this.errorDecision.set('');
    this.rechazando.set(id);
  }

  /** @param id proveedor pendiente que se acepta */
  protected aceptarProveedor(id: number): void {
    this.errorDecision.set('');
    this.reportes.habilitar(id).subscribe({
      next: () => this.quitarPendiente(id),
      error: () => this.errorDecision.set('No se pudo aceptar al proveedor. Inténtalo de nuevo.'),
    });
  }

  /** @param id proveedor pendiente que se rechaza (el motivo queda registrado) */
  protected rechazarProveedor(id: number): void {
    this.errorDecision.set('');
    this.reportes.rechazar(id, this.motivo().trim()).subscribe({
      next: () => this.quitarPendiente(id),
      error: () => this.errorDecision.set('No se pudo rechazar al proveedor. Inténtalo de nuevo.'),
    });
  }

  private quitarPendiente(id: number): void {
    this.pendientes.update(l => l.filter(p => p.id !== id));
    this.rechazando.set(null);
  }

  /** Solo quien administra compras decide sobre proveedores; para el resto no se pide nada. */
  private cargarPendientes(): void {
    if (!this.sesion.tieneRol(conPermiso(['ADMIN_COMPRAS'], 'PROVEEDOR_GESTIONAR')) || !this.sesion.tieneModulo('PROVEEDORES')) {
      return;
    }
    this.reportes.proveedores('PENDIENTE').subscribe({ next: p => this.pendientes.set(p.contenido ?? []), error: () => undefined });
  }

  /** Abre la campana y trae las notificaciones recientes. */
  protected abrirNotificaciones(): void {
    this.cargarPendientes();
    this.notificaciones.recientes().subscribe({ next: p => this.recientes.set(p.contenido ?? []), error: () => undefined });
  }

  protected marcarLeidas(): void {
    this.notificaciones.marcarTodas().subscribe({
      next: () => this.recientes.update(l => l.map(n => ({ ...n, leida: true }))),
      error: () => undefined,
    });
  }

  private cargarContadores(): void {
    if (this.sesion.tieneModulo('COMPRAS')) {
      this.compras.pendientes(1).subscribe({
        next: p => this.contadores.update(c => ({ ...c, solicitudes: p.totalElementos ?? 0 })),
        error: () => undefined,
      });
    }
    if (this.sesion.tieneModulo('INVENTARIO')) {
      this.inventario.alertas().subscribe({
        next: l => this.contadores.update(c => ({ ...c, bajoMinimo: l.length })),
        error: () => undefined,
      });
    }
  }
}
