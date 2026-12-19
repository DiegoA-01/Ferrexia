import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, FormsModule, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';

import { EmpresaPlataforma, GrupoPlataforma, RestablecerDueno, SuperAdmin } from '../../core/api/modelos';
import { FechaPipe } from '../../core/formato/formato';
import { Estado } from '../../core/formato/etiquetas';
import { mensajeError } from '../../core/http/api';
import { PlataformaService } from '../../core/servicios/plataforma.service';
import { Avisos } from '../../core/ui/avisos';
import { VentanaVidrio } from '../../core/ui/ventana-vidrio';
import { RestablecerDuenoVentana } from './restablecer-dueno';

/** Filtro de la lista: todos los grupos, los que tienen sedes o los vacíos. */
export type FiltroGrupos = 'todos' | 'con' | 'vacios';

/** Acción que espera una confirmación (quitar, unir, eliminar, desactivar, reiniciar el segundo factor). */
interface Confirmacion {
  /** Título de la ventana. */
  titulo: string;
  /** Texto que explica qué pasará. */
  texto: string;
  /** Texto del botón que confirma. */
  boton: string;
  /** Si la acción es destructiva, el botón va en rojo. */
  peligro: boolean;
  /** Se ejecuta al confirmar. */
  accion: () => void;
}

/**
 * Validador del formulario del dueño: el correo y la clave escritos otra vez deben ser iguales (el correo sin distinguir
 * mayúsculas). Es solo una ayuda en pantalla; el servidor vuelve a comprobarlo (400 {@code CONFIRMACION_NO_COINCIDE}).
 *
 * @param g formulario del dueño
 * @returns {@code null} si coinciden; {@code noCoincide} si no
 */
function confirmacionesIguales(g: AbstractControl): ValidationErrors | null {
  const v = g.value as { correo: string; confirmarCorreo: string; password: string; confirmarPassword: string };
  const correoIgual = (v.correo ?? '').trim().toLowerCase() === (v.confirmarCorreo ?? '').trim().toLowerCase();
  return correoIgual && v.password === v.confirmarPassword ? null : { noCoincide: true };
}

/**
 * Consola del dueño › Grupos (specs 035 y 064): consulta y mantenimiento. Los grupos ya no se crean aquí (nacen solos con
 * "Agregar sede" en la ficha de la empresa); aquí se buscan, se renombran, se unen o quitan empresas, se administran los
 * dueños (super administradores) y se eliminan los grupos vacíos. Estado y vencimiento de cada sede salen de la lista de
 * empresas de la consola. No muestra datos de negocio de ninguna empresa.
 */
