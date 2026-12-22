import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { MedioPago, ResultadoMedio, SemaforoArqueo, Turno } from '../../../core/api/modelos';
import { CajaService, ConteoArqueo } from '../../../core/servicios/caja.service';
import { Avisos } from '../../../core/ui/avisos';
import { Cifra } from '../../../core/ui/cifra';
import { MEDIOS } from '../caja';
import { ConteoEfectivo, ConteoEscrito } from './conteo-efectivo';

/**
 * Prearqueo a ciegas del turno (spec 066, reemplaza al "cierre ciego"). La persona cuenta todo sin ver lo esperado y el
 * servidor responde solo "cuadra" o "no cuadra" por medio: esta pantalla nunca pinta un monto que venga del servidor
 * antes de cerrar (solo el resultado, si hay soporte y cuántos recuentos quedan). Tiene hasta tres intentos; los medios
 * que cuadran quedan fijos. Al final cierra con el arqueo final ("Cerrar turno") o, si algo no cuadra, "Cerrar con
 * diferencia". Los soportes (cierre del datáfono, reporte del banco) son opcionales.
 */
@Component({
  selector: 'sc-prearqueo',
  imports: [Cifra, FormsModule, ConteoEfectivo],
  template: `
    <section class="tarjeta">
      <h2>Prearqueo</h2>
      <p class="sub">Cuente todo sin ver cuánto debería haber. El sistema le dirá qué medio cuadra y cuál no.</p>

      @if (cargando()) {
        <p class="cargando">Buscando su arqueo…</p>
      } @else {
        @if (semaforo(); as s) {
          @if (!s.todoCuadra && s.recuentosRestantes) {
            <p class="aviso ambar" role="status" data-prueba="restantes">Te quedan {{ s.recuentosRestantes }} {{ s.recuentosRestantes === 1 ? 'recuento' : 'recuentos' }}.</p>
          } @else if (!s.todoCuadra) {
            <p class="aviso ambar" role="status" data-prueba="restantes">No quedan recuentos: cierre con la diferencia.</p>
          } @else {
            <p class="aviso verde" role="status">Todo cuadra.</p>
          }
        }

        <div class="medio" data-medio="EFECTIVO">
          <div class="cabeza"><strong>{{ textoMedio('EFECTIVO') }}</strong>
            @if (resultado('EFECTIVO'); as r) { <span class="chip" [class.verde]="r === 'CUADRA'" [class.rojo]="r === 'NO_CUADRA'" data-prueba="sello-EFECTIVO">{{ sello(r) }}</span> }
          </div>
          @if (resultado('EFECTIVO') !== 'CUADRA') {
            @for (v of [vuelta()]; track v) { <sc-conteo-efectivo (cambio)="efectivo.set($event)" /> }
          }
        </div>

        <div class="medios">
          @for (m of otros; track m) {
            <div class="medio" [attr.data-medio]="m">
              <div class="cabeza"><strong>{{ textoMedio(m) }}</strong>
                @if (resultado(m); as r) { <span class="chip" [class.verde]="r === 'CUADRA'" [class.rojo]="r === 'NO_CUADRA'" [attr.data-prueba]="'sello-' + m">{{ sello(r) }}</span> }
                @if (conSoporte(m)) { <span class="chip verde" [attr.data-prueba]="'soporte-' + m">Con soporte</span> }
              </div>
              @if (resultado(m) !== 'CUADRA') {
                @for (v of [vuelta()]; track v) {
                  <div class="campo"><label [for]="'cc-' + m">{{ textoMedio(m) }} contado</label>
                    <input scCifra [id]="'cc-' + m" min="0" class="entrada" [ngModel]="contado()[m] ?? null" (ngModelChange)="contar(m, $event)"></div>
                }
              }
              <label class="adjuntar texto-chico">Adjuntar soporte
                <input type="file" accept=".pdf,.png,.jpg,.jpeg,.webp" [attr.aria-label]="'Adjuntar soporte de ' + textoMedio(m)"
                  [disabled]="subiendo()" (change)="elegirArchivo(m, $event)"></label>
              <span class="texto-chico texto-2">Cierre del datáfono o reporte del banco, no el comprobante del cliente</span>
            </div>
          }
        </div>

        @if (!semaforo()?.todoCuadra) {
          <div class="campo ancho"><label for="cc-obs">Nota general</label>
            <input id="cc-obs" class="entrada" maxlength="500" placeholder="Opcional" [ngModel]="observacion()" (ngModelChange)="observacion.set($event)"></div>
        }

        <div class="botones">
          @if (!semaforo()) {
            <button type="button" class="boton primario" [disabled]="!puedeEnviar() || enviando()" (click)="enviar()">Enviar conteo</button>
          } @else if (semaforo()!.todoCuadra) {
            <button type="button" class="boton primario" [disabled]="enviando()" (click)="cerrar(false)">Cerrar turno</button>
          } @else {
            @if (semaforo()!.recuentosRestantes) {
              <button type="button" class="boton primario" [disabled]="!puedeEnviar() || enviando()" (click)="enviar()">Recontar</button>
            }
            <button type="button" class="boton peligro" [disabled]="enviando()" (click)="cerrar(true)">Cerrar con diferencia</button>
          }
        </div>
      }
    </section>
  `,
  styles: `
    h2 { margin: 0 0 8px; }
    .sub { display: block; font-size: 12px; color: var(--sc-texto-2); }
    .medios { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 12px; margin: 12px 0; }
    .medio { display: grid; gap: 6px; align-content: start; margin: 12px 0; }
    .medios .medio { margin: 0; padding: 12px; border: 1px solid var(--sc-borde-tinta); border-radius: 12px; }
    .cabeza { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
    .adjuntar { display: grid; gap: 4px; }
    .botones { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
  `,
})
export class Prearqueo implements OnInit {
  private readonly caja = inject(CajaService);
  private readonly avisos = inject(Avisos);

