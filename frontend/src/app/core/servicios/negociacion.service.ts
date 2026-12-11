import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ItemChecklist, ItemPlantilla, ItemPlantillaNuevo, Negociacion, PrecioLineaNuevo } from '../api/modelos';
import { api } from '../http/api';

/**
 * Negociación de una RFQ (spec 059): precios objetivo y máximo (internos, nunca salen al proveedor) y checklist.
 * La diferencia contra el máximo la calcula el backend.
 */
@Injectable({ providedIn: 'root' })
export class NegociacionService {
  private readonly http = inject(HttpClient);

  /** @param rfqId RFQ @returns precios internos, ofertas sobre el máximo y checklist */
  obtener(rfqId: number): Observable<Negociacion> {
    return this.http.get<Negociacion>(api(`/api/rfqs/${rfqId}/negociacion`));
  }

  /** @param rfqId RFQ (borrador o abierta) @param lineas precio objetivo y máximo por línea ({@code null} borra) */
  fijarPrecios(rfqId: number, lineas: PrecioLineaNuevo[]): Observable<Negociacion> {
    return this.http.put<Negociacion>(api(`/api/rfqs/${rfqId}/negociacion/precios`), { lineas });
  }

  /** @param rfqId RFQ @param itemId ítem del checklist @param cumplido marcado o no */
  marcar(rfqId: number, itemId: number, cumplido: boolean): Observable<ItemChecklist> {
    return this.http.put<ItemChecklist>(api(`/api/rfqs/${rfqId}/negociacion/checklist/${itemId}`), { cumplido });
  }

  /** @returns la plantilla del checklist de la empresa */
  plantilla(): Observable<ItemPlantilla[]> {
    return this.http.get<ItemPlantilla[]>(api('/api/rfqs/checklist-plantilla'));
  }

  /** @param items lista completa (reemplaza la anterior) */
  guardarPlantilla(items: ItemPlantillaNuevo[]): Observable<ItemPlantilla[]> {
    return this.http.put<ItemPlantilla[]>(api('/api/rfqs/checklist-plantilla'), { items });
  }
}
