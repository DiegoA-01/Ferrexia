import { Component, OnDestroy, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Subscription } from 'rxjs';

import {
  EmpresaPlataforma, EstadoPagoSuscripcion, MetodoPagoSuscripcion, PagoSuscripcionNuevo, VistaPreviaPago,
} from '../../core/api/modelos';
import { mensajeError } from '../../core/http/api';
import { Cifra } from '../../core/ui/cifra';
import { etiqueta } from '../../core/formato/etiquetas';
import { FechaPipe } from '../../core/formato/formato';
import { PlataformaService } from '../../core/servicios/plataforma.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';

/** Métodos de pago que se pueden registrar. */
const METODOS: MetodoPagoSuscripcion[] = ['TRANSFERENCIA', 'EFECTIVO', 'TARJETA_DEBITO', 'TARJETA_CREDITO', 'OTRO'];
/** Estados en los que se puede registrar un pago nuevo (el anulado solo se llega por la anulación). */
const ESTADOS_NUEVO: EstadoPagoSuscripcion[] = ['PENDIENTE', 'EN_PROCESO', 'RECIBIDO'];

/** Máximo de meses que cubre un pago (10 años, para pagos adelantados); el servidor valida lo mismo. */
const MAX_MESES = 120;
/** Meses de los botones rápidos del formulario. */
const MESES_RAPIDOS = [1, 3, 6, 12, 24, 36, 60];
/** Etiqueta de cada campo del formulario del pago, para el aviso general. */
const ETIQUETAS_CAMPO: Record<string, string> = {
  empresaId: 'Empresa', valor: 'Valor pagado', metodo: 'Método', referencia: 'Referencia', estado: 'Estado',
  meses: 'Meses que cubre', fechaPago: 'Fecha del pago', nota: 'Nota',
};
/** Id de cada campo en pantalla, para llevar el foco al primero con error. */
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
 * Ventana de vidrio con el formulario de "Registrar pago de suscripción" (spec 061), reutilizada por Pagos y por la
 * ficha de la empresa. Quien la usa la pone dentro de un {@code @if} y la cierra al recibir {@code cerrar} o
 * {@code registrado}. Con {@code empresaFija} la empresa no se elige: queda fija y el título lleva su nombre.
 * Los valores, el periodo y el vencimiento los calcula el servidor (la vista previa también); aquí solo se muestran.
 */
@Component({
  selector: 'sc-registro-pago',
  imports: [ReactiveFormsModule, FechaPipe, VentanaVidrio, Cifra],
  templateUrl: './registro-pago.html',
  styleUrl: './registro-pago.scss',
})
export class RegistroPago implements OnInit, OnDestroy {
  private readonly servicio = inject(PlataformaService);
  private readonly avisos = inject(Avisos);
  private readonly fb = inject(FormBuilder).nonNullable;

  /** Empresas para el selector (no se usa si hay empresa fija). */
  readonly empresas = input<EmpresaPlataforma[]>([]);
  /** Empresa preseleccionada al abrir (el selector sigue editable). */
  readonly empresaInicial = input<number | null>(null);
  /** Empresa fija: sin selector y con su nombre en el título. */
  readonly empresaFija = input<EmpresaPlataforma | null>(null);
  /** El pago quedó registrado (respuesta 2xx del servidor). */
  readonly registrado = output<void>();
  /** Se pidió cerrar la ventana (Cancelar, X, Escape o fondo). */
  readonly cerrar = output<void>();

  protected readonly metodos = METODOS;
  protected readonly estadosNuevo = ESTADOS_NUEVO;
  protected readonly etiqueta = etiqueta;
  protected readonly mesesRapidos = MESES_RAPIDOS;
  protected readonly maxMeses = MAX_MESES;
  /** Aviso general del formulario (campos con error o respuesta de error del servidor); vacío si no hay. */
  protected readonly avisoForm = signal('');
  protected readonly trabajando = signal(false);
  /** Periodo que cubriría el pago del formulario, tal como lo calculó el servidor. */
  protected readonly previa = signal<VistaPreviaPago | null>(null);

  /** Título de la ventana: lleva el nombre de la empresa cuando es fija. */
  protected readonly titulo = computed(() => {
    const e = this.empresaFija();
    return e ? `Registrar pago · ${e.nombreComercial || e.razonSocial}` : 'Registrar pago de suscripción';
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
    this.form.controls.empresaId.setValue(this.empresaFija()?.id ?? this.empresaInicial());
    this.form.controls.metodo.valueChanges.subscribe(() => this.form.controls.referencia.updateValueAndValidity());
    this.form.controls.empresaId.valueChanges.subscribe(() => this.pedirPrevia());
    this.form.controls.meses.valueChanges.subscribe(() => this.pedirPrevia());
    this.pedirPrevia();
  }

  ngOnDestroy(): void {
    this.previaEnCurso?.unsubscribe();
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
        this.avisos.ok('Pago registrado. Queda en la auditoría global.');
        this.registrado.emit();
      },
      error: e => {
        this.trabajando.set(false);
        this.avisoForm.set(mensajeError(e)); // dentro de la ventana, que tapa el aviso del pie
        this.avisos.error(e);
      },
    });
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
