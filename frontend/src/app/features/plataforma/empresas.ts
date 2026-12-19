import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import {
  AdminEmpresa, DuenoResumen, EmpresaCrear, EmpresaDetalle, EmpresaEditar, EmpresaPlataforma, EstadoSuscripcion, ModuloPlataforma, PagoSuscripcion,
  RestablecerDueno, SedeNueva, SuscripcionEmpresa,
} from '../../core/api/modelos';
import { mensajeError } from '../../core/http/api';
import { Estado, etiqueta } from '../../core/formato/etiquetas';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { PlataformaService } from '../../core/servicios/plataforma.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { coincideCon, EmpresaFormulario, EmpresaFormularioSalida } from './empresa-formulario';
import { RegistroPago } from './registro-pago';
import { RestablecerDuenoVentana } from './restablecer-dueno';

/** Clave fuerte de quien administra la empresa (la misma regla del backend: 12 a 72, mayúscula, minúscula, número y símbolo). */
const CLAVE_FUERTE = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{12,72}$/;

/** Pestañas de la ventana de detalle de una empresa. */
type PestanaEmpresa = 'datos' | 'suscripcion' | 'modulos' | 'grupo';

/**
 * Vista 9 · Consola del dueño: empresas clientes, sus módulos y el estado de la suscripción. Desde la spec 024 no hay
 * planes: al crear la empresa se marcan sus módulos y luego se prenden o apagan uno por uno. Desde la spec 060 el alta
 * y la edición usan el formulario reutilizable, el detalle muestra todos los datos (con "Creada el" y la prueba), se
 * puede restablecer la clave del administrador y agregar una sede (otra empresa del mismo grupo).
 * La lista ocupa todo el ancho; el detalle se abre en una ventana de vidrio con pestañas (Datos, Suscripción y pagos,
 * Módulos, Grupo y sedes) y los formularios van dentro de ella. No muestra datos de compra de ninguna empresa. Las fechas las calcula el servidor; aquí solo se muestran.
 */
@Component({
  selector: 'sc-empresas',
  imports: [FormsModule, ReactiveFormsModule, RouterLink, Estado, FechaPipe, PesosPipe, VentanaVidrio, EmpresaFormulario, RegistroPago, RestablecerDuenoVentana],
  templateUrl: './empresas.html',
  styleUrl: './empresas.scss',
})
export class Empresas implements OnInit {
  private readonly servicio = inject(PlataformaService);
  private readonly avisos = inject(Avisos);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly empresas = signal<EmpresaPlataforma[] | null>(null);
  protected readonly detalle = signal<EmpresaDetalle | null>(null);
  protected readonly cambios = signal<Record<string, boolean>>({});
  /** Spec 024: catálogo de módulos para el panel del alta y de la sede. */
  protected readonly catalogo = signal<ModuloPlataforma[]>([]);
  /** Formulario de alta abierto. */
  protected readonly creando = signal(false);
  /** Spec 060: la tarjeta de detalle muestra el formulario de edición. */
  protected readonly editando = signal(false);
  /** Spec 060: formulario de "Agregar sede" abierto. */
  protected readonly agregandoSede = signal(false);
  /** Spec 060: el servidor falló al agregar la sede; se muestra el mensaje con el enlace a Grupos. */
  protected readonly errorSede = signal<string | null>(null);
  /** Spec 060: formulario de ajuste de la prueba abierto. */
  protected readonly ajustando = signal(false);
  /** Spec 060: ventana de restablecer la clave del administrador abierta. */
  protected readonly restableciendo = signal(false);
  /** Spec 065: dueño al que se le restablece la clave (ventana abierta). */
  protected readonly restableciendoDueno = signal<DuenoResumen | null>(null);
  /** Spec 065: error del servidor dentro de la ventana de restablecer la clave del dueño. */
  protected readonly errorDueno = signal<string | null>(null);
  protected readonly verClaveNueva = signal(false);
  protected readonly trabajando = signal(false);
  protected readonly etiqueta = etiqueta;
  /** Spec 061: suscripción de la empresa abierta (vencimiento, situación y días los calcula el servidor). */
  protected readonly suscripcion = signal<SuscripcionEmpresa | null>(null);
  /** Spec 061: historial de pagos de suscripción de la empresa abierta. */
  protected readonly historial = signal<PagoSuscripcion[]>([]);
  /** Pagos por página del historial (solo cómo se muestran; el servidor entrega la lista completa). */
  protected readonly pagosPorPagina = 8;
  /** Página del historial que se ve (empieza en 0). */
  protected readonly paginaHistorial = signal(0);
  /** Total de páginas del historial (al menos 1). */
  protected readonly totalPaginasHistorial = computed(() => Math.max(1, Math.ceil(this.historial().length / this.pagosPorPagina)));
  /** Pagos de la página que se ve. */
  protected readonly historialPagina = computed(() => {
    const desde = Math.min(this.paginaHistorial(), this.totalPaginasHistorial() - 1) * this.pagosPorPagina;
    return this.historial().slice(desde, desde + this.pagosPorPagina);
  });
  /** Spec 061: ventana de "Fijar vencimiento" abierta. */
  protected readonly fijando = signal(false);
  /** Diálogo de "Registrar pago" abierto encima de la ficha. */
  protected readonly registrandoPago = signal(false);
  protected readonly busqueda = signal('');
  /** Ventana flotante con el detalle de la empresa abierta. */
  protected readonly abierta = signal(false);
  /** Pestañas de la ventana de detalle. */
  protected readonly pestanas: readonly { id: PestanaEmpresa; titulo: string }[] = [
    { id: 'datos', titulo: 'Datos' }, { id: 'suscripcion', titulo: 'Suscripción y pagos' },
    { id: 'modulos', titulo: 'Módulos' }, { id: 'grupo', titulo: 'Grupo y sedes' },
  ];
  /** Pestaña a la vista. */
  protected readonly pestana = signal<PestanaEmpresa>('datos');