  /** Turno que se cuenta. */
  readonly turnoId = input.required<number>();
  /** Ya está en arqueo: al iniciar se pide el semáforo guardado (retomar tras recargar, D80). */
  readonly enArqueo = input(false);
  /** El turno quedó cerrado, con lo esperado y las diferencias (ya se pueden mostrar). */
  readonly cerrado = output<Turno>();
  /** Llegó el primer semáforo: el turno pasó a "En arqueo". */
  readonly iniciado = output<SemaforoArqueo>();

  /** Medios que no son efectivo: se escriben con una cifra y admiten soporte (se leen aquí y no al cargar el módulo: import circular con caja). */
  protected readonly otros = (Object.keys(MEDIOS) as MedioPago[]).filter(m => m !== 'EFECTIVO');
  protected readonly semaforo = signal<SemaforoArqueo | null>(null);
  protected readonly cargando = signal(false);
  protected readonly efectivo = signal<ConteoEscrito>({ conteo: [], contoAlgo: false });
  protected readonly contado = signal<Partial<Record<MedioPago, number>>>({});
  protected readonly observacion = signal('');
  protected readonly enviando = signal(false);
  protected readonly subiendo = signal(false);
  /** Medios a los que se adjuntó un soporte en esta pantalla. */
  protected readonly subidos = signal<readonly MedioPago[]>([]);
  /** Cambia con cada semáforo nuevo: reinicia los campos de los medios que hay que volver a contar. */
  protected readonly vuelta = computed(() => this.semaforo()?.intento ?? 0);

  /** Medios que hay que contar ahora: los cinco al principio y, después, solo los que no cuadran. */
  private readonly pendientes = computed<MedioPago[]>(() => {
    const s = this.semaforo();
    return s ? (s.medios ?? []).filter(x => x.resultado === 'NO_CUADRA').map(x => x.medio!) : [...this.otros, 'EFECTIVO'];
  });
  /** Hay algo escrito en todos los medios que faltan. */
  protected readonly puedeEnviar = computed(() => this.pendientes().every(m =>
    m === 'EFECTIVO' ? this.efectivo().contoAlgo : this.contado()[m] != null));