@Component({
  selector: 'sc-grupos',
  imports: [FormsModule, ReactiveFormsModule, RouterLink, Estado, FechaPipe, VentanaVidrio, RestablecerDuenoVentana],
  template: `
    <div class="pagina">
      <div class="encabezado">
        <div><h1>Grupos de empresas</h1>
          <p class="texto-2">Cada grupo reúne las sedes de un mismo dueño. Para abrir una sede nueva usa «Agregar sede» en la ficha de la empresa: el grupo se crea solo, con cada empresa nueva.</p></div>
      </div>

      <div class="fila filtros-grupos">
        <div class="campo crece"><label for="buscar">Buscar</label>
          <input id="buscar" class="entrada" type="search" placeholder="Grupo, sede, NIT o dueño"
            [ngModel]="busqueda()" (ngModelChange)="busqueda.set($event)"></div>
        <div class="campo"><label for="filtro">Mostrar</label>
          <select id="filtro" class="entrada" [ngModel]="filtro()" (ngModelChange)="filtro.set($event)">
            <option value="todos">Todos</option>
            <option value="con">Con sedes</option>
            <option value="vacios">Vacíos</option>
          </select></div>
      </div>

      @if (error()) { <div class="aviso rojo" role="alert">{{ error() }}</div> }

      @for (g of visibles(); track g.id) {
        <section class="tarjeta grupo" [class.vacio-grupo]="!g.empresas?.length" [attr.data-grupo]="g.id">
          <div class="titulo-grupo">
            <div class="nombre-grupo">
              <span class="material-symbols-outlined icono-grupo" aria-hidden="true">hub</span>
              <h2>{{ g.nombre }}</h2>
              @if (g.empresas?.length) {
                <span class="chip gris">{{ g.empresas!.length }} {{ g.empresas!.length === 1 ? 'sede' : 'sedes' }}</span>
              } @else {
                <span class="chip ambar">Sin empresas</span>
              }
            </div>
            <div class="acciones-grupo">
              <button type="button" class="boton chico" [disabled]="trabajando()" (click)="abrirUnir(g)">
                <span class="material-symbols-outlined" aria-hidden="true">link</span> Unir empresa</button>
              <button type="button" class="boton chico" [disabled]="trabajando()" (click)="abrirRenombrar(g)">
                <span class="material-symbols-outlined" aria-hidden="true">edit</span> Renombrar</button>
            </div>
          </div>

          @if (g.empresas?.length) {
            <h3>Sedes</h3>
            <div class="tabla-contenedor">
              <table class="tabla">
                <thead><tr><th>Empresa</th><th>Estado</th><th>Vence</th><th><span class="solo-lector">Acciones</span></th></tr></thead>
                <tbody>
                  @for (e of g.empresas; track e.id) {
                    <tr>
                      <td data-etiqueta="Empresa"><strong>{{ nombreSede(e.id!, e.razonSocial) }}</strong>
                        <span class="sub">NIT {{ datosSede(e.id!)?.nit ?? '—' }}</span></td>
                      <td data-etiqueta="Estado">@if (datosSede(e.id!)?.estado) { <sc-estado [valor]="datosSede(e.id!)?.estado" /> } @else { — }</td>
                      <td data-etiqueta="Vence">{{ datosSede(e.id!)?.venceEn ? (datosSede(e.id!)?.venceEn | fecha) : '—' }}</td>
                      <td class="acciones">
                        <a class="boton chico" routerLink="/plataforma/empresas" [queryParams]="{ empresa: e.id }">Ver ficha</a>
                        <button type="button" class="boton chico peligro" [disabled]="trabajando()" (click)="pedirQuitar(g, e.id!)">Quitar del grupo</button>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }

          <hr class="separador">
          <h3>Dueños</h3>
          @for (s of g.superAdmins ?? []; track s.id) {
            <div class="linea">
              <div><strong>{{ s.nombre }}</strong> <span class="texto-chico texto-2">{{ s.correo }}</span>
                <div class="chips">
                  <span [class]="s.activo ? 'chip verde' : 'chip gris'">{{ s.activo ? 'Activo' : 'Desactivado' }}</span>
                  <span [class]="s.mfaActivo ? 'chip verde' : 'chip ambar'">{{ s.mfaActivo ? 'Segundo factor configurado' : 'Falta configurar el segundo factor' }}</span>
                </div></div>
              <div class="fila">
                <button type="button" class="boton chico" [disabled]="trabajando()" (click)="pedirCambiarEstado(g, s)">{{ s.activo ? 'Desactivar' : 'Activar' }}</button>
                <button type="button" class="boton chico" [disabled]="trabajando()" (click)="pedirReiniciarMfa(g, s)">Reiniciar segundo factor</button>
                <button type="button" class="boton chico" [disabled]="trabajando()" (click)="abrirRestablecerClave(g, s)">Restablecer clave</button>
              </div>
            </div>
          } @empty {
            <p class="texto-2">Todavía no tiene dueño.</p>
          }
          @if (g.empresas?.length) {
            <div class="margen"><button type="button" class="boton" [disabled]="trabajando()" (click)="abrirDueno(g)">
              <span class="material-symbols-outlined" aria-hidden="true">person_add</span> {{ g.superAdmins?.length ? 'Agregar otro dueño' : 'Agregar dueño' }}</button></div>
          }

          @if (!g.empresas?.length) {
            <div class="pie-vacio">
              @if (puedeEliminar(g)) {
                <span class="texto-2">Un grupo sin empresas, dueños ni traslados se puede eliminar.</span>
                <button type="button" class="boton peligro" [disabled]="trabajando()" (click)="pedirEliminar(g)">Eliminar grupo</button>
              } @else {
                <span class="texto-2" data-motivo>{{ motivoNoEliminar(g) }}</span>
              }
            </div>
          }
        </section>
      } @empty {
        <p class="vacio">{{ grupos() ? (hayFiltro() ? 'Ningún grupo coincide con la búsqueda.' : 'Todavía no hay grupos. Se crean solos al agregar una sede.') : 'Cargando…' }}</p>
      }
    </div>

    <sc-ventana-vidrio [abierta]="renombrando() !== null" titulo="Renombrar grupo" [bloquearCierre]="trabajando()" [bloquearEscape]="trabajando()" (cerrar)="renombrando.set(null)">
      <span subtitulo>El nombre lo ves solo tú, en la consola.</span>
      @if (errorVentana()) { <div class="aviso rojo" role="alert">{{ errorVentana() }}</div> }
      <section class="seccion-vidrio">
        <div class="campo"><label for="nombre-nuevo">Nombre del grupo</label>
          <input id="nombre-nuevo" class="entrada" maxlength="150" [ngModel]="nombreNuevo()" (ngModelChange)="nombreNuevo.set($event)"></div>
      </section>
      <button pie type="button" class="boton" (click)="renombrando.set(null)">Cancelar</button>
      <button pie type="button" class="boton primario" [disabled]="trabajando() || !nombreNuevo().trim()" (click)="renombrar()">Guardar</button>
    </sc-ventana-vidrio>

    <sc-ventana-vidrio [abierta]="uniendo() !== null" titulo="Unir empresa existente" [bloquearCierre]="trabajando()" [bloquearEscape]="trabajando()" (cerrar)="uniendo.set(null)">
      <span subtitulo>Solo para una empresa que ya existía por separado. Para una sede nueva usa «Agregar sede» en la ficha de la empresa.</span>
      @if (errorVentana()) { <div class="aviso rojo" role="alert">{{ errorVentana() }}</div> }
      <section class="seccion-vidrio">
        @if (uniendo(); as u) {
          <div class="campo"><label for="empresa-unir">Empresa</label>
            <select id="empresa-unir" class="entrada" [ngModel]="elegida()[u.id!] ?? null" (ngModelChange)="elegir(u.id!, $event)">
              <option [ngValue]="null">Elige una empresa</option>
              @for (e of disponibles(u); track e.id) { <option [ngValue]="e.id">{{ e.nombreComercial || e.razonSocial }}{{ etiquetaOtroGrupo(e.id!) }}</option> }
            </select></div>
        }
      </section>
      <button pie type="button" class="boton" (click)="uniendo.set(null)">Cancelar</button>
      <button pie type="button" class="boton primario" [disabled]="trabajando() || !uniendo() || !elegida()[uniendo()!.id!]" (click)="pedirUnir(uniendo()!)">Unir</button>
    </sc-ventana-vidrio>

    <sc-ventana-vidrio [abierta]="agregandoDueno() !== null" [titulo]="agregandoDueno()?.superAdmins?.length ? 'Agregar otro dueño' : 'Agregar dueño'" [bloquearCierre]="trabajando()" [bloquearEscape]="trabajando()" (cerrar)="agregandoDueno.set(null)">
      <span subtitulo>Entra a todas las sedes del grupo con una sola cuenta. Configura su segundo factor en el primer ingreso.</span>
      @if (errorVentana()) { <div class="aviso rojo" role="alert">{{ errorVentana() }}</div> }
      <form [formGroup]="duenoForm" (ngSubmit)="crearDueno()" id="form-dueno">
        <section class="seccion-vidrio">
          <div class="rejilla-form">
            <div class="campo ancho"><label for="dn">Nombre</label>
              <input id="dn" class="entrada" formControlName="nombre" maxlength="150"></div>
            <div class="campo"><label for="dc">Correo (único en toda la plataforma)</label>
              <input id="dc" class="entrada" type="email" formControlName="correo" maxlength="150" autocomplete="off"></div>
            <div class="campo"><label for="dcc">Repite el correo</label>
              <input id="dcc" class="entrada" type="email" formControlName="confirmarCorreo" maxlength="150" autocomplete="off"></div>
            <div class="campo"><label for="dp">Clave (12 o más caracteres, con letras y números)</label>
              <input id="dp" class="entrada" type="password" formControlName="password" autocomplete="new-password"></div>
            <div class="campo"><label for="dpc">Repite la clave</label>
              <input id="dpc" class="entrada" type="password" formControlName="confirmarPassword" autocomplete="new-password"></div>
          </div>
          @if (duenoForm.hasError('noCoincide') && duenoForm.controls.confirmarCorreo.dirty && duenoForm.controls.confirmarPassword.dirty) {
            <div class="aviso ambar" role="alert">El correo y la clave escritos otra vez tienen que ser iguales.</div>
          }
        </section>
      </form>
      <button pie type="button" class="boton" (click)="agregandoDueno.set(null)">Cancelar</button>
      <button pie type="submit" form="form-dueno" class="boton primario" [disabled]="trabajando() || duenoForm.invalid">Crear dueño</button>
    </sc-ventana-vidrio>

    @if (restableciendo(); as r) {
      <sc-restablecer-dueno [nombre]="r.dueno.nombre ?? ''" [correo]="r.dueno.correo ?? ''" [trabajando]="trabajando()" [error]="errorVentana()"
                            (confirmar)="restablecerClave($event)" (cancelar)="restableciendo.set(null)" />
    }

    <sc-ventana-vidrio [abierta]="confirmando() !== null" [titulo]="confirmando()?.titulo ?? ''" [bloquearCierre]="trabajando()" [bloquearEscape]="trabajando()" (cerrar)="confirmando.set(null)">
      <p class="texto-confirmar">{{ confirmando()?.texto }}</p>
      <button pie type="button" class="boton" (click)="confirmando.set(null)">Cancelar</button>
      <button pie type="button" class="boton" [disabled]="trabajando()" [class.peligro]="confirmando()?.peligro" [class.primario]="!confirmando()?.peligro" (click)="confirmar()">{{ confirmando()?.boton }}</button>
    </sc-ventana-vidrio>
  `,
  styles: `
    .pagina { display: flex; flex-direction: column; gap: 20px; }
    h1, h2, p { margin: 0 0 8px; }
    h3 { margin: 20px 0 8px; font-size: 14px; font-weight: 600; color: var(--sc-texto-2, #57534e); }
    .separador { border: 0; border-top: 1px solid var(--sc-borde, #e6e6e6); margin: 20px 0 0; }
    .crece { flex: 1 1 240px; }
    .margen { margin-top: 12px; }
    .filtros-grupos { align-items: flex-end; }
    .titulo-grupo { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
    .nombre-grupo { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
    .nombre-grupo h2, .tarjeta .nombre-grupo h2 { margin: 0; font-size: 20px; font-weight: 600; }
    .icono-grupo { font-size: 24px; color: var(--sc-texto-2, #57534e); }
    .acciones-grupo { display: flex; gap: 8px; flex-wrap: wrap; }
    .tarjeta.vacio-grupo { border: 1.5px dashed var(--sc-borde-fuerte, #d0d0d0); background: #f7f7f7; }
    .linea { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; padding: 10px 0; border-top: 1px solid #f0f0f0; }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 6px; }
    .fila { align-items: flex-end; }
    .acciones { display: flex; gap: 8px; justify-content: flex-end; flex-wrap: wrap; }
    .ayuda { display: block; margin-top: 4px; }
    .pie-vacio { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; margin-top: 16px; padding-top: 12px; border-top: 1px solid #f0f0f0; }
    .solo-lector { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .texto-confirmar { margin: 0; }
  `,
})
export class Grupos implements OnInit {
  private readonly servicio = inject(PlataformaService);
  private readonly avisos = inject(Avisos);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly grupos = signal<GrupoPlataforma[] | null>(null);
  protected readonly empresas = signal<EmpresaPlataforma[]>([]);
  protected readonly trabajando = signal(false);
  /** Último error del backend (p. ej. {@code TRASLADOS_EN_TRANSITO}), con su texto legible. */
  protected readonly error = signal<string | null>(null);
  /** Texto del buscador. */
  protected readonly busqueda = signal('');
  /** Filtro elegido: todos, con sedes o vacíos. */
  protected readonly filtro = signal<FiltroGrupos>('todos');
  /** Empresa elegida en el selector de cada grupo. */
  protected readonly elegida = signal<Record<number, number | null>>({});
  /** Grupo que se está renombrando (ventana abierta). */
  protected readonly renombrando = signal<GrupoPlataforma | null>(null);
  /** Nombre escrito en la ventana de renombrar. */
  protected readonly nombreNuevo = signal('');
  /** Error del servidor mostrado dentro de la ventana abierta (renombrar o agregar dueño); la ventana no se cierra. */
  protected readonly errorVentana = signal<string | null>(null);
  /** Grupo al que se une una empresa existente (ventana abierta). */
  protected readonly uniendo = signal<GrupoPlataforma | null>(null);
  /** Grupo al que se agrega otro dueño (ventana abierta). */
  protected readonly agregandoDueno = signal<GrupoPlataforma | null>(null);
  /** Dueño al que se le restablece la clave y su grupo (ventana abierta). */
  protected readonly restableciendo = signal<{ grupo: GrupoPlataforma; dueno: SuperAdmin } | null>(null);
  /** Acción pendiente de confirmar (ventana de confirmación abierta). */
  protected readonly confirmando = signal<Confirmacion | null>(null);

