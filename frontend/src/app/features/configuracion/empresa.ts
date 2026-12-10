import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { EmpresaCambios } from '../../core/api/modelos';
import { ConfiguracionService } from '../../core/servicios/configuracion.service';
import { Avisos } from '../../core/ui/avisos';
import { SesionService } from '../../core/sesion/sesion.service';

import { Cifra } from '../../core/ui/cifra';
/**
 * Datos generales de la empresa y sus reglas de negocio: tope de anticipos, tolerancia del cruce de tres vías y
 * plazo (SLA) para aprobar. Solo el administrador de la empresa los cambia; queda en la auditoría.
 */
@Component({
  selector: 'sc-config-empresa',
  imports: [Cifra, FormsModule, RouterLink],
  template: `
    <div class="pagina">
      <div>
        <p class="migas"><a routerLink="/app/inicio">Inicio</a> / <a routerLink="/app/configuracion">Configuración</a> / Datos de la empresa</p>
        <div class="encabezado"><div><h1>Datos y reglas de la empresa</h1>
          <p>Lo que identifica a la empresa y las reglas que el sistema aplica en cada compra. Cada cambio queda en la auditoría.</p></div></div>
      </div>
      <section class="tarjeta">
      <h3>Datos de la empresa</h3>
      <div class="formulario dos">
        <div class="campo"><label for="rs">Razón social</label><input id="rs" class="entrada" disabled [ngModel]="razonSocial()">
          <span class="ayuda">Para cambiarla, comunícate con Ferrexia.</span></div>
        <div class="campo"><label for="nit">NIT</label><input id="nit" class="entrada" disabled [ngModel]="nit()">
          <span class="ayuda">Para cambiarlo, comunícate con Ferrexia.</span></div>
        <div class="campo"><label for="dir">Dirección principal</label><input id="dir" class="entrada" [ngModel]="datos().direccionPrincipal" (ngModelChange)="cambiar('direccionPrincipal', $event)"></div>
        <div class="campo"><label for="mon">Moneda</label><input id="mon" class="entrada" disabled [ngModel]="datos().monedaBase">
          <span class="ayuda">Por ahora todo se maneja en pesos colombianos (COP).</span></div>
      </div>
      <h3 class="separa">Perfil comercial</h3>
      <p class="texto-chico texto-2">Se imprime en el tiquete de venta y en los PDF de órdenes y reportes.</p>
      <div class="formulario dos">
        <div class="campo"><label for="nc">Nombre comercial</label><input id="nc" class="entrada" maxlength="150" [ngModel]="datos().nombreComercial" (ngModelChange)="cambiar('nombreComercial', $event)"></div>
        <div class="campo"><label for="tp">Teléfono principal</label><input id="tp" class="entrada" maxlength="20" [ngModel]="datos().telefonoPrincipal" (ngModelChange)="cambiar('telefonoPrincipal', $event)"></div>
        <div class="campo"><label for="ts">Teléfono secundario</label><input id="ts" class="entrada" maxlength="20" [ngModel]="datos().telefonoSecundario" (ngModelChange)="cambiar('telefonoSecundario', $event)"></div>
        <div class="campo"><label for="ha">Horario de atención</label><input id="ha" class="entrada" maxlength="250" [ngModel]="datos().horarioAtencion" (ngModelChange)="cambiar('horarioAtencion', $event)"></div>
        <div class="campo"><label for="pf">Pie del tiquete</label>
          <textarea id="pf" class="entrada" rows="4" [ngModel]="datos().pieFactura" (ngModelChange)="cambiar('pieFactura', $event)"></textarea>
          <span class="ayuda" [class.alerta]="pieExcedido()">{{ lineasPie() }} de 6 líneas · {{ (datos().pieFactura ?? '').length }} de 500 caracteres</span></div>
        <div class="campo"><label>Logo</label>
          @if (vistaLogo(); as url) { <img class="vista-logo" [src]="url" alt="Logo de la empresa"> }
          @else { <span class="ayuda">Sin logo.</span> }
          <div class="acciones-logo">
            <label class="boton secundario" [class.deshabilitado]="sesion.soloLectura()">Cambiar logo
              <input type="file" class="oculto" accept="image/png,image/jpeg" [disabled]="sesion.soloLectura() || trabajando()" (change)="elegirLogo($event)"></label>
            @if (vistaLogo()) { <button type="button" class="boton secundario" [disabled]="trabajando() || sesion.soloLectura()" (click)="quitarLogo()">Quitar logo</button> }
          </div>
          <span class="ayuda">PNG o JPG de hasta 256 KB.</span></div>
      </div>
      <h3 class="separa">Reglas de compra</h3>
      <div class="formulario dos">
        <div class="campo"><label for="tope">Tope de anticipos (% del total de la orden)</label>
          <input scCifra id="tope" min="0" max="100" class="entrada num" [ngModel]="datos().topeAnticipoPct" (ngModelChange)="cambiar('topeAnticipoPct', $event)"></div>
        <div class="campo"><label for="sla">Plazo para aprobar (horas)</label>
          <input scCifra [decimales]="0" id="sla" min="1" class="entrada num" [ngModel]="datos().slaAprobacionHoras" (ngModelChange)="cambiar('slaAprobacionHoras', $event)">
          <span class="ayuda">Se avisa al 80 % y al vencer se escala a la política de mayor monto.</span></div>
        <div class="campo"><label for="tpct">Tolerancia de factura (%)</label>
          <input scCifra id="tpct" min="0" class="entrada num" [ngModel]="datos().toleranciaFacturaPct" (ngModelChange)="cambiar('toleranciaFacturaPct', $event)"></div>
        <div class="campo"><label for="tmon">Tolerancia de factura (monto)</label>
          <input scCifra id="tmon" min="0" class="entrada num" [ngModel]="datos().toleranciaFacturaMonto" (ngModelChange)="cambiar('toleranciaFacturaMonto', $event)">
          <span class="ayuda">Una factura cuadra si la diferencia con lo recibido cabe en cualquiera de las dos tolerancias.</span></div>
      </div>
      <h3 class="separa">Reabastecimiento</h3>
      <p class="texto-chico texto-2">Con estos valores el plan de reabastecimiento calcula hasta cuándo pedir cada producto. Cada producto puede tener su propio plazo.</p>
      <div class="formulario dos">
        <div class="campo"><label for="plazo">Un pedido tarda en llegar (días hábiles)</label>
          <input scCifra [decimales]="0" id="plazo" min="0" max="120" class="entrada num" [ngModel]="datos().plazoEntregaDiasDefecto" (ngModelChange)="cambiar('plazoEntregaDiasDefecto', $event)">
          <span class="ayuda">Sin sábados, domingos ni festivos. Ej.: si el proveedor tarda de 6 a 7 días hábiles, pon 7.</span></div>
        <div class="campo"><label for="seg">Días de seguridad (hábiles)</label>
          <input scCifra [decimales]="0" id="seg" min="0" max="60" class="entrada num" [ngModel]="datos().diasSeguridadDefecto" (ngModelChange)="cambiar('diasSeguridadDefecto', $event)">
          <span class="ayuda">Colchón por si el pedido se demora o se vende más de lo normal.</span></div>
        <div class="campo"><label for="cob">Lo que pido debe alcanzar (días)</label>
          <input scCifra [decimales]="0" id="cob" min="1" max="365" class="entrada num" [ngModel]="datos().diasCoberturaDefecto" (ngModelChange)="cambiar('diasCoberturaDefecto', $event)">
          <span class="ayuda">Días de calendario que cubre cada pedido después de llegar.</span></div>
      </div>
      <h3 class="separa">Metas de ventas</h3>
      <div class="formulario dos">
        <div class="campo"><label for="meta">Meta de ventas diaria (opcional)</label>
          <input scCifra id="meta" min="0" class="entrada num" [ngModel]="datos().metaVentasDia" (ngModelChange)="cambiar('metaVentasDia', $event)">
          <span class="ayuda">El tablero la compara con las ventas netas del periodo. Sin meta, compara con el promedio diario de los últimos 30 días.</span></div>
      </div>
      <h3 class="separa">Precios de venta</h3>
      <label class="opcion-delegar"><input type="checkbox" [ngModel]="datos().preciosDelegadosCompras" (ngModelChange)="cambiar('preciosDelegadosCompras', $event)">
        El jefe de compras también puede fijar precios de venta</label>
      <p class="texto-chico texto-2">Si no lo marcas, solo el administrador de la empresa cambia precios. Cada cambio queda en el historial.</p>
      <button type="button" class="boton primario separa" [disabled]="trabajando() || sesion.soloLectura()" (click)="guardar()">Guardar cambios</button>
      </section>
    </div>
  `,
  styles: `h3 { margin: 0 0 12px; } .separa { margin-top: 18px; }
    .vista-logo { max-width: 200px; max-height: 80px; object-fit: contain; display: block; margin-bottom: 8px; }
    .acciones-logo { display: flex; gap: 8px; align-items: center; } .oculto { display: none; } .deshabilitado { opacity: .5; pointer-events: none; }
    .alerta { color: var(--sc-error, #b00020); }
    .opcion-delegar { display: flex; align-items: center; gap: 8px; input { accent-color: var(--sc-primario); } }`,
})
export class ConfigEmpresa implements OnInit, OnDestroy {
  private readonly servicio = inject(ConfiguracionService);
  private readonly avisos = inject(Avisos);
  protected readonly sesion = inject(SesionService);

