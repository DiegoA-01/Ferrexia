import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, firstValueFrom, forkJoin, of, shareReplay, tap, throwError } from 'rxjs';

import { ConfiguracionMfa, Empresa, LoginResponse, MensajeApi, ModulosEmpresa, UsuarioSesion } from '../api/modelos';
import { api } from '../http/api';
import { Acceso } from './acceso';

const CLAVE_REFRESH = 'sc.refresh';
const CLAVE_DESDE_GRUPO = 'sc.desdeGrupo';

/**
 * Sesión de un usuario de empresa (internos y proveedores).
 * <p>El JWT de 15 minutos vive solo en memoria; el refresh token de un solo uso va en {@code sessionStorage}, así
 * que al cerrar la pestaña la sesión termina. Todo el manejo de la sesión está aquí: pasar el refresh a una cookie
 * {@code HttpOnly} (fase 3 de seguridad) solo cambia este archivo.</p>
 */
@Injectable({ providedIn: 'root' })
export class SesionService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private token: string | null = null;
  private refrescando: Observable<LoginResponse> | null = null;
  /** Hay una lectura de módulos en curso: otra llamada no lanza una segunda. */
  private recargandoModulos = false;

  /** Usuario de la sesión ({@code null} sin sesión). */
  readonly usuario = signal<UsuarioSesion | null>(null);
  /** Empresa del usuario interno (encabezado). */
  readonly empresa = signal<Empresa | null>(null);
  /** Plan, estado de la suscripción y módulos activos de la empresa. */
  readonly modulos = signal<ModulosEmpresa | null>(null);
  /** Permisos efectivos de la sesión (spec 022); {@code null} mientras no se han cargado. */
  readonly permisos = signal<ReadonlySet<string> | null>(null);

  /** La sesión de empresa se abrió desde la zona del grupo (spec 035): se ofrece "Cambiar de empresa". */
  readonly desdeGrupo = signal(this.leer(sessionStorage, CLAVE_DESDE_GRUPO) === '1');

  readonly autenticado = computed(() => this.usuario() !== null);
  readonly esProveedor = computed(() => this.usuario()?.roles?.includes('PROVEEDOR') ?? false);
  /** Suscripción morosa: el backend solo deja leer. */
  readonly soloLectura = computed(() => this.modulos()?.estado === 'MOROSA');

  /** JWT vigente, o {@code null}. */
  tokenActual(): string | null {
    return this.token;
  }

  /**
   * Inicia sesión solo con el correo y la contraseña (o PIN); el backend encuentra la empresa por el correo. Si el usuario tiene MFA (o es administrador y debe configurarlo), la
   * respuesta trae {@code desafioMfa} y todavía no hay sesión: falta {@link #confirmarMfa}.
   *
   * @param correo   correo del usuario
   * @param password contraseña
   */
  ingresar(correo: string, password: string): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(api('/api/auth/login'), { correo: correo.trim(), password })
      .pipe(tap(r => {
        if (r.token) {
          this.guardar(r);
        }
      }));
  }

  /**
   * Segundo paso del ingreso: el código de 6 dígitos de la app autenticadora.
   *
   * @param desafio desafío recibido en {@link #ingresar}
   * @param codigo  código de 6 dígitos
   */
  confirmarMfa(desafio: string, codigo: string): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(api('/api/auth/mfa'), { desafio, codigo: codigo.trim() }).pipe(tap(r => this.guardar(r)));
  }

  /**
   * Arranca la sesión de una empresa con la respuesta de {@code POST /api/grupo/entrar/{id}} (spec 035): es el mismo
   * {@code LoginResponse} del ingreso normal, así que se guarda igual y se cargan empresa, módulos y permisos. Deja
   * marcado que la sesión vino del grupo, para ofrecer "Cambiar de empresa".
   *
   * @param r sesión de la empresa que entregó el backend
   * @returns carga del contexto de la empresa (debe suscribirse quien llama)
   */
  iniciarDesdeGrupo(r: LoginResponse): Observable<unknown> {
    this.guardar(r);
    this.desdeGrupo.set(true);
    this.escribir(sessionStorage, CLAVE_DESDE_GRUPO, '1');
    return this.cargarContexto();
  }

  /**
   * Cierra la sesión de la empresa (sin tocar la del grupo) y vuelve a la lista de empresas del grupo.
   */
  volverAlGrupo(): void {
    const refreshToken = this.leer(sessionStorage, CLAVE_REFRESH);
    if (refreshToken && this.token) {
      this.http.post(api('/api/auth/logout'), { refreshToken }).subscribe({ error: () => undefined });
    }
    this.limpiar();
    void this.router.navigateByUrl('/grupo');
  }

  /** Pide el secreto para vincular la app autenticadora del usuario de la sesión (MFA voluntario). */
  configurarMfa(): Observable<ConfiguracionMfa> {
    return this.http.post<ConfiguracionMfa>(api('/api/auth/mfa/configurar'), {});
  }

  /** @param codigo código de 6 dígitos con el que se confirma que la app quedó vinculada */
  activarMfa(codigo: string): Observable<void> {
    return this.http.post<void>(api('/api/auth/mfa/activar'), { codigo: codigo.trim() });
  }

  /**
   * Pide el código de recuperación por correo. El aviso es el mismo exista o no la cuenta.
   *
   * @param correo correo de la cuenta
   */
  recuperar(correo: string): Observable<MensajeApi> {
    return this.http.post<MensajeApi>(api('/api/auth/recuperar'), { correo: correo.trim() });
  }

  /**
   * Cambia la contraseña con el código recibido por correo (sirve una sola vez y cierra las sesiones abiertas).
   *
   * @param token         código recibido por correo
   * @param passwordNueva contraseña nueva
   */
  restablecer(token: string, passwordNueva: string): Observable<MensajeApi> {
    return this.http.post<MensajeApi>(api('/api/auth/restablecer'), { token: token.trim(), passwordNueva });
  }

  /**
   * Canjea el refresh token por un JWT nuevo. Si varias peticiones vencen a la vez, comparten un solo canje
   * (el refresh sirve una vez: un segundo canje revocaría toda la sesión).
   */
  refrescar(): Observable<LoginResponse> {
    if (this.refrescando) {
      return this.refrescando;
    }
    const refreshToken = this.leer(sessionStorage, CLAVE_REFRESH);
    if (!refreshToken) {
      return throwError(() => new Error('Sin sesión renovable'));
    }
    this.refrescando = this.http.post<LoginResponse>(api('/api/auth/refresh'), { refreshToken }).pipe(
      tap(r => {
        this.guardar(r);
        this.recargarModulos();
      }),
      finalize(() => (this.refrescando = null)),
      shareReplay(1),
    );
    return this.refrescando;
  }

  /** Recupera la sesión al recargar la página (si hay refresh token) y carga los datos de la empresa. */
  async restaurar(): Promise<void> {
    if (!this.leer(sessionStorage, CLAVE_REFRESH)) {
      return;
    }
    try {
      await firstValueFrom(this.refrescar());
      await firstValueFrom(this.cargarContexto());
    } catch {
      this.limpiar();
    }
  }

  /** Carga la empresa y sus módulos para el encabezado y el menú (no aplica al proveedor). */
  cargarContexto(): Observable<unknown> {
    if (this.esProveedor()) {
      return of(null);
    }
    return forkJoin({
      empresa: this.http.get<Empresa>(api('/api/empresa')).pipe(catchError(() => of(null))),
      modulos: this.http.get<ModulosEmpresa>(api('/api/empresa/modulos')).pipe(catchError(() => of(null))),
      permisos: this.http.get<string[]>(api('/api/perfil/permisos')).pipe(catchError(() => of(null))),
    }).pipe(tap(r => {
      this.empresa.set(r.empresa);
      this.modulos.set(r.modulos);
      this.permisos.set(r.permisos ? new Set(r.permisos) : null);
    }));
  }

  /**
   * Vuelve a pedir los módulos y el vencimiento de la empresa (spec 061): se llama al renovar la sesión y al primer 403
   * por módulo o suscripción, para que el menú siga lo que el dueño de la plataforma decidió. No aplica al proveedor ni
   * sin sesión; si falla, se deja lo que había.
   */
  recargarModulos(): void {
    if (!this.autenticado() || this.esProveedor()) {
      return;
    }
    if (this.recargandoModulos) {
      return;
    }
    this.recargandoModulos = true;
    this.http.get<ModulosEmpresa>(api('/api/empresa/modulos')).pipe(
      finalize(() => (this.recargandoModulos = false)),
    ).subscribe({
      next: m => this.modulos.set(m),
      error: () => undefined,
    });
  }

  /**
   * Indica si el usuario tiene alguno de los roles. Si la lista trae su permiso equivalente ({@link Acceso}) y la sesión
   * ya conoce sus permisos, decide el permiso (spec 022): así funcionan los roles propios y los permisos sueltos.
   *
   * @param roles roles aceptados (vacío = cualquier usuario)
   */
  tieneRol(roles: Acceso | readonly string[] | undefined): boolean {
    if (!roles?.length) {
      return true;
    }
    const acceso = roles as Acceso;
    if (acceso.interno) {
      return this.autenticado() && !this.esProveedor();
    }
    const efectivos = this.permisos();
    if (acceso.permiso && efectivos) {
      const pedidos = typeof acceso.permiso === 'string' ? [acceso.permiso] : acceso.permiso;
      return pedidos.some(p => efectivos.has(p));
    }
    const propios = this.usuario()?.roles ?? [];
    return roles.some(r => propios.includes(r));
  }

  /**
   * @param permiso código del permiso (spec 022)
   * @returns {@code true} si la sesión lo tiene; sin permisos cargados, {@code false}
   */
  tienePermiso(permiso: string): boolean {
    return this.permisos()?.has(permiso) ?? false;
  }

  /**
   * Indica si la empresa tiene el módulo activo. Sin datos de módulos se deja pasar y decide el backend (403).
   *
   * @param modulo código del módulo ({@code undefined} = no depende de un módulo)
   */
  tieneModulo(modulo: string | undefined): boolean {
    const m = this.modulos();
    return !modulo || !m?.modulos ? true : m.modulos.includes(modulo);
  }

  /** Cierra la sesión en el servidor y en el navegador. */
  salir(): void {
    const refreshToken = this.leer(sessionStorage, CLAVE_REFRESH);
    if (refreshToken && this.token) {
      this.http.post(api('/api/auth/logout'), { refreshToken }).subscribe({ error: () => undefined });
    }
    this.limpiar();
    void this.router.navigateByUrl('/ingreso');
  }

  /** Cierra la sesión en todos los dispositivos del usuario. */
  salirDeTodo(): void {
    this.http.post(api('/api/auth/logout-todo'), {}).subscribe({ error: () => undefined, complete: () => this.salir() });
  }

  /** La sesión venció y no se pudo renovar: vuelve al ingreso avisando por qué. */
  expirada(): void {
    this.limpiar();
    void this.router.navigate(['/ingreso'], { queryParams: { motivo: 'sesion' } });
  }

  private guardar(r: LoginResponse): void {
    this.token = r.token ?? null;
    this.usuario.set(r.usuario ?? null);
    if (r.refreshToken) {
      this.escribir(sessionStorage, CLAVE_REFRESH, r.refreshToken);
    }
  }

  private limpiar(): void {
    this.token = null;
    this.usuario.set(null);
    this.empresa.set(null);
    this.modulos.set(null);
    this.permisos.set(null);
    this.desdeGrupo.set(false);
    try {
      sessionStorage.removeItem(CLAVE_DESDE_GRUPO);
      sessionStorage.removeItem(CLAVE_REFRESH);
    } catch {
      // almacenamiento bloqueado: no hay nada que borrar
    }
  }

  private leer(almacen: Storage, clave: string): string | null {
    try {
      return almacen.getItem(clave);
    } catch {
      return null;
    }
  }

  private escribir(almacen: Storage, clave: string, valor: string): void {
    try {
      almacen.setItem(clave, valor);
    } catch {
      // modo privado o almacenamiento bloqueado: la sesión sigue en memoria
    }
  }
}
