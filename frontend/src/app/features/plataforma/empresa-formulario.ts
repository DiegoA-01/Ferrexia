import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

import { EmpresaCrear, EmpresaEditar, GrupoDeEmpresa, ModuloPlataforma, SedeNueva } from '../../core/api/modelos';

/** Para qué se usa el formulario: dar de alta una empresa, agregar una sede a un cliente o editar los datos de una. */
export type ModoEmpresa = 'alta' | 'sede' | 'editar';

/** Lo que el formulario entrega al padre cuando todo está bien. */
export interface EmpresaFormularioSalida {
  /** Alta: el alta completa con el dueño. Sede: solo los datos de la sede. Editar: solo los datos que se pueden cambiar. */
  datos: EmpresaCrear | SedeNueva | EmpresaEditar;
}

/** Nombre de cada campo para la lista de lo que falta (spec 036). */
const ETIQUETAS: Record<string, string> = {
  razonSocial: 'Razón social', nombreComercial: 'Nombre comercial', nit: 'NIT', correoEmpresa: 'Correo de la empresa',
  direccionPrincipal: 'Dirección', subdominio: 'Subdominio', correoEmergencia: 'Correo de emergencia',
  adminNombre: 'Nombre del dueño', adminTelefono: 'Teléfono del dueño', adminCorreo: 'Correo del dueño',
  adminCorreoConfirmacion: 'Confirmar correo del dueño', adminPassword: 'Contraseña del dueño',
  adminPasswordConfirmacion: 'Confirmar contraseña del dueño',
  estadoInicial: 'Estado inicial', diasPrueba: 'Días de prueba',
};

/** Qué decir cuando un patrón falla, según el campo. */
const PATRONES: Record<string, string> = {
  nit: 'solo números, con dígito de verificación opcional (ej. 900123456-7)',
  subdominio: 'solo letras, números y guiones, sin empezar ni terminar con guion',
  adminTelefono: 'entre 7 y 20 caracteres: números, +, ( ), - y espacios',
  adminPassword: 'mínimo 8 caracteres, con al menos una letra y un número',
};

/** Campos cuyo nombre es femenino ("es obligatoria"). */
const FEMENINOS = new Set(['razonSocial', 'direccionPrincipal', 'adminPassword', 'adminPasswordConfirmacion']);

const NIT = /^\d{6,15}(-\d)?$/;
const SUBDOMINIO = /^$|^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$/;
const TELEFONO = /^[0-9+()\- ]{7,20}$/;
const LETRA_Y_NUMERO = /^(?=.*[A-Za-z])(?=.*\d).+$/;

/**
 * Validador de confirmación: el valor tiene que ser igual al de otro campo del mismo formulario. Es solo una ayuda en
 * pantalla; el servidor es quien manda.
 *
 * @param otro        campo con el que debe coincidir
 * @param sinMayusculas {@code true} para correos (no distingue mayúsculas ni espacios de los bordes)
 */
export function coincideCon(otro: string, sinMayusculas: boolean): ValidatorFn {
  const limpio = (v: unknown): string => (sinMayusculas ? String(v ?? '').trim().toLowerCase() : String(v ?? ''));
  return (c: AbstractControl): ValidationErrors | null => {
    const base = c.parent?.get(otro);
    return base && c.value && limpio(c.value) !== limpio(base.value) ? { noCoincide: true } : null;
  };
}

/**
 * Formulario de empresa de la consola, reutilizable (spec 060, cambiado por la 065): el alta en tres grupos (empresa, dueño,
 * suscripción), la sede nueva de un cliente (solo los datos de la sede: entran los dueños que ya tiene el grupo) y la
 * edición de los datos. Las confirmaciones de correo y clave se comparan aquí solo como ayuda; el servidor las vuelve a validar. Las
 * fechas del servidor se muestran, nunca se calculan: la fecha de inicio vacía significa "hoy" y el fin de la prueba lo
 * devuelve el detalle.
 */
@Component({
  selector: 'sc-empresa-formulario',
  imports: [ReactiveFormsModule],
  templateUrl: './empresa-formulario.html',
  styleUrl: './empresas.scss',
})
export class EmpresaFormulario implements OnInit {
  private readonly fb = inject(FormBuilder).nonNullable;

  /** Alta, sede o edición. */
  readonly modo = input<ModoEmpresa>('alta');
  /** Valores con los que arranca (la empresa de origen en una sede; la empresa actual al editar). */
  readonly inicial = input<Record<string, string | number | null | undefined>>({});
  /** Catálogo de módulos que se pueden marcar. */
  readonly catalogo = input<ModuloPlataforma[]>([]);
  /** Módulos marcados al arrancar. */
  readonly modulosIniciales = input<string[]>([]);
  /** Grupo de la empresa de origen (solo modo sede); {@code null} si todavía no tiene. */
  readonly grupo = input<GrupoDeEmpresa | null>(null);
  /** Hay un envío en curso. */
  readonly trabajando = input(false);