  protected readonly filtradas = computed(() => {
    const t = this.busqueda().trim().toLowerCase();
    return (this.empresas() ?? []).filter(e => !t || [e.razonSocial, e.nombreComercial, e.nit, e.subdominio].some(x => x?.toLowerCase().includes(t)));
  });
  protected readonly conteo = computed(() => {
    const l = this.empresas() ?? [];
    const de = (e: EstadoSuscripcion) => l.filter(x => x.estado === e).length;
    return { activas: de('ACTIVA'), prueba: de('PRUEBA'), mora: de('MOROSA'), suspendidas: de('SUSPENDIDA') };
  });
  protected readonly hayCambios = computed(() => Object.keys(this.cambios()).length > 0);

  /** Spec 060: inicio y días de la prueba (el fin lo calcula el servidor). */
  protected readonly pruebaForm = this.fb.group({
    inicioPeriodo: ['', Validators.required],
    diasPrueba: [15, [Validators.required, Validators.min(1), Validators.max(90)]],
  });
  /** Spec 061: nueva fecha de vencimiento y su motivo (la fecha se escribe, no se calcula aquí). */
  protected readonly vencimientoForm = this.fb.group({
    venceEn: ['', Validators.required],
    motivo: ['', [Validators.required, Validators.maxLength(500)]],
  });
  /** Spec 060: clave nueva del administrador; la confirmación se compara aquí solo como ayuda. */
  protected readonly claveForm = this.fb.group({
    correo: ['', [Validators.required, Validators.email]],
    passwordNueva: ['', [Validators.required, Validators.pattern(CLAVE_FUERTE)]],
    passwordConfirmacion: ['', [Validators.required, coincideCon('passwordNueva', false)]],
    reiniciarMfa: [false],
  });

  ngOnInit(): void {
    this.cargar();
    // spec 064: "Ver ficha" de Grupos llega con ?empresa={id} y abre ese detalle al cargar
    const pedida = Number(this.ruta.snapshot.queryParamMap.get('empresa'));
    if (Number.isInteger(pedida) && pedida > 0) {
      this.abrirPorId(pedida);
    }
    this.servicio.modulos().subscribe({ next: l => this.catalogo.set(l), error: () => undefined });
  }

  /** @param e empresa de la tabla */
  protected abrir(e: EmpresaPlataforma): void {
    this.abrirPorId(e.id!);
  }

  /** @param id empresa que pasa a verse en el detalle (también la usan los enlaces de "Grupo y sedes") */
  protected abrirPorId(id: number): void {
    this.servicio.empresa(id).subscribe({ next: d => this.mostrar(d), error: err => this.avisos.error(err) });
  }

