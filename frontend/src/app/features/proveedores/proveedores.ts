import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { Categoria, Evaluacion, Pagina, Proveedor } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { mensajeError } from '../../core/http/api';
import { FechaPipe, NumeroPipe, PuntajePipe } from '../../core/formato/formato';
import { CalificacionProveedorService } from '../../core/servicios/calificacion-proveedor.service';
import { ConfiguracionService } from '../../core/servicios/configuracion.service';
import { InventarioService } from '../../core/servicios/inventario.service';
import { ReportesService } from '../../core/servicios/reportes.service';
import { SesionService } from '../../core/sesion/sesion.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { conPermiso } from '../../core/sesion/acceso';
import { CalificacionProveedor } from './calificacion-proveedor';
import { ProveedoresRiesgo } from './proveedores-riesgo';

/**
 * Proveedores de la empresa. Spec 031: ya no tienen cuenta; compras los crea (basta el nombre) y les envía un enlace
 * para cotizar. Los que se registraron antes en el portal quedan como historial. Compras puede
 * habilitar, rechazar, suspender (y volver a habilitar), corregir el contacto y las categorías en que cotizan, y ver las
 * calificaciones que han recibido. El score lo calcula el backend al cerrar cada recepción.
 */
@Component({
  selector: 'sc-proveedores',
  imports: [FormsModule, RouterLink, VentanaVidrio, Estado, FechaPipe, NumeroPipe, PuntajePipe, ProveedoresRiesgo, CalificacionProveedor],
  templateUrl: './proveedores.html',
  styleUrl: './proveedores.scss',
})
export class Proveedores implements OnInit {
  private readonly reportes = inject(ReportesService);
  private readonly servicio = inject(ConfiguracionService);
  private readonly inventario = inject(InventarioService);
  private readonly calificacion = inject(CalificacionProveedorService);
  private readonly avisos = inject(Avisos);
  private readonly sesion = inject(SesionService);
  private readonly ruta = inject(ActivatedRoute, { optional: true });

  protected readonly estados = [
    { valor: null, texto: 'Todos' },
    { valor: 'PENDIENTE', texto: 'Por habilitar' },
    { valor: 'HABILITADO', texto: 'Habilitados' },
    { valor: 'SUSPENDIDO', texto: 'Suspendidos' },
    { valor: 'RECHAZADO', texto: 'Rechazados' },
  ];
  protected readonly estado = signal<string | null>(null);
  protected readonly lista = signal<Proveedor[] | null>(null);
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly detalle = signal<Proveedor | null>(null);
  protected readonly trabajando = signal(false);

  // Edición de contacto y categorías
  protected readonly editando = signal(false);
  protected readonly correo = signal('');
  protected readonly telefono = signal('');
  protected readonly direccion = signal('');
  protected readonly categoriaIds = signal<number[]>([]);
  protected readonly todasMarcadas = computed(() => this.categorias().length > 0 && this.categoriaIds().length === this.categorias().length);

  // Cambio de estado con motivo (rechazar o suspender)
  protected readonly motivoPara = signal<'rechazar' | 'suspender' | null>(null);
  protected readonly motivo = signal('');

  // Calificaciones
  protected readonly evaluaciones = signal<Pagina<Evaluacion> | null>(null);
  protected readonly paginaEval = signal(0);

  // Alta corta (spec 026 y 031): solo el nombre es obligatorio
  protected readonly puedeCrear = computed(() => this.sesion.tienePermiso('PROVEEDOR_GESTIONAR') && !this.sesion.soloLectura());
  protected readonly nuevoAbierto = signal(false);
  protected readonly nuevoNombre = signal('');
  protected readonly nuevoNit = signal('');
  protected readonly nuevoCorreo = signal('');
  protected readonly nuevoTelefono = signal('');

  /** Spec 046: la pastilla "Eliminados" lista solo los eliminados, con "Restaurar" en vez de abrir la ficha. */
  protected readonly verEliminados = computed(() => this.estado() === 'ELIMINADOS');
  protected readonly porEliminar = signal<Proveedor | null>(null);
  protected readonly errorEliminar = signal('');

  protected readonly puedeDecidir = computed(() => this.sesion.tieneRol(conPermiso(['ADMIN_COMPRAS'], 'PROVEEDOR_GESTIONAR')) && !this.sesion.soloLectura());

  // Spec 059: pestaña Calificación y marca "en observación"
  protected readonly pestana = signal<'datos' | 'calificacion'>('datos');
  protected readonly quitandoObservacion = signal(false);
  protected readonly motivoObservacion = signal('');
  /** Quitar la marca "en observación" va por permiso (spec 053), no por rol. */
  protected readonly puedeQuitarObservacion = computed(() => this.sesion.tienePermiso('PLAN_MEJORA_GESTIONAR') && !this.sesion.soloLectura());
  /** Ver la calificación (periodos, planes, revisiones) exige poder ver proveedores. */
  protected readonly puedeVerCalificacion = computed(() => this.sesion.tienePermiso('PROVEEDOR_VER'));

