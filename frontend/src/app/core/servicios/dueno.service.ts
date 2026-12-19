import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { TableroGrupo } from '../api/modelos';
import { api, parametros } from '../http/api';

/** Tablero del dueño (spec 065, antes zona del grupo de la 035): cifras de todas sus sedes, calculadas por el backend. */
@Injectable({ providedIn: 'root' })
export class DuenoService {
  private readonly http = inject(HttpClient);

  /**
   * Ventas, compras e inventario por sede y en total (todo calculado por el backend). Responde 404 si la sesión no es
   * de un dueño.
   *
   * @param desde primer día {@code AAAA-MM-DD} (vacío = primer día del mes)
   * @param hasta último día (vacío = hoy)
   */
  tablero(desde: string | null, hasta: string | null): Observable<TableroGrupo> {
    return this.http.get<TableroGrupo>(api('/api/dueno/tablero'), { params: parametros({ desde, hasta }) });
  }
}