  /** Cierra la ventana de detalle y descarta lo que quedó a medias. */
  protected cerrarDetalle(): void {
    // spec 064: si la ficha se abrió con ?empresa={id} (desde Grupos), se quita de la dirección al cerrarla
    if (this.ruta.snapshot.queryParamMap.has('empresa')) {
      void this.router.navigate([], { queryParams: { empresa: null }, queryParamsHandling: 'merge', replaceUrl: true });
    }
    this.abierta.set(false);
    this.editando.set(false);
    this.ajustando.set(false);
    this.agregandoSede.set(false);
    this.cambios.set({});
  }

  /** @param e tecla en la lista de pestañas: flechas, Inicio y Fin mueven la selección (patrón WAI-ARIA) */
  protected teclaPestana(e: KeyboardEvent): void {
    const ids = this.pestanas.map(p => p.id);
    const i = ids.indexOf(this.pestana());
    const destino = e.key === 'ArrowRight' ? (i + 1) % ids.length : e.key === 'ArrowLeft' ? (i - 1 + ids.length) % ids.length
      : e.key === 'Home' ? 0 : e.key === 'End' ? ids.length - 1 : -1;
    if (destino < 0) {
      return;
    }
    e.preventDefault();
    this.pestana.set(ids[destino]!);
    document.getElementById('tab-' + ids[destino])?.focus();
  }

  /** @param codigo módulo; estado que se verá (con el cambio pendiente, si hay) */
  protected activo(codigo: string, actual: boolean | undefined): boolean {
    return this.cambios()[codigo] ?? !!actual;
  }

  /** @param codigo módulo; @param actual estado guardado */
  protected alternar(codigo: string, actual: boolean | undefined): void {
    this.cambios.update(c => {
      const nuevo = { ...c };
      const destino = !(c[codigo] ?? !!actual);
      if (destino === !!actual) {
        delete nuevo[codigo];
      } else {
        nuevo[codigo] = destino;
      }
      return nuevo;
    });
  }

  protected guardarModulos(): void {
    const d = this.detalle();
    const id = d?.empresa?.id;
    const pendientes = Object.entries(this.cambios());
    if (!id || !pendientes.length) {
      return;
    }
    this.trabajando.set(true);
    let ultimo: EmpresaDetalle | null = null;
    const siguiente = (i: number): void => {
      if (i >= pendientes.length) {
        this.trabajando.set(false);
        this.cambios.set({});
        if (ultimo) {
          this.detalle.set(ultimo);
        }
        this.avisos.ok('Módulos guardados. Queda en la auditoría global.');
        return;
      }
      const [modulo, habilitado] = pendientes[i]!;
      this.servicio.modulo(id, modulo, habilitado).subscribe({
        next: r => {
          ultimo = r;
          siguiente(i + 1);
        },
        error: e => {
          this.trabajando.set(false);
          this.avisos.error(e);
        },
      });
    };
    siguiente(0);
  }

  /** @param estado nuevo estado de la suscripción */
  protected cambiarEstado(estado: EstadoSuscripcion): void {
    const e = this.detalle()?.empresa;
    if (!e?.id) {
      return;
    }
    const motivo = window.prompt(estado === 'SUSPENDIDA' ? 'Motivo de la suspensión (corta el acceso de todos sus usuarios):' : 'Motivo del cambio:');
    if (!motivo?.trim()) {
      return;
    }
    this.servicio.estado(e.id, estado, motivo.trim()).subscribe({
      next: d => {
        this.detalle.set(d);
        this.avisos.ok(`${d.empresa?.razonSocial}: ${estado === 'SUSPENDIDA' ? 'suspendida' : 'actualizada'}.`);
        this.cargar();
      },
      error: err => this.avisos.error(err),
    });
  }

  /** @returns códigos de los módulos activos de la empresa abierta (se precargan en una sede nueva) */
  protected modulosActivos(): string[] {
    return (this.detalle()?.modulos ?? []).filter(m => m.activo).map(m => m.codigo!);
  }

  /** @returns valores de la empresa abierta para precargar el formulario de edición */
  protected datosDeLaEmpresa(): Record<string, string | number | null | undefined> {
    return { ...(this.detalle()?.empresa ?? {}) } as Record<string, string | number | null | undefined>;
  }

  /** @returns valores para una sede nueva: razón social, NIT y correo de la origen; nombre comercial y dirección vacíos */
  protected datosParaSede(): Record<string, string | number | null | undefined> {
    const e = this.detalle()?.empresa;
    return { razonSocial: e?.razonSocial, nit: e?.nit, correoEmpresa: e?.correoEmpresa, nombreComercial: '' };
  }

