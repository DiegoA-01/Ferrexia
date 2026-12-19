import { Component, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { RestablecerDueno } from '../../core/api/modelos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { coincideCon } from './empresa-formulario';

/** Misma regla del alta del backend (ReglasPassword): 8 a 72 caracteres, con al menos una letra y un número. */
const LETRA_Y_NUMERO = /^(?=.*[A-Za-z])(?=.*\d).+$/;

/**
 * Ventana "Restablecer clave del dueño" (spec 065), usada en Empresas (ficha › Grupo y sedes) y en Grupos: clave nueva
 * dos veces y, si se quiere, reiniciar el segundo factor. La clave solo sale hacia el servidor y nunca se muestra; la
 * confirmación se compara aquí solo como ayuda (el servidor responde 400 {@code CONFIRMACION_NO_COINCIDE}).
 */
@Component({
  selector: 'sc-restablecer-dueno',
  imports: [ReactiveFormsModule, VentanaVidrio],
  template: `
    <sc-ventana-vidrio [abierta]="true" idTitulo="t-restablecer-dueno" titulo="Restablecer clave del dueño"
                       [bloquearCierre]="trabajando()" [bloquearEscape]="trabajando()" (cerrar)="cancelar.emit()">
      <span subtitulo>{{ nombre() }} · {{ correo() }}</span>
      @if (error(); as m) { <div class="aviso rojo" role="alert">{{ m }}</div> }
      <form id="form-restablecer-dueno" [formGroup]="form" (ngSubmit)="aceptar()" novalidate>
        <section class="seccion-vidrio">
          <div class="rejilla-form">
            <div class="campo"><label for="rd-p">Clave nueva</label>
              <div class="con-ojo">
                <input id="rd-p" [type]="ver() ? 'text' : 'password'" class="entrada" formControlName="passwordNueva" autocomplete="new-password">
                <button type="button" class="ojo" (click)="ver.set(!ver())" [attr.aria-label]="ver() ? 'Ocultar clave' : 'Mostrar clave'" [attr.aria-pressed]="ver()">
                  <span class="material-symbols-outlined">{{ ver() ? 'visibility_off' : 'visibility' }}</span>
                </button>
              </div>
              @if (form.controls.passwordNueva.invalid && (form.controls.passwordNueva.touched || form.controls.passwordNueva.dirty)) {
                <span class="error">mínimo 8 caracteres, con al menos una letra y un número</span>
              } @else { <span class="ayuda">De 8 a 72 caracteres, con al menos una letra y un número.</span> }</div>
            <div class="campo"><label for="rd-c">Repite la clave</label>
              <input id="rd-c" [type]="ver() ? 'text' : 'password'" class="entrada" formControlName="passwordConfirmacion" autocomplete="new-password">
              @if (form.controls.passwordConfirmacion.invalid && (form.controls.passwordConfirmacion.touched || form.controls.passwordConfirmacion.dirty)) {
                <span class="error">no coincide</span>
              }</div>
            <label class="campo ancho"><span><input type="checkbox" formControlName="reiniciarMfa"> Reiniciar segundo factor</span>
              <span class="ayuda">Tendrá que configurarlo de nuevo en su próximo ingreso.</span></label>
          </div>
          <div class="aviso sin-margen"><span class="material-symbols-outlined">info</span>
            Se cortan sus sesiones abiertas en todas las sedes. Díselo por un medio seguro: la clave no se vuelve a mostrar.</div>
        </section>
      </form>
      <button pie type="button" class="boton" [disabled]="trabajando()" (click)="cancelar.emit()">Cancelar</button>
      <button pie type="submit" form="form-restablecer-dueno" class="boton primario" [disabled]="trabajando()">Restablecer</button>
    </sc-ventana-vidrio>
  `,
})
export class RestablecerDuenoVentana {
  private readonly fb = inject(FormBuilder).nonNullable;

  /** Nombre del dueño. */
  readonly nombre = input('');
  /** Correo del dueño. */
  readonly correo = input('');
  /** Hay un envío en curso. */
  readonly trabajando = input(false);
  /** Error del servidor para mostrar dentro de la ventana. */
  readonly error = input<string | null>(null);

  /** La clave quedó bien escrita y se pidió restablecer. */
  readonly confirmar = output<RestablecerDueno>();
  /** Se pidió cerrar sin restablecer. */
  readonly cancelar = output<void>();

  protected readonly ver = signal(false);
  protected readonly form = this.fb.group({
    passwordNueva: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72), Validators.pattern(LETRA_Y_NUMERO)]],
    passwordConfirmacion: ['', [Validators.required, coincideCon('passwordNueva', false)]],
    reiniciarMfa: [false],
  });

  constructor() {
    // la confirmación se vuelve a revisar cuando cambia la clave que confirma
    this.form.controls.passwordNueva.valueChanges.subscribe(() => this.form.controls.passwordConfirmacion.updateValueAndValidity({ emitEvent: false }));
  }

  /** Revisa lo escrito y, si está bien, entrega la clave nueva al padre. */
  protected aceptar(): void {
    if (this.form.invalid || this.trabajando()) {
      this.form.markAllAsTouched();
      return;
    }
    this.confirmar.emit(this.form.getRawValue());
  }
}
