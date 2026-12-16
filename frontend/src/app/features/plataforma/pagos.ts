import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, FormsModule, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Subscription } from 'rxjs';

import {
  EmpresaPlataforma, EstadoPagoSuscripcion, MetodoPagoSuscripcion, PagoSuscripcion, PagoSuscripcionNuevo, ResumenPagosSuscripcion,
  VistaPreviaPago,
} from '../../core/api/modelos';
import { mensajeError } from '../../core/http/api';
import { Cifra } from '../../core/ui/cifra';
import { Estado, etiqueta } from '../../core/formato/etiquetas';
import { FechaPipe, PesosPipe } from '../../core/formato/formato';
import { FiltroPagos, PlataformaService } from '../../core/servicios/plataforma.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/** Métodos de pago que se pueden registrar. */
const METODOS: MetodoPagoSuscripcion[] = ['TRANSFERENCIA', 'EFECTIVO', 'TARJETA_DEBITO', 'TARJETA_CREDITO', 'OTRO'];
/** Estados en los que se puede registrar un pago nuevo (el anulado solo se llega por la anulación). */
const ESTADOS_NUEVO: EstadoPagoSuscripcion[] = ['PENDIENTE', 'EN_PROCESO', 'RECIBIDO'];
/** Todos los estados, para el filtro. */
const ESTADOS: EstadoPagoSuscripcion[] = ['PENDIENTE', 'EN_PROCESO', 'RECIBIDO', 'ANULADO'];

/** Máximo de meses que cubre un pago (10 años, para pagos adelantados); el servidor valida lo mismo. */
const MAX_MESES = 120;
/** Meses de los botones rápidos del formulario. */
const MESES_RAPIDOS = [1, 3, 6, 12, 24, 36, 60];
/** Etiqueta de cada campo del formulario del pago, para el aviso general. */
const ETIQUETAS_CAMPO: Record<string, string> = {
  empresaId: 'Empresa', valor: 'Valor pagado', metodo: 'Método', referencia: 'Referencia', estado: 'Estado',
  meses: 'Meses que cubre', fechaPago: 'Fecha del pago', nota: 'Nota',
};
/** Orden de los campos en pantalla, para llevar el foco al primero con error. */
const ID_CAMPO: Record<string, string> = {
  empresaId: 'p-emp', valor: 'p-val', metodo: 'p-met', referencia: 'p-ref', estado: 'p-est', meses: 'p-mes', fechaPago: 'p-fec',
  nota: 'p-not',
};

/**
 * La fecha del pago no puede ser futura (misma regla del backend).
 *
 * @param control campo de la fecha del pago
 */
export function fechaNoFutura(control: AbstractControl): ValidationErrors | null {
  const v = `${control.value ?? ''}`;
  return v && v > hoyLocal() ? { futura: true } : null;
}

/**
 * La referencia es obligatoria salvo que el método sea efectivo (misma regla del backend, {@code REFERENCIA_OBLIGATORIA}).
 *
 * @param control campo de la referencia, dentro del formulario del pago
 */
export function referenciaObligatoria(control: AbstractControl): ValidationErrors | null {
  const metodo = control.parent?.get('metodo')?.value;
  return metodo !== 'EFECTIVO' && !`${control.value ?? ''}`.trim() ? { required: true } : null;
}

/**
 * Consola del dueño · Pagos de suscripción (spec 061): lista paginada de 20 con filtros, totales por estado, registrar un
 * pago con la vista previa del periodo, pasarlo a en proceso o recibido y anularlo con motivo. Solo se registra: no hay
 * pasarela. Los valores, los totales, el nuevo vencimiento y las fechas del periodo los calcula el servidor; aquí solo
 * se muestran tal como llegan.
 */
@Component({
  selector: 'sc-pagos',
  imports: [FormsModule, ReactiveFormsModule, Estado, FechaPipe, PesosPipe, VentanaVidrio, Cifra],
  templateUrl: './pagos.html',
  styleUrl: './pagos.scss',
})
export class Pagos implements OnInit {
  private readonly servicio = inject(PlataformaService);
  private readonly avisos = inject(Avisos);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly metodos = METODOS;
  protected readonly estadosNuevo = ESTADOS_NUEVO;
  protected readonly estados = ESTADOS;
  protected readonly etiqueta = etiqueta;
  protected readonly mesesRapidos = MESES_RAPIDOS;
  protected readonly maxMeses = MAX_MESES;
  /** Aviso general del formulario del pago (campos con error o respuesta de error del servidor); vacío si no hay. */
  protected readonly avisoForm = signal('');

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
  /** Periodo que cubriría el pago del formulario, tal como lo calculó el servidor. */
  protected readonly previa = signal<VistaPreviaPago | null>(null);
  /** Pago que se está anulando (pide el motivo). */
  protected readonly anulando = signal<PagoSuscripcion | null>(null);
  protected readonly motivo = signal('');

  protected readonly nombreEmpresa = computed(() => {
    const mapa = new Map(this.empresas().map(e => [e.id, e.nombreComercial || e.razonSocial]));
    return (id: number | undefined) => (id === undefined ? '—' : (mapa.get(id) ?? `Empresa ${id}`));
  });