  /** Todo está bien y se pidió guardar. */
  readonly enviar = output<EmpresaFormularioSalida>();
  /** Se pidió cancelar. */
  readonly cancelar = output<void>();

  protected readonly intento = signal(false);
  protected readonly verClave = signal(false);
  protected readonly marcados = signal<string[]>([]);

  protected readonly form = this.fb.group({
    nombreComercial: ['', [Validators.required, Validators.maxLength(150)]],
    razonSocial: ['', [Validators.required, Validators.maxLength(200)]],
    nit: ['', [Validators.required, Validators.pattern(NIT)]],
    // spec 065: el correo de la empresa es opcional
    correoEmpresa: ['', [Validators.email, Validators.maxLength(150)]],
    direccionPrincipal: ['', [Validators.required, Validators.maxLength(250)]],
    subdominio: ['', [Validators.maxLength(63), Validators.pattern(SUBDOMINIO)]],
    correoEmergencia: ['', [Validators.email, Validators.maxLength(150)]],
    adminNombre: ['', [Validators.required, Validators.maxLength(150)]],
    adminTelefono: ['', [Validators.required, Validators.pattern(TELEFONO)]],
    adminCorreo: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    adminCorreoConfirmacion: ['', [Validators.required, coincideCon('adminCorreo', true)]],
    // la misma regla del backend (ReglasPassword): 8 a 72 caracteres, con al menos una letra y un número
    adminPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72), Validators.pattern(LETRA_Y_NUMERO)]],
    adminPasswordConfirmacion: ['', [Validators.required, coincideCon('adminPassword', false)]],
    estadoInicial: ['PRUEBA' as 'PRUEBA' | 'ACTIVA'],
    inicioPeriodo: [''],
    diasPrueba: [15, [Validators.min(1), Validators.max(90)]],
  });

  /** En modo sede: dueños activos del grupo, que entrarán a la sede nueva con su misma cuenta. */
  protected readonly duenosActivos = computed(() => (this.modo() === 'sede' ? (this.grupo()?.duenos ?? []).filter(d => d.activo) : []));
  /** Correos de los dueños activos, separados por coma (para mostrarlos). */
  protected readonly correosDuenos = computed(() => this.duenosActivos().map(d => d.correo).join(', '));
  /** En modo sede: el grupo no tiene ningún dueño activo; el servidor respondería 409 SIN_DUENO. */
  protected readonly sinDueno = computed(() => this.modo() === 'sede' && !this.duenosActivos().length);

  ngOnInit(): void {
    const modo = this.modo();
    this.form.patchValue(this.paraForm(this.inicial()));
    this.marcados.set([...this.modulosIniciales()]);
    // las confirmaciones se revisan otra vez cuando cambia el campo que confirman
    this.reRevisar(this.form, 'adminCorreo', 'adminCorreoConfirmacion');
    this.reRevisar(this.form, 'adminPassword', 'adminPasswordConfirmacion');
    if (modo === 'editar') {
      for (const k of ['adminNombre', 'adminCorreo', 'adminCorreoConfirmacion', 'adminPassword', 'adminPasswordConfirmacion',
        'estadoInicial', 'inicioPeriodo', 'diasPrueba'] as const) {
        this.form.controls[k].disable();
      }
    }
    if (modo === 'sede') {
      // la sede no crea a nadie: los dueños del grupo ya existen (spec 065)
      for (const k of ['adminNombre', 'adminTelefono', 'adminCorreo', 'adminCorreoConfirmacion', 'adminPassword',
        'adminPasswordConfirmacion'] as const) {
        this.form.controls[k].disable();
      }
    }
  }

  /** @param codigo módulo que se marca o desmarca */
  protected marcar(codigo: string): void {
    this.marcados.update(l => (l.includes(codigo) ? l.filter(x => x !== codigo) : [...l, codigo]));
  }

  /** @param todos {@code true} marca todo el catálogo; {@code false} lo desmarca */
  protected marcarTodos(todos: boolean): void {
    this.marcados.set(todos ? this.catalogo().map(m => m.codigo!) : []);
  }

  /** @param dias días de prueba que se eligen con un botón */
  protected elegirDias(dias: number): void {
    this.form.controls.diasPrueba.setValue(dias);
  }

  /** @returns {@code true} si la empresa se crea en prueba (solo entonces se piden los días) */
  protected enPrueba(): boolean {
    return this.form.controls.estadoInicial.value === 'PRUEBA';
  }

  /**
   * @param grupoControles formulario al que pertenece el campo
   * @param campo          nombre del control
   * @returns qué tiene mal ({@code null} si está bien o aún no se ha tocado)
   */
  protected problema(grupoControles: 'form', campo: string): string | null {
    const c = this[grupoControles].get(campo);
    return c && c.invalid && (c.touched || c.dirty || this.intento()) ? this.texto(campo, c.errors ?? {}) : null;
  }

  /** @returns lo que impide guardar, en el orden del formulario (spec 036) */
  protected pendientes(): string[] {
    const g = this.form;
    const lista = Object.keys(g.controls).filter(k => g.get(k)!.invalid)
      .map(k => `${ETIQUETAS[k] ?? k}: ${this.texto(k, g.get(k)!.errors ?? {})}`);
    if (this.modo() !== 'editar' && !this.marcados().length) {
      lista.push('Módulos: marca al menos uno');
    }
    return lista;
  }

  /** Revisa todo y, si está bien, entrega los datos; si no, dice qué falta. */
  protected guardar(): void {
    this.intento.set(true);
    if (this.sinDueno() || this.pendientes().length) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const o = (t: string): string | undefined => t.trim() || undefined;
    if (this.modo() === 'editar') {
      this.enviar.emit({
        datos: {
          nombreComercial: v.nombreComercial.trim(), razonSocial: v.razonSocial.trim(), nit: v.nit.trim(),
          correoEmpresa: o(v.correoEmpresa), telefonoAdmin: v.adminTelefono.trim(), correoEmergencia: o(v.correoEmergencia),
          subdominio: o(v.subdominio), direccionPrincipal: v.direccionPrincipal.trim(),
        },
      });
      return;
    }
    const comun = {
      nombreComercial: v.nombreComercial.trim(), razonSocial: v.razonSocial.trim(), nit: v.nit.trim(),
      correoEmpresa: o(v.correoEmpresa), direccionPrincipal: v.direccionPrincipal.trim(),
      subdominio: o(v.subdominio), correoEmergencia: o(v.correoEmergencia),
      estadoInicial: v.estadoInicial, inicioPeriodo: o(v.inicioPeriodo),
      diasPrueba: v.estadoInicial === 'PRUEBA' ? v.diasPrueba : undefined,
      modulos: [...this.marcados()],
    };
    if (this.modo() === 'sede') {
      this.enviar.emit({ datos: comun satisfies SedeNueva });
      return;
    }
    const alta: EmpresaCrear = {
      ...comun,
      adminNombre: v.adminNombre.trim(), adminTelefono: v.adminTelefono.trim(), adminCorreo: v.adminCorreo.trim(),
      adminCorreoConfirmacion: v.adminCorreoConfirmacion.trim(), adminPassword: v.adminPassword,
      adminPasswordConfirmacion: v.adminPasswordConfirmacion,
    };
    this.enviar.emit({ datos: alta });
  }

  /** Lleva el valor inicial al formulario (las claves del padre usan los nombres de la respuesta de la API). */
  private paraForm(i: Record<string, string | number | null | undefined>): Record<string, string | number> {
    const t = (k: string): string => String(i[k] ?? '');
    return {
      nombreComercial: t('nombreComercial'), razonSocial: t('razonSocial'), nit: t('nit'), correoEmpresa: t('correoEmpresa'),
      direccionPrincipal: t('direccionPrincipal'), subdominio: t('subdominio'), correoEmergencia: t('correoEmergencia'),
      adminTelefono: t('telefonoAdmin'),
    };
  }

  private reRevisar(g: { get(p: string): AbstractControl | null }, base: string, confirmacion: string): void {
    g.get(base)?.valueChanges.subscribe(() => g.get(confirmacion)?.updateValueAndValidity({ emitEvent: false }));
  }

  /** @param campo control; @param e errores del control; @returns qué decir */
  private texto(campo: string, e: Record<string, unknown>): string {
    if (e['required']) {
      return FEMENINOS.has(campo) ? 'es obligatoria' : 'es obligatorio';
    }
    if (e['noCoincide']) {
      return 'no coincide';
    }
    if (e['email']) {
      return 'no es un correo válido';
    }
    if (e['minlength']) {
      return `mínimo ${(e['minlength'] as { requiredLength: number }).requiredLength} caracteres, con al menos una letra y un número`;
    }
    if (e['maxlength']) {
      return `máximo ${(e['maxlength'] as { requiredLength: number }).requiredLength} caracteres`;
    }
    if (e['min'] || e['max']) {
      return 'entre 1 y 90 días';
    }
    return PATRONES[campo] ?? 'no es válido';
  }
}