  ngOnInit(): void {
    if (this.enArqueo()) {
      this.cargando.set(true);
      this.caja.semaforo(this.turnoId()).subscribe({
        next: s => {
          this.cargando.set(false);
          this.recibir(s);
        },
        error: e => {
          this.cargando.set(false);
          this.avisos.error(e);
        },
      });
    }
  }

  /** @param m medio @returns resultado del último semáforo (null si aún no hay) */
  protected resultado(m: MedioPago): ResultadoMedio | null {
    return this.semaforo()?.medios?.find(x => x.medio === m)?.resultado ?? null;
  }

  /** @param r resultado @returns texto del sello */
  protected sello(r: ResultadoMedio): string {
    return r === 'CUADRA' ? 'Cuadra' : 'No cuadra, vuelve a contar';
  }

  /** @param m medio @returns si ya tiene soporte (guardado o subido ahora) */
  protected conSoporte(m: MedioPago): boolean {
    return this.subidos().includes(m) || (this.semaforo()?.medios?.find(x => x.medio === m)?.tieneSoporte ?? false);
  }

  /** @param m medio; @param valor contado (null = vacío) */
  protected contar(m: MedioPago, valor: number | null): void {
    this.contado.update(c => ({ ...c, [m]: valor ?? undefined }));
  }

  /** Manda el conteo: el primer envío con todos los medios; los recuentos, solo con los que no cuadran. */
  protected enviar(): void {
    const primero = this.semaforo() == null;
    const datos = this.armar();
    this.enviando.set(true);
    this.caja.prearqueo(this.turnoId(), datos).subscribe({
      next: s => {
        this.enviando.set(false);
        this.recibir(s);
        if (primero) {
          this.iniciado.emit(s);
        }
      },
      error: e => {
        this.enviando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param conDiferencia true si se cierra aunque algún medio no cuadre (pide confirmar) */
  protected cerrar(conDiferencia: boolean): void {
    if (conDiferencia && !window.confirm('El turno quedará por aprobar: un supervisor revisará la diferencia. ¿Cerrar con diferencia?')) {
      return;
    }
    this.enviando.set(true);
    this.caja.confirmarArqueo(this.turnoId(), this.observacion().trim() || null, conDiferencia).subscribe({
      next: t => {
        this.enviando.set(false);
        this.cerrado.emit(t);
      },
      error: e => {
        this.enviando.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param m medio; @param evento cambio del selector de archivo */
  protected elegirArchivo(m: MedioPago, evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    if (archivo) {
      this.subir(m, archivo);
    }
    entrada.value = '';
  }

  /** @param m medio; @param archivo cierre del datáfono o reporte del banco (PDF o imagen) */
  protected subir(m: MedioPago, archivo: File): void {
    this.subiendo.set(true);
    this.caja.subirSoporte(this.turnoId(), m, archivo).subscribe({
      next: () => {
        this.subiendo.set(false);
        this.subidos.update(l => [...l, m]);
      },
      error: e => {
        this.subiendo.set(false);
        this.avisos.error(e);
      },
    });
  }

  /** @param m medio @returns texto */
  protected textoMedio(m: MedioPago): string {
    return MEDIOS[m];
  }

  /** @param s semáforo nuevo: se guarda y se limpian los campos para el siguiente recuento */
  private recibir(s: SemaforoArqueo): void {
    this.semaforo.set(s);
    this.efectivo.set({ conteo: [], contoAlgo: false });
    this.contado.set({});
  }

  /** @returns el conteo a enviar: los medios pendientes (el efectivo sin filas va como total 0) */
  private armar(): ConteoArqueo {
    const pendientes = this.pendientes();
    const otros: Partial<Record<MedioPago, number>> = {};
    this.otros.filter(m => pendientes.includes(m)).forEach(m => (otros[m] = this.contado()[m] ?? 0));
    const conEfectivo = pendientes.includes('EFECTIVO');
    const conteo = conEfectivo ? this.efectivo().conteo : [];
    return {
      contadoEfectivo: conEfectivo && !conteo.length ? 0 : null,
      contadoOtros: otros,
      observacion: this.observacion().trim() || null,
      conteo: conteo.length ? conteo : null,
    };
  }
}
