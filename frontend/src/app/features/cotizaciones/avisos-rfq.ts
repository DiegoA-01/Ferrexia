import { Component, OnInit, inject, input, signal } from '@angular/core';

import { AvisoProveedor } from '../../core/api/modelos';
import { FechaPipe } from '../../core/formato/formato';
import { CotizacionesService } from '../../core/servicios/cotizaciones.service';
import { Avisos } from '../../core/ui/avisos';

/**
 * Spec 051: qué se le avisó a cada proveedor de la RFQ y de sus órdenes (invitación, cancelación, cotización
 * seleccionada o no, orden emitida, actualizada o enviada en PDF), por qué medio salió y el texto para WhatsApp.
 */
@Component({
  selector: 'sc-avisos-rfq',
  imports: [FechaPipe],
  template: `
    <section class="tarjeta sin-relleno avisos-rfq">
      <div class="cabeza">
        <h2><span class="material-symbols-outlined">campaign</span> Avisos a los proveedores</h2>
        <p class="texto-chico texto-2">Lo que se le envió a cada proveedor. Si no tiene correo, copie el texto y mándelo por WhatsApp.</p>
      </div>
      @if (lista(); as l) {
        @if (l.length) {
          <ul class="lista">
            @for (a of l; track a.id) {
              <li>
                <div class="que">
                  <span class="texto-chico texto-2">{{ a.creadoEn | fecha: 'hora' }} · {{ a.proveedor }}</span>
                  <strong>{{ a.asunto }}</strong>
                  <span class="texto-chico">{{ a.mensaje }}</span>
                  <span class="chip" [class.verde]="a.medio === 'EMAIL'" [class.ambar]="a.medio !== 'EMAIL'">{{ medio(a) }}</span>
                </div>
                <div class="botones">
                  <button type="button" class="boton chico" (click)="copiar(a)"><span class="material-symbols-outlined">content_copy</span>Copiar texto</button>
                  <a class="boton chico" target="_blank" rel="noopener" [href]="whatsapp(a)"><span class="material-symbols-outlined">chat</span>WhatsApp</a>
                </div>
              </li>
            }
          </ul>
        } @else {
          <p class="texto-chico texto-2 vacio">Todavía no se le ha avisado nada a ningún proveedor.</p>
        }
      } @else {
        <p class="texto-chico texto-2 vacio">Cargando avisos…</p>
      }
    </section>
  `,
  styles: `
    .avisos-rfq .cabeza { padding: 16px 16px 8px; }
    .avisos-rfq h2 { display: flex; align-items: center; gap: 6px; margin: 0 0 4px; }
    .lista { list-style: none; margin: 0; padding: 0; }
    .lista li { display: flex; flex-wrap: wrap; gap: 8px 16px; align-items: center; justify-content: space-between;
      padding: 12px 16px; border-top: 1px solid var(--borde, #e5e7eb); }
    .que { display: flex; flex-direction: column; gap: 2px; min-width: 0; flex: 1 1 320px; }
    .que .chip { align-self: flex-start; margin-top: 4px; }
    .botones { display: flex; flex-wrap: wrap; gap: 6px; }
    .botones .material-symbols-outlined { font-size: 18px; }
    .vacio { padding: 0 16px 16px; }
  `,
})
export class AvisosRfq implements OnInit {
  private readonly servicio = inject(CotizacionesService);
  private readonly avisos = inject(Avisos);

  /** RFQ cuyos avisos se muestran. */
  readonly rfqId = input.required<number>();

  protected readonly lista = signal<AvisoProveedor[] | null>(null);

  ngOnInit(): void {
    this.servicio.avisosProveedor(this.rfqId()).subscribe({
      next: l => this.lista.set(l),
      error: e => {
        this.lista.set([]);
        this.avisos.error(e);
      },
    });
  }

  /** @param a aviso @returns cómo salió, dicho para compras */
  protected medio(a: AvisoProveedor): string {
    switch (a.medio) {
      case 'EMAIL': return `Enviado a ${a.destino}`;
      case 'SIN_CORREO': return 'Sin correo: envíelo por WhatsApp';
      default: return 'Correo apagado en la configuración: envíelo a mano';
    }
  }

  /** @param a aviso; copia el texto al portapapeles */
  protected copiar(a: AvisoProveedor): void {
    navigator.clipboard?.writeText(this.texto(a)).then(
      () => this.avisos.ok('Texto copiado.'),
      () => this.avisos.ok('No se pudo copiar: selecciónelo y cópielo a mano.'),
    );
  }

  /** @param a aviso @returns enlace de WhatsApp con el texto listo (el número se elige en WhatsApp) */
  protected whatsapp(a: AvisoProveedor): string {
    return `https://wa.me/?text=${encodeURIComponent(this.texto(a))}`;
  }

  private texto(a: AvisoProveedor): string {
    return `Hola ${a.proveedor}, ${a.asunto}. ${a.mensaje}`;
  }
}