  protected readonly datos = signal<EmpresaCambios>({ nombreComercial: '', monedaBase: 'COP' });
  /** Razón social y NIT: solo lectura, los cambia la plataforma (D58). */
  protected readonly razonSocial = signal('');
  protected readonly nit = signal('');
  /** Dirección temporal (blob) de la vista previa del logo; se libera al salir o al cambiarlo. */
  protected readonly vistaLogo = signal<string | null>(null);
  protected readonly trabajando = signal(false);

  ngOnInit(): void {
    const e = this.sesion.empresa();
    if (e) {
      this.datos.set({
        nombreComercial: e.nombreComercial ?? e.razonSocial ?? '', telefonoPrincipal: e.telefonoPrincipal ?? '',
        telefonoSecundario: e.telefonoSecundario ?? '', horarioAtencion: e.horarioAtencion ?? '', pieFactura: e.pieFactura ?? '',
        direccionPrincipal: e.direccionPrincipal, monedaBase: e.monedaBase ?? 'COP',
        topeAnticipoPct: e.topeAnticipoPct, toleranciaFacturaPct: e.toleranciaFacturaPct, toleranciaFacturaMonto: e.toleranciaFacturaMonto,
        slaAprobacionHoras: e.slaAprobacionHoras, plazoEntregaDiasDefecto: e.plazoEntregaDiasDefecto,
        diasSeguridadDefecto: e.diasSeguridadDefecto, diasCoberturaDefecto: e.diasCoberturaDefecto,
        preciosDelegadosCompras: e.preciosDelegadosCompras, metaVentasDia: e.metaVentasDia,
      });
      this.razonSocial.set(e.razonSocial ?? '');
      this.nit.set(e.nit ?? '');
      if (e.tieneLogo) {
        this.cargarLogo();
      }
    }
  }