  /** Formulario del pago nuevo; los montos y meses se envían tal cual, el servidor decide el resto. */
  protected readonly form = this.fb.group({
    empresaId: [null as number | null, Validators.required],
    valor: [null as number | null, [Validators.required, Validators.min(1)]],
    metodo: ['TRANSFERENCIA' as MetodoPagoSuscripcion, Validators.required],
    referencia: ['', [referenciaObligatoria, Validators.maxLength(100)]],
    estado: ['RECIBIDO' as EstadoPagoSuscripcion, Validators.required],
    meses: [1 as number | null, [Validators.required, Validators.min(1), Validators.max(MAX_MESES)]],
    fechaPago: [hoyLocal(), [Validators.required, fechaNoFutura]],
    nota: ['', Validators.maxLength(500)],
  });

  private previaEnCurso: Subscription | null = null;

  ngOnInit(): void {
    this.servicio.empresas().subscribe({ next: l => this.empresas.set(l), error: () => undefined });
    this.cargar();
    this.form.controls.metodo.valueChanges.subscribe(() => this.form.controls.referencia.updateValueAndValidity());
    this.form.controls.empresaId.valueChanges.subscribe(() => this.pedirPrevia());
    this.form.controls.meses.valueChanges.subscribe(() => this.pedirPrevia());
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

  /** Abre la ventana con el formulario limpio. */
  protected abrirRegistro(): void {
    this.form.reset({
      empresaId: this.filtroEmpresa(), valor: null, metodo: 'TRANSFERENCIA', referencia: '', estado: 'RECIBIDO', meses: 1,
      fechaPago: hoyLocal(), nota: '',
    });
    this.previa.set(null);
    this.avisoForm.set('');
    this.registrando.set(true);
    this.pedirPrevia();
  }

  /**
   * @param campo nombre del campo del formulario del pago
   * @returns el mensaje de por qué el campo es inválido ({@code null} si está bien o aún no se ha tocado)
   */
  protected problema(campo: 'empresaId' | 'valor' | 'metodo' | 'estado' | 'meses' | 'fechaPago'): string | null {
    const c = this.form.controls[campo];
    if (c.valid || !(c.touched || c.dirty)) {
      return null;
    }
    switch (campo) {
      case 'empresaId': return 'Elige la empresa que pagó.';
      case 'valor': return 'El valor es obligatorio y debe ser mayor que 0.';
      case 'metodo': return 'El método de pago es obligatorio.';
      case 'estado': return 'El estado es obligatorio.';
      case 'meses':
        return c.hasError('max') ? `Máximo ${MAX_MESES} meses (10 años).`
          : c.hasError('min') ? 'Mínimo 1 mes.' : 'Los meses son obligatorios (de 1 a 120).';
      case 'fechaPago':
        return c.hasError('futura') ? 'La fecha del pago no puede ser futura.' : 'La fecha del pago es obligatoria.';
    }
  }

  /** @param meses meses que cubre el pago (botones rápidos) */
  protected fijarMeses(meses: number): void {
    this.form.controls.meses.setValue(meses);
  }

  /** @returns qué le pasa a la referencia ({@code null} si está bien o no se ha tocado) */
  protected problemaReferencia(): string | null {
    const c = this.form.controls.referencia;
    return c.invalid && (c.touched || c.dirty) ? 'La referencia es obligatoria salvo en efectivo.' : null;
  }

  /** Registra el pago; el servidor calcula el periodo y, si queda recibido, el nuevo vencimiento. */
  protected registrar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      const malos = Object.keys(this.form.controls).filter(k => this.form.get(k)?.invalid);
      this.avisoForm.set(`Revisa los campos marcados: ${malos.map(k => ETIQUETAS_CAMPO[k] ?? k).join(', ')}.`);
      setTimeout(() => document.getElementById(ID_CAMPO[malos[0]])?.focus());
      return;
    }
    this.avisoForm.set('');
    const v = this.form.getRawValue();
    const pago: PagoSuscripcionNuevo = {
      empresaId: v.empresaId!, valor: v.valor!, metodo: v.metodo, referencia: v.referencia.trim() || undefined,
      estado: v.estado, meses: v.meses!, fechaPago: v.fechaPago, nota: v.nota.trim() || undefined,
    };
    this.trabajando.set(true);
    this.servicio.registrarPago(pago).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.registrando.set(false);
        this.avisos.ok('Pago registrado. Queda en la auditoría global.');
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisoForm.set(mensajeError(e)); // dentro de la ventana, que tapa el aviso del pie
        this.avisos.error(e);
      },
    });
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

  /** Pide al servidor el periodo que cubriría el pago con la empresa y los meses elegidos. */
  private pedirPrevia(): void {
    this.previaEnCurso?.unsubscribe();
    const { empresaId, meses } = this.form.getRawValue();
    if (!empresaId || !meses || meses < 1 || meses > MAX_MESES) {
      this.previa.set(null);
      return;
    }
    this.previaEnCurso = this.servicio.vistaPrevia(empresaId, meses).subscribe({
      next: p => this.previa.set(p),
      error: () => this.previa.set(null),
    });
  }
}

/** @returns la fecha de hoy ({@code AAAA-MM-DD}, hora local) para precargar el campo; el servidor valida que no sea futura */
function hoyLocal(): string {
  const d = new Date();
  return `${d.getFullYear()}-${`${d.getMonth() + 1}`.padStart(2, '0')}-${`${d.getDate()}`.padStart(2, '0')}`;
}
