import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, convertToParamMap, provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';

import { conPermiso } from './acceso';
import { permisoGuard } from './guards';
import { SesionService } from './sesion.service';

describe('permisoGuard: crear solicitud desde un pedido (spec 038)', () => {
  const ruta = (pedido: string | null) => ({
    data: { roles: conPermiso(['SOLICITANTE'], 'SOLICITUD_GESTIONAR'),
      rolesPedido: conPermiso(['COMPRADOR'], 'PEDIDO_INTERNO_GESTIONAR'), modulo: 'COMPRAS' },
    queryParamMap: convertToParamMap(pedido ? { pedido } : {}),
  }) as unknown as ActivatedRouteSnapshot;

  const decidir = (permisos: string[], pedido: string | null) => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 1, nombre: 'Ana', correo: 'a@x.co', roles: [] });
    sesion.permisos.set(new Set(permisos));
    return TestBed.runInInjectionContext(() => permisoGuard(ruta(pedido), {} as RouterStateSnapshot));
  };

  it('quien gestiona pedidos entra solo cuando viene ?pedido=', () => {
    expect(decidir(['PEDIDO_INTERNO_GESTIONAR'], '5')).toBe(true);
    TestBed.resetTestingModule();
    expect(decidir(['PEDIDO_INTERNO_GESTIONAR'], null)).not.toBe(true);
  });

  it('quien solo gestiona solicitudes sigue entrando como siempre', () => {
    expect(decidir(['SOLICITUD_GESTIONAR'], null)).toBe(true);
  });
});