  ngOnInit(): void {
    this.inventario.categorias().subscribe({ next: l => this.categorias.set(l), error: () => undefined });
    // Llegar desde un aviso (?estado=PENDIENTE) abre la lista ya filtrada
    const pedido = this.ruta?.snapshot.queryParamMap.get('estado');
    if (pedido && this.estados.some(e => e.valor === pedido)) {
      this.estado.set(pedido);
    }
    this.cargar();
  }

  /** Crea el proveedor (queda habilitado y sin cuenta) y lo abre. */
  protected crear(): void {
    const razonSocial = this.nuevoNombre().trim();
    if (!razonSocial) {
      return;
    }
    this.trabajando.set(true);
    this.inventario.crearProveedor({ razonSocial, nit: this.nuevoNit().trim() || undefined,
      correo: this.nuevoCorreo().trim() || undefined, telefono: this.nuevoTelefono().trim() || undefined,
      categoriaIds: this.categoriaIds().length ? this.categoriaIds() : undefined }).subscribe({
      next: p => {
        this.trabajando.set(false);
        this.nuevoAbierto.set(false);
        this.nuevoNombre.set('');
        this.nuevoNit.set('');
        this.nuevoCorreo.set('');
        this.nuevoTelefono.set('');
        this.categoriaIds.set([]);
        this.avisos.ok(`Proveedor ${p.razonSocial} creado.`);
        this.cargar();
        this.abrir(p);
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param estado estado del proveedor ({@code null} = todos) */
  protected filtrar(estado: string | null): void {
    this.estado.set(estado);
    this.detalle.set(null);
    this.cargar();
  }

  /** Abre la ventana de alta de un proveedor (no alterna: solo abre). */
  protected abrirNuevo(): void {
    this.categoriaIds.set([]);
    this.nuevoAbierto.set(true);
  }

  /** Cierra la ventana de alta (no mientras guarda). */
  protected cerrarNuevo(): void {
    if (!this.trabajando()) {
      this.nuevoAbierto.set(false);
    }
  }

  /** Cierra la ficha del proveedor y descarta una edición o un motivo a medias (no mientras guarda). */
  protected cerrarDetalle(): void {
    if (!this.trabajando()) {
      this.editando.set(false);
      this.cancelarMotivo();
      this.detalle.set(null);
    }
  }

  /** @param p proveedor del detalle; cierra la ficha y abre la ventana de confirmación para eliminarlo (spec 046) */
  protected pedirEliminar(p: Proveedor): void {
    this.cerrarDetalle();
    this.errorEliminar.set('');
    this.porEliminar.set(p);
  }

  /** Cierra la ventana de confirmación (no mientras elimina). */
  protected cancelarEliminar(): void {
    if (!this.trabajando()) {
      this.porEliminar.set(null);
    }
  }

  /** Elimina el proveedor confirmado; si el servidor lo rechaza (409) deja su mensaje en la ventana, abierta. */
  protected confirmarEliminar(): void {
    const p = this.porEliminar();
    if (!p?.id) {
      return;
    }
    this.trabajando.set(true);
    this.errorEliminar.set('');
    this.servicio.eliminarProveedor(p.id).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.porEliminar.set(null);
        this.detalle.set(null);
        this.avisos.ok(`${p.razonSocial} quedó eliminado. Puedes restaurarlo desde "Eliminados".`);
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.errorEliminar.set(mensajeError(e));
      },
    });
  }

  /** @param p proveedor eliminado; lo restaura (si el servidor dice 409 se avisa el motivo) */
  protected restaurar(p: Proveedor): void {
    if (!p.id) {
      return;
    }
    this.servicio.restaurarProveedor(p.id).subscribe({
      next: () => {
        this.avisos.ok(`${p.razonSocial} quedó restaurado.`);
        this.cargar();
      },
      error: e => this.avisos.error(e),
    });
  }

  /** Quita la marca "en observación" con el motivo escrito (el servidor exige de 10 a 300 caracteres). */
  protected quitarObservacion(): void {
    const p = this.detalle();
    const motivo = this.motivoObservacion().trim();
    if (!p?.id) {
      return;
    }
    if (motivo.length < 10) {
      this.avisos.ok('Escribe el motivo (mínimo 10 caracteres).');
      return;
    }
    this.trabajando.set(true);
    this.calificacion.quitarObservacion(p.id, motivo).subscribe({
      next: () => {
        this.quitandoObservacion.set(false);
        this.motivoObservacion.set('');
        this.avisos.ok(`${p.razonSocial} ya no está en observación.`);
        this.refrescarDetalle();
        this.cargar();
        this.trabajando.set(false);
      },
      error: e => this.fallo(e),
    });
  }

  /** Vuelve a pedir la ficha abierta (tras cambiar su observación o su percepción). */
  protected refrescarDetalle(): void {
    const id = this.detalle()?.id;
    if (id) {
      this.servicio.proveedor(id).subscribe({ next: d => this.detalle.set(d), error: e => this.avisos.error(e) });
    }
  }

  /** @param p proveedor de la lista; abre su ficha y sus calificaciones */
  protected abrir(p: Proveedor): void {
    this.editando.set(false);
    this.pestana.set('datos');
    this.quitandoObservacion.set(false);
    this.motivoObservacion.set('');
    this.cancelarMotivo();
    this.evaluaciones.set(null);
    this.servicio.proveedor(p.id!).subscribe({ next: d => this.detalle.set(d), error: e => this.avisos.error(e) });
    this.cargarEvaluaciones(p.id!, 0);
  }

  /** @param id proveedor; @param pagina número de página desde 0 */
  protected cargarEvaluaciones(id: number, pagina: number): void {
    this.paginaEval.set(pagina);
    this.servicio.evaluaciones(id, pagina).subscribe({ next: e => this.evaluaciones.set(e), error: () => this.evaluaciones.set(null) });
  }

  protected habilitar(): void {
    const p = this.detalle();
    if (!p?.id) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.habilitarProveedor(p.id).subscribe({
      next: r => this.terminado(r, `${r.razonSocial} quedó habilitado y ya puede cotizar.`),
      error: e => this.fallo(e),
    });
  }

  /** Rechaza o suspende con el motivo escrito (es obligatorio). */
  protected confirmarMotivo(): void {
    const p = this.detalle();
    const que = this.motivoPara();
    const motivo = this.motivo().trim();
    if (!p?.id || !que) {
      return;
    }
    if (motivo.length < 5) {
      this.avisos.ok('Escribe el motivo (mínimo 5 caracteres).');
      return;
    }
    this.trabajando.set(true);
    const peticion = que === 'rechazar' ? this.reportes.rechazar(p.id, motivo) : this.servicio.suspenderProveedor(p.id, motivo);
    peticion.subscribe({
      next: r => {
        this.cancelarMotivo();
        this.terminado(r, que === 'rechazar' ? `${r.razonSocial} quedó rechazado.` : `${r.razonSocial} quedó suspendido: ya no puede cotizar.`);
      },
      error: e => this.fallo(e),
    });
  }

  protected cancelarMotivo(): void {
    this.motivoPara.set(null);
    this.motivo.set('');
  }

  protected editar(): void {
    const p = this.detalle();
    if (!p) {
      return;
    }
    this.correo.set(p.correoContacto ?? '');
    this.telefono.set(p.telefono ?? '');
    this.direccion.set(p.direccion ?? '');
    this.categoriaIds.set((p.categorias ?? []).map(c => c.id!));
    this.editando.set(true);
  }

  /** @param id categoría; la marca o la desmarca */
  protected alternarCategoria(id: number): void {
    this.categoriaIds.update(l => (l.includes(id) ? l.filter(x => x !== id) : [...l, id]));
  }

  /** Marca todas las categorías activas. */
  protected marcarTodas(): void {
    this.categoriaIds.set(this.categorias().map(c => c.id!));
  }

  /** Desmarca todas para empezar a elegir a mano. */
  protected desmarcarTodas(): void {
    this.categoriaIds.set([]);
  }

  protected guardar(): void {
    const p = this.detalle();
    if (!p?.id) {
      return;
    }
    if (!this.categoriaIds().length) {
      this.avisos.ok('Elige al menos una categoría: de ahí salen las invitaciones a cotizar.');
      return;
    }
    this.trabajando.set(true);
    this.servicio.editarProveedor(p.id, {
      correoContacto: this.correo().trim() || undefined, telefono: this.telefono().trim() || undefined,
      direccion: this.direccion().trim() || undefined, categoriaIds: this.categoriaIds(),
    }).subscribe({
      next: r => {
        this.editando.set(false);
        this.terminado(r, 'Datos del proveedor actualizados.');
      },
      error: e => this.fallo(e),
    });
  }

  private terminado(r: Proveedor, mensaje: string): void {
    this.trabajando.set(false);
    this.detalle.set(r);
    this.avisos.ok(mensaje);
    this.cargar();
  }

  private fallo(e: unknown): void {
    this.trabajando.set(false);
    this.avisos.error(e);
  }

  private cargar(): void {
    this.lista.set(null);
    (this.verEliminados() ? this.reportes.proveedoresEliminados() : this.reportes.proveedores(this.estado())).subscribe({
      next: p => this.lista.set(p.contenido ?? []),
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
  }
}
