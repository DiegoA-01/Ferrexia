import { Component, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { EleccionSede, LoginResponse, SedeDueno } from '../../core/api/modelos';
import { Estado } from '../../core/formato/etiquetas';
import { mensajeError } from '../../core/http/api';
import { SesionService } from '../../core/sesion/sesion.service';

/** Clave de {@code localStorage} con el correo que la persona pidió recordar (nunca la contraseña). */
const CLAVE_CORREO = 'sc.ingreso.correo';

/** Vista 1 · Ingreso con correo y contraseña (UC-01); el correo identifica a la empresa (spec 037). Internos y proveedores entran por aquí; el rol decide a dónde van. */
@Component({
  selector: 'sc-ingreso',
  imports: [FormsModule, ReactiveFormsModule, RouterLink, Estado],
  templateUrl: './ingreso.html',
  styleUrl: './ingreso.scss',
})
export class Ingreso {
  private readonly sesion = inject(SesionService);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    correo: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: ['', [Validators.required, Validators.maxLength(72)]],
  });
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(
    this.ruta.snapshot.queryParamMap.get('motivo') === 'sesion' ? 'Tu sesión terminó. Ingresa de nuevo.' : null);
  /** Desafío del segundo paso (código de la app autenticadora); {@code null} mientras se pide la contraseña. */
  protected readonly desafio = signal<LoginResponse | null>(null);
  protected readonly codigo = signal('');
  /** Sedes entre las que elige un dueño con varias (spec 065); {@code null} fuera de ese paso. */
  protected readonly eleccion = signal<EleccionSede | null>(null);
  /** Sede a la que se está entrando (bloquea los demás botones). */
  protected readonly entrando = signal<number | null>(null);
  /** Muestra la contraseña para revisar que esté bien escrita. */
  protected readonly verClave = signal(false);
  /** Recordar el correo en este navegador para la próxima vez (solo el correo). */
  protected readonly recordar = signal(false);

  constructor() {
    const guardado = this.leerCorreo();
    if (guardado) {
      this.form.controls.correo.setValue(guardado);
      this.recordar.set(true);
    }
  }

  protected ingresar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { correo, password } = this.form.getRawValue();
    this.guardarCorreo(correo);
    this.enviando.set(true);
    this.error.set(null);
    this.sesion.ingresar(correo, password).subscribe({
      next: r => this.siguiente(r),
      error: e => this.fallo(e),
    });
  }

  /**
   * Decide el paso que sigue según la respuesta del servidor: código de la app, elección de sede o entrar.
   *
   * @param r respuesta del ingreso o del código
   */
  private siguiente(r: LoginResponse): void {
    if (r.desafioMfa) {
      this.desafio.set(r);
      this.enviando.set(false);
    } else if (r.eleccionSede) {
      this.desafio.set(null);
      this.codigo.set('');
      this.eleccion.set(r.eleccionSede);
      this.enviando.set(false);
    } else {
      this.entrar();
    }
  }

  /** Segundo paso: confirma el código de 6 dígitos de la app autenticadora. */
  protected confirmar(): void {
    const d = this.desafio();
    if (!d?.desafioMfa || !/^\d{6}$/.test(this.codigo().trim())) {
      this.error.set('Escribe los 6 dígitos que muestra tu app.');
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    this.sesion.confirmarMfa(d.desafioMfa, this.codigo()).subscribe({ next: r => this.siguiente(r), error: e => this.fallo(e) });
  }

  /**
   * Tercer paso del dueño con varias sedes: entra a la sede elegida. Si el comprobante venció (401) vuelve al primer paso.
   *
   * @param s sede elegida
   */
  protected elegir(s: SedeDueno): void {
    const e = this.eleccion();
    if (!e?.comprobante || s.id === undefined) {
      return;
    }
    this.entrando.set(s.id);
    this.error.set(null);
    this.sesion.elegirSede(e.comprobante, s.id).subscribe({
      next: () => this.entrar(),
      error: err => {
        this.entrando.set(null);
        if (err?.status === 401) {
          this.volver();
          this.error.set('Tu tiempo para elegir terminó. Ingresa de nuevo.');
        } else {
          this.error.set(mensajeError(err));
        }
      },
    });
  }

  /** Vuelve a pedir la contraseña (por ejemplo, si el desafío venció). */
  protected volver(): void {
    this.desafio.set(null);
    this.eleccion.set(null);
    this.codigo.set('');
    this.error.set(null);
  }

  private entrar(): void {
    this.sesion.cargarContexto().subscribe({
      next: () => void this.router.navigateByUrl('/app/inicio'),
      error: e => this.fallo(e),
    });
  }

  private fallo(e: unknown): void {
    // El backend responde igual para clave errada, usuario inexistente o cuenta bloqueada (no revela cuál).
    this.error.set(mensajeError(e));
    this.enviando.set(false);
    this.entrando.set(null);
  }

  /** @return correo recordado en este navegador, o vacío si no hay o no se puede leer */
  private leerCorreo(): string {
    try {
      return localStorage.getItem(CLAVE_CORREO) ?? '';
    } catch {
      return '';
    }
  }

  /** @param correo correo escrito; se guarda si la persona marcó "Recordar mi correo" y se borra si no */
  private guardarCorreo(correo: string): void {
    try {
      if (this.recordar()) {
        localStorage.setItem(CLAVE_CORREO, correo.trim());
      } else {
        localStorage.removeItem(CLAVE_CORREO);
      }
    } catch {
      // sin almacenamiento: el ingreso sigue funcionando
    }
  }

  /** @param campo nombre del control */
  protected invalido(campo: 'correo' | 'password'): boolean {
    const c = this.form.controls[campo];
    return c.invalid && c.touched;
  }
}