  ngOnDestroy(): void {
    this.soltarLogo();
  }

  /** Cuántas líneas tiene el pie. */
  protected lineasPie(): number {
    const p = this.datos().pieFactura ?? '';
    return p.trim() ? p.split(/\r?\n/).length : 0;
  }

  /** El pie pasa de 6 líneas o de 500 caracteres (el servidor decide; esto solo avisa). */
  protected pieExcedido(): boolean {
    return this.lineasPie() > 6 || (this.datos().pieFactura ?? '').length > 500;
  }

  /** Baja el logo y lo muestra en la vista previa. */
  private cargarLogo(): void {
    this.servicio.logo().subscribe({
      next: blob => {
        this.soltarLogo();
        this.vistaLogo.set(URL.createObjectURL(blob));
      },
      error: () => this.soltarLogo(),
    });
  }

  /** Libera la dirección temporal de la vista previa. */
  private soltarLogo(): void {
    const url = this.vistaLogo();
    if (url) {
      URL.revokeObjectURL(url);
    }
    this.vistaLogo.set(null);
  }

  /**
   * Sube el archivo elegido como logo.
   *
   * @param evento cambio del selector de archivo
   */
  protected elegirLogo(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    entrada.value = '';
    if (!archivo) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.subirLogo(archivo).subscribe({
      next: () => {
        this.trabajando.set(false);
        this.sesion.empresa.update(e => (e ? { ...e, tieneLogo: true } : e));
        this.cargarLogo();
        this.avisos.ok('Logo actualizado.');
      },
      error: err => {
        this.trabajando.set(false);
        this.avisos.error(err);
      },
    });
  }

  /** Quita el logo, previa confirmación. */
  protected quitarLogo(): void {
    if (!window.confirm('¿Quitar el logo? Dejará de salir en el tiquete y en los PDF.')) {
      return;
    }
    this.trabajando.set(true);
    this.servicio.quitarLogo().subscribe({
      next: () => {
        this.trabajando.set(false);
        this.soltarLogo();
        this.sesion.empresa.update(e => (e ? { ...e, tieneLogo: false } : e));
        this.avisos.ok('Logo quitado.');
      },
      error: err => {
        this.trabajando.set(false);
        this.avisos.error(err);
      },
    });
  }

  /** @param campo dato de la empresa; @param valor valor escrito */
  protected cambiar<K extends keyof EmpresaCambios>(campo: K, valor: EmpresaCambios[K]): void {
    this.datos.update(d => ({ ...d, [campo]: valor }));
  }

  protected guardar(): void {
    const d = this.datos();
    if (!d.nombreComercial.trim()) {
      this.avisos.ok('El nombre comercial es obligatorio.');
      return;
    }
    this.trabajando.set(true);
    // el backend quita la meta cuando llega 0 (campo vacío); sin el campo no cambia nada
    this.servicio.actualizarEmpresa({ ...d, nombreComercial: d.nombreComercial.trim(), metaVentasDia: d.metaVentasDia || 0 }).subscribe({
      next: e => {
        this.trabajando.set(false);
        this.sesion.empresa.set(e);
        this.avisos.ok('Datos de la empresa guardados.');
      },
      error: err => {
        this.trabajando.set(false);
        this.avisos.error(err);
      },
    });
  }
}