  /** @returns administradores que se pueden elegir al restablecer (todos los que lleguen en el detalle) */
  protected administradores(): AdminEmpresa[] {
    const d = this.detalle();
    return d?.administradores?.length ? d.administradores : d?.administrador ? [d.administrador] : [];
  }

  /** @param s lo que entrega el formulario de alta */
  protected crear(s: EmpresaFormularioSalida): void {
    this.trabajando.set(true);
    // spec 024: sin plan; los módulos marcados son los que la empresa puede usar
    this.servicio.crear(s.datos as EmpresaCrear).subscribe({
      next: d => {
        this.trabajando.set(false);
        this.creando.set(false);
        this.mostrar(d);
        this.avisos.ok(`Empresa ${d.empresa?.nombreComercial ?? d.empresa?.razonSocial} creada con su dueño.`);
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param s lo que entrega el formulario de edición */
  protected editar(s: EmpresaFormularioSalida): void {
    const id = this.detalle()?.empresa?.id;
    if (!id) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.editar(id, s.datos as EmpresaEditar).subscribe({
      next: d => {
        this.trabajando.set(false);
        this.editando.set(false);
        this.detalle.set(d);
        this.avisos.ok('Datos de la empresa actualizados.');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Abre el ajuste de la prueba con lo que hoy tiene la empresa. */
  protected abrirAjuste(): void {
    const e = this.detalle()?.empresa;
    this.pruebaForm.reset({ inicioPeriodo: e?.inicioPeriodo ?? '', diasPrueba: e?.diasPrueba ?? 15 });
    this.ajustando.set(true);
  }

  /** Guarda el inicio y los días; el servidor calcula el fin de la prueba. */
  protected ajustarPrueba(): void {
    const id = this.detalle()?.empresa?.id;
    if (!id) {
      return;
    }
    if (this.pruebaForm.invalid) {
      this.pruebaForm.markAllAsTouched();
      return;
    }
    this.trabajando.set(true);
    this.servicio.ajustarPrueba(id, this.pruebaForm.getRawValue()).subscribe({
      next: d => {
        this.trabajando.set(false);
        this.ajustando.set(false);
        this.detalle.set(d);
        this.avisos.ok('Prueba ajustada.');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Abre la ventana para restablecer la clave de un administrador de la empresa. */
  protected abrirRestablecer(): void {
    this.claveForm.reset({
      correo: this.administradores()[0]?.correo ?? '', passwordNueva: '', passwordConfirmacion: '', reiniciarMfa: false,
    });
    this.verClaveNueva.set(false);
    this.restableciendo.set(true);
  }

  /** Restablece la clave; la clave no se vuelve a mostrar. */
  protected restablecer(): void {
    const id = this.detalle()?.empresa?.id;
    if (!id) {
      return;
    }
    if (this.claveForm.invalid) {
      this.claveForm.markAllAsTouched();
      return;
    }
    this.trabajando.set(true);
    this.servicio.restablecerAdmin(id, this.claveForm.getRawValue()).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.restableciendo.set(false);
        this.claveForm.reset();
        this.avisos.ok('Clave restablecida. Díselo al administrador por un medio seguro.');
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param s lo que entrega el formulario de la sede nueva (solo los datos de la sede; entran los dueños del grupo) */
  protected agregarSede(s: EmpresaFormularioSalida): void {
    const id = this.detalle()?.empresa?.id;
    if (!id) {
      return;
    }
    this.trabajando.set(true);
    this.errorSede.set(null);
    this.servicio.agregarSede(id, s.datos as SedeNueva).subscribe({
      next: r => {
        this.trabajando.set(false);
        this.agregandoSede.set(false);
        if (r.sede) {
          this.mostrar(r.sede);
        }
        this.avisos.ok('Sede agregada.');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        if (e?.error?.codigo === 'SIN_DUENO') {
          // no se creó nada: se avisa arriba, sin el texto de "pudo quedar a medias"
          this.avisos.error(e);
        } else {
          this.errorSede.set(mensajeError(e));
        }
      },
    });
  }

  /** @param d dueño del grupo de la empresa abierta al que se le restablece la clave (abre la ventana) */
  protected abrirRestablecerDueno(d: DuenoResumen): void {
    this.errorDueno.set(null);
    this.restableciendoDueno.set(d);
  }

  /**
   * Restablece la clave del dueño elegido; corta sus sesiones en todas las sedes y la clave no se vuelve a mostrar.
   *
   * @param datos clave nueva con su confirmación y si se reinicia el segundo factor
   */
  protected restablecerDueno(datos: RestablecerDueno): void {
    const grupoId = this.detalle()?.grupo?.id;
    const dueno = this.restableciendoDueno();
    if (!grupoId || !dueno?.id || this.trabajando()) {
      return;
    }
    this.trabajando.set(true);
    this.errorDueno.set(null);
    this.servicio.restablecerDueno(grupoId, dueno.id, datos).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.restableciendoDueno.set(null);
        this.avisos.ok('Clave del dueño restablecida. Díselo por un medio seguro.');
      },
      error: e => {
        this.trabajando.set(false);
        this.errorDueno.set(mensajeError(e));
      },
    });
  }

  /**
   * @param campo control de la clave nueva
   * @returns qué tiene mal ({@code null} si está bien o aún no se ha tocado)
   */
  protected problemaClave(campo: 'correo' | 'passwordNueva' | 'passwordConfirmacion'): string | null {
    const c = this.claveForm.controls[campo];
    if (!c.invalid || !(c.touched || c.dirty)) {
      return null;
    }
    if (c.errors?.['noCoincide']) {
      return 'no coincide';
    }
    if (c.errors?.['required']) {
      return campo === 'correo' ? 'elige un administrador' : 'es obligatoria';
    }
    return 'debe tener entre 12 y 72 caracteres, con mayúscula, minúscula, número y símbolo';
  }

  /** Abre la ventana para fijar el vencimiento a mano, con la fecha actual si la hay. */
  protected abrirVencimiento(): void {
    this.vencimientoForm.reset({ venceEn: this.suscripcion()?.venceEn ?? '', motivo: '' });
    this.fijando.set(true);
  }

  /** Guarda el vencimiento fijado a mano; no cambia el estado de la suscripción y queda en la auditoría. */
  protected fijarVencimiento(): void {
    const id = this.detalle()?.empresa?.id;
    if (!id) {
      return;
    }
    if (this.vencimientoForm.invalid) {
      this.vencimientoForm.markAllAsTouched();
      return;
    }
    const v = this.vencimientoForm.getRawValue();
    this.trabajando.set(true);
    this.servicio.fijarVencimiento(id, { venceEn: v.venceEn, motivo: v.motivo.trim() }).subscribe({
      next: s => {
        this.trabajando.set(false);
        this.fijando.set(false);
        this.suscripcion.set(s);
        this.avisos.ok('Vencimiento fijado. Queda en la auditoría global.');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** Abre el diálogo de registro de pago encima de la ficha, con la empresa abierta fija (no navega). */
  protected abrirRegistroPago(): void {
    this.registrandoPago.set(true);
  }

  /** El pago quedó registrado: cierra el diálogo y vuelve a pedir suscripción e historial (vence, último pago). */
  protected alRegistrarPago(): void {
    this.registrandoPago.set(false);
    const id = this.detalle()?.empresa?.id;
    if (id) {
      this.cargarSuscripcion(id);
    }
    this.cargar(); // el estado de la empresa en la lista puede cambiar (p. ej. reactivada)
  }

  /** @param id empresa abierta: pide su suscripción y su historial de pagos */
  private cargarSuscripcion(id: number): void {
    this.suscripcion.set(null);
    this.historial.set([]);
    this.paginaHistorial.set(0);
    this.servicio.suscripcion(id).subscribe({ next: s => this.suscripcion.set(s), error: () => undefined });
    this.servicio.pagosDeEmpresa(id).subscribe({ next: p => this.historial.set(p), error: () => undefined });
  }

  /** @param d detalle que pasa a verse (cierra los formularios abiertos de la empresa anterior) */
  private mostrar(d: EmpresaDetalle): void {
    if (!this.abierta()) {
      this.pestana.set('datos');
    }
    this.abierta.set(true);
    this.fijando.set(false);
    this.restableciendo.set(false);
    this.restableciendoDueno.set(null);
    this.registrandoPago.set(false);
    if (d.empresa?.id) {
      this.cargarSuscripcion(d.empresa.id);
    }
    this.editando.set(false);
    this.ajustando.set(false);
    this.agregandoSede.set(false);
    this.errorSede.set(null);
    this.cambios.set({});
    this.detalle.set(d);
  }

  private cargar(): void {
    this.servicio.empresas().subscribe({
      next: l => {
        this.empresas.set(l);
      },
      error: e => {
        this.empresas.set([]);
        this.avisos.error(e);
      },
    });
  }
}