  /** Datos de cada empresa de la consola (estado, vencimiento, NIT), por id. */
  private readonly empresaPorId = computed(() => new Map(this.empresas().map(e => [e.id!, e])));

  /** Grupo al que ya pertenece cada empresa (para avisar al moverla). */
  private readonly grupoDe = computed(() => {
    const m = new Map<number, string>();
    for (const g of this.grupos() ?? []) {
      for (const e of g.empresas ?? []) {
        m.set(e.id!, g.nombre!);
      }
    }
    return m;
  });

  /** Grupos que pasan el buscador y el filtro. */
  protected readonly visibles = computed(() => {
    const texto = this.busqueda().trim().toLowerCase();
    return (this.grupos() ?? []).filter(g => {
      const tieneSedes = (g.empresas ?? []).length > 0;
      if ((this.filtro() === 'con' && !tieneSedes) || (this.filtro() === 'vacios' && tieneSedes)) {
        return false;
      }
      return !texto || this.textosDe(g).some(t => t.toLowerCase().includes(texto));
    });
  });

  /** Formulario del nuevo dueño: correo y clave se escriben dos veces (D55). */
  protected readonly duenoForm = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(150)]],
    correo: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    confirmarCorreo: ['', Validators.required],
    // la misma regla del backend: 12 a 72 caracteres con al menos una letra y un número
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72), Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/)]],
    confirmarPassword: ['', Validators.required],
  }, { validators: confirmacionesIguales });

  ngOnInit(): void {
    this.servicio.empresas().subscribe({ next: l => this.empresas.set(l), error: e => this.avisos.error(e) });
    this.cargar();
  }

  /** @returns {@code true} si hay texto o un filtro puesto (para el mensaje de lista vacía) */
  protected hayFiltro(): boolean {
    return this.busqueda().trim() !== '' || this.filtro() !== 'todos';
  }

  /**
   * @param g grupo
   * @returns textos por los que se busca: el grupo, sus sedes (nombre, razón social, NIT) y sus dueños (nombre, correo)
   */
  private textosDe(g: GrupoPlataforma): string[] {
    const sedes = (g.empresas ?? []).flatMap(e => {
      const d = this.empresaPorId().get(e.id!);
      return [e.razonSocial ?? '', d?.nombreComercial ?? '', d?.nit ?? ''];
    });
    const duenos = (g.superAdmins ?? []).flatMap(s => [s.nombre ?? '', s.correo ?? '']);
    return [g.nombre ?? '', ...sedes, ...duenos];
  }

  /** @param id empresa; @returns sus datos de la lista de la consola (estado, vencimiento, NIT), si ya llegaron */
  protected datosSede(id: number): EmpresaPlataforma | undefined {
    return this.empresaPorId().get(id);
  }

  /** @param id empresa; @param razonSocial respaldo; @returns el nombre comercial, o la razón social si no tiene */
  protected nombreSede(id: number, razonSocial?: string): string {
    return this.empresaPorId().get(id)?.nombreComercial || razonSocial || '';
  }

  /**
   * @param g grupo
   * @returns empresas de la consola que todavía no están en ese grupo
   */
  protected disponibles(g: GrupoPlataforma): EmpresaPlataforma[] {
    const dentro = new Set((g.empresas ?? []).map(e => e.id));
    return this.empresas().filter(e => !dentro.has(e.id));
  }

  /** @param id empresa; texto que avisa si ya está en otro grupo (moverla la saca del anterior) */
  protected etiquetaOtroGrupo(id: number): string {
    const otro = this.grupoDe().get(id);
    return otro ? ` (hoy en «${otro}»)` : '';
  }

  /** @param grupoId grupo; @param empresaId empresa elegida en su selector */
  protected elegir(grupoId: number, empresaId: number | null): void {
    this.elegida.update(m => ({ ...m, [grupoId]: empresaId }));
  }

  /** @param g grupo; @returns {@code true} si se puede eliminar: sin empresas, sin dueños y sin traslados */
  protected puedeEliminar(g: GrupoPlataforma): boolean {
    return !(g.empresas ?? []).length && !(g.superAdmins ?? []).length && !g.tieneTraslados;
  }

  /** @param g grupo vacío que no se puede eliminar; @returns por qué */
  protected motivoNoEliminar(g: GrupoPlataforma): string {
    if ((g.superAdmins ?? []).length) {
      return 'No se puede eliminar: tiene dueños (aunque estén desactivados).';
    }
    return 'No se puede eliminar: tiene traslados registrados.';
  }

  /** @param g grupo que se renombra (abre la ventana con su nombre actual) */
  protected abrirRenombrar(g: GrupoPlataforma): void {
    this.nombreNuevo.set(g.nombre ?? '');
    this.errorVentana.set(null);
    this.renombrando.set(g);
  }

  /** Guarda el nombre escrito; si otro grupo ya se llama así, el servidor responde 409 y se muestra el mensaje. */
  protected renombrar(): void {
    const g = this.renombrando();
    const nombre = this.nombreNuevo().trim();
    if (!g || !nombre || this.trabajando()) {
      return;
    }
    this.ejecutar(this.servicio.renombrarGrupo(g.id!, nombre), () => {
      this.renombrando.set(null);
      this.avisos.ok('Grupo renombrado.');
    }, m => this.errorVentana.set(m));
  }

  /** @param g grupo; @param empresaId sede que saldría del grupo (pide confirmación) */
  protected pedirQuitar(g: GrupoPlataforma, empresaId: number): void {
    this.confirmando.set({
      titulo: 'Quitar del grupo',
      texto: `«${this.nombreSede(empresaId)}» saldrá de «${g.nombre}». La sede pasará a un grupo propio y quedará sin dueño hasta que le agregues uno.`,
      boton: 'Quitar del grupo', peligro: true,
      accion: () => this.quitar(empresaId),
    });
  }

  /** @param empresaId empresa que sale de su grupo */
  protected quitar(empresaId: number): void {
    this.ejecutar(this.servicio.asignarEmpresa(empresaId, null), () => this.avisos.ok('Empresa fuera del grupo.'));
  }

  /** @param g grupo al que se une una empresa existente (abre la ventana sin elección previa) */
  protected abrirUnir(g: GrupoPlataforma): void {
    this.elegir(g.id!, null);
    this.errorVentana.set(null);
    this.uniendo.set(g);
  }

  /** @param g grupo al que se une la empresa elegida; si viene de otro grupo, avisa antes */
  protected pedirUnir(g: GrupoPlataforma): void {
    const empresaId = this.elegida()[g.id!];
    if (!empresaId) {
      return;
    }
    const otro = this.grupoDe().get(empresaId);
    if (!otro) {
      this.asignar(g.id!);
      return;
    }
    this.confirmando.set({
      titulo: 'Unir empresa de otro grupo',
      texto: `«${this.nombreSede(empresaId)}» hoy está en «${otro}». Al unirla a «${g.nombre}» sale de ese grupo. Sus dueños actuales perderán el acceso a ella y entrarán los de este grupo.`,
      boton: 'Unir', peligro: false,
      accion: () => this.asignar(g.id!),
    });
  }

  /** @param grupoId grupo al que se asigna la empresa elegida en su selector */
  protected asignar(grupoId: number): void {
    const empresaId = this.elegida()[grupoId];
    if (empresaId) {
      this.ejecutar(this.servicio.asignarEmpresa(empresaId, grupoId), () => {
        this.elegir(grupoId, null);
        this.uniendo.set(null);
        this.avisos.ok('Empresa unida al grupo.');
      }, m => this.errorVentana.set(m));
    }
  }

  /** @param g grupo vacío que se elimina (pide confirmación) */
  protected pedirEliminar(g: GrupoPlataforma): void {
    this.confirmando.set({
      titulo: 'Eliminar grupo',
      texto: `Se eliminará el grupo «${g.nombre}». Está vacío, así que no se pierde ninguna empresa ni usuario.`,
      boton: 'Eliminar grupo', peligro: true,
      accion: () => this.eliminar(g.id!),
    });
  }

  /** @param id grupo vacío; el servidor responde 409 {@code GRUPO_CON_DATOS} si dejó de estarlo */
  protected eliminar(id: number): void {
    this.ejecutar(this.servicio.eliminarGrupo(id), () => this.avisos.ok('Grupo eliminado.'));
  }

  /** @param g grupo al que se agrega el dueño (abre la ventana con el formulario limpio) */
  protected abrirDueno(g: GrupoPlataforma): void {
    this.duenoForm.reset();
    this.errorVentana.set(null);
    this.agregandoDueno.set(g);
  }

  /** Crea al dueño con el correo y la clave escritos dos veces; el servidor vuelve a comprobarlas. */
  protected crearDueno(): void {
    const g = this.agregandoDueno();
    if (!g || this.duenoForm.invalid || this.trabajando()) {
      return;
    }
    const v = this.duenoForm.getRawValue();
    this.ejecutar(this.servicio.crearSuperAdmin(g.id!, {
      nombre: v.nombre.trim(), correo: v.correo.trim(), password: v.password,
      confirmarCorreo: v.confirmarCorreo.trim(), confirmarPassword: v.confirmarPassword,
    }), () => {
      this.agregandoDueno.set(null);
      this.duenoForm.reset();
      this.avisos.ok('Dueño creado. En su primer ingreso configura el segundo factor.');
    }, m => this.errorVentana.set(m));
  }

  /** @param g grupo; @param s dueño que se activa o desactiva (desactivarlo corta sus sesiones, por eso pide confirmación) */
  protected pedirCambiarEstado(g: GrupoPlataforma, s: SuperAdmin): void {
    if (!s.activo) {
      this.cambiarEstado(g, s);
      return;
    }
    this.confirmando.set({
      titulo: 'Desactivar dueño',
      texto: `${s.nombre} dejará de entrar a las sedes del grupo y se cortarán sus sesiones abiertas.`,
      boton: 'Desactivar', peligro: true,
      accion: () => this.cambiarEstado(g, s),
    });
  }

  /** @param g grupo; @param s dueño que se activa o desactiva */
  protected cambiarEstado(g: GrupoPlataforma, s: SuperAdmin): void {
    this.ejecutar(this.servicio.estadoSuperAdmin(g.id!, s.id!, !s.activo), () =>
      this.avisos.ok(s.activo ? 'Dueño desactivado.' : 'Dueño activado.'));
  }

  /** @param g grupo; @param s dueño al que se le restablece la clave (abre la ventana) */
  protected abrirRestablecerClave(g: GrupoPlataforma, s: SuperAdmin): void {
    this.errorVentana.set(null);
    this.restableciendo.set({ grupo: g, dueno: s });
  }

  /**
   * Restablece la clave del dueño de la ventana (corta sus sesiones en todas las sedes; la clave no se vuelve a mostrar).
   *
   * @param datos clave nueva con su confirmación y si se reinicia el segundo factor
   */
  protected restablecerClave(datos: RestablecerDueno): void {
    const r = this.restableciendo();
    if (!r || this.trabajando()) {
      return;
    }
    this.ejecutar(this.servicio.restablecerDueno(r.grupo.id!, r.dueno.id!, datos), () => {
      this.restableciendo.set(null);
      this.avisos.ok('Clave del dueño restablecida. Díselo por un medio seguro.');
    }, m => this.errorVentana.set(m));
  }

  /** @param g grupo; @param s dueño al que se le reinicia el segundo factor (corta sus sesiones, por eso pide confirmación) */
  protected pedirReiniciarMfa(g: GrupoPlataforma, s: SuperAdmin): void {
    this.confirmando.set({
      titulo: 'Reiniciar segundo factor',
      texto: `${s.nombre} tendrá que configurar de nuevo su segundo factor en el próximo ingreso y se cortarán sus sesiones abiertas.`,
      boton: 'Reiniciar', peligro: true,
      accion: () => this.reiniciarMfa(g, s),
    });
  }

  /** @param g grupo; @param s dueño al que se le reinicia el segundo factor */
  protected reiniciarMfa(g: GrupoPlataforma, s: SuperAdmin): void {
    this.ejecutar(this.servicio.reiniciarMfaSuperAdmin(g.id!, s.id!), () =>
      this.avisos.ok('Segundo factor reiniciado. Lo configura de nuevo en su próximo ingreso.'));
  }

  /** Cierra la ventana de confirmación y ejecuta la acción que estaba esperando. */
  protected confirmar(): void {
    const c = this.confirmando();
    this.confirmando.set(null);
    c?.accion();
  }

  private cargar(): void {
    this.servicio.grupos().subscribe({
      next: l => this.grupos.set(l),
      error: e => {
        this.grupos.set([]);
        this.error.set(mensajeError(e));
      },
    });
  }

  /**
   * Ejecuta una acción, muestra su error (si falla) en el aviso fijo y recarga la lista al terminar bien.
   *
   * @param accion    llamada al servidor
   * @param alExito   qué hacer al terminar bien
   * @param alFallar  si se da (acciones con ventana abierta), recibe el mensaje y lo muestra dentro de la ventana; si no,
   *                  el error va al aviso fijo y al aviso emergente (para que se vea aunque el grupo esté abajo)
   */
  private ejecutar(accion: Observable<unknown>, alExito: () => void, alFallar?: (mensaje: string) => void): void {
    this.trabajando.set(true);
    this.error.set(null);
    accion.subscribe({
      next: () => {
        this.trabajando.set(false);
        alExito();
        this.cargar();
      },
      error: e => {
        this.trabajando.set(false);
        if (alFallar) {
          alFallar(mensajeError(e));
        } else {
          this.error.set(mensajeError(e));
          this.avisos.error(e);
        }
      },
    });
  }
}
