import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Shell } from './shell';

const proveedor = (id: number, razonSocial: string) => ({ id, razonSocial, nit: '800123456-1', estado: 'PENDIENTE' });
const pagina = (contenido: unknown[]) => ({ contenido, pagina: 0, tamano: 100, totalElementos: contenido.length, totalPaginas: 1 });

const DOS_SEDES = [
  { id: 5, nombreComercial: 'Ferretería Norte', estado: 'ACTIVA' },
  { id: 6, nombreComercial: 'Eléctricos Sur', estado: 'ACTIVA' },
];

/** Sesión mínima: solo lo que lee el marco. */
const sesionCon = (roles: string[], dueno = false, cambiar: (id: number) => Observable<unknown> = () => of(null), apagados: string[] = [],
  sedes: unknown[] = dueno ? DOS_SEDES : []) => ({
  empresa: signal({ id: 5, razonSocial: 'Ferretería Demo' }),
  modulos: signal({ plan: 'EMPRESARIAL', estado: 'ACTIVA', modulos: ['COMPRAS', 'INVENTARIO', 'PROVEEDORES'] }),
  usuario: signal({ nombre: 'Dueño Ferretería', correo: 'a@x.co', roles, dueno }),
  soloLectura: () => false,
  tieneRol: (r?: readonly string[]) => !r?.length || r.some(x => roles.includes(x)),
  tieneModulo: (m?: string) => !m || !apagados.includes(m),
  salir: () => undefined,
  salirDeTodo: () => undefined,
  esDueno: () => dueno,
  sedes: signal(sedes),
  cambiarSede: cambiar,
});

describe('Marco de la empresa: campana y menú', () => {
  let fixture: ComponentFixture<Shell>;
  let backend: HttpTestingController;
  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const html = () => fixture.nativeElement as HTMLElement;

  const crear = (roles: string[], dueno = false, cambiar: (id: number) => Observable<unknown> = () => of(null), apagados: string[] = [],
    sedes?: unknown[]) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SesionService, useValue: sesionCon(roles, dueno, cambiar, apagados, sedes) }],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Shell);
    fixture.detectChanges();
    backend.match(r => r.url === '/api/notificaciones/no-leidas').forEach(r => r.flush({ cantidad: 0 }));
    backend.match(r => r.url === '/api/solicitudes/pendientes-aprobacion').forEach(r => r.flush(pagina([])));
    backend.match(r => r.url === '/api/productos/alertas-stock').forEach(r => r.flush([]));
  };

  afterEach(() => backend.verify());

  describe('quien administra compras', () => {
    // Es el primer marco que se crea en el archivo y paga la compilación de su plantilla; con toda la suite corriendo
    // en paralelo puede pasar de los 10 s por defecto, así que este paso tiene su propio límite.
    beforeEach(() => {
      crear(['ADMIN_SISTEMA', 'ADMIN_COMPRAS']);
      backend.expectOne(r => r.url === '/api/proveedores' && r.params.get('estado') === 'PENDIENTE')
        .flush(pagina([proveedor(7, 'Electro Sur'), proveedor(8, 'Cables del Norte')]));
      fixture.detectChanges();
    }, 30_000);

    it('la campana muestra cuántas decisiones esperan', () => {
      expect(c()['totalAvisos']()).toBe(2);
      expect(html().querySelector('.campana .insignia')?.textContent?.trim()).toBe('2');
    });

    it('aceptar habilita al proveedor y lo saca de la lista', () => {
      c()['aceptarProveedor'](7);
      const p = backend.expectOne('/api/proveedores/7/habilitar');
      expect(p.request.method).toBe('PATCH');
      p.flush(proveedor(7, 'Electro Sur'));

      expect(c()['pendientes']().map((x: any) => x.id)).toEqual([8]);
    });

    it('rechazar manda el motivo y lo saca de la lista', () => {
      c()['pedirMotivo'](8);
      c()['motivo'].set('No tiene certificado vigente');
      c()['rechazarProveedor'](8);
      const p = backend.expectOne('/api/proveedores/8/rechazar');
      expect(p.request.body).toEqual({ motivo: 'No tiene certificado vigente' });
      p.flush(proveedor(8, 'Cables del Norte'));

      expect(c()['pendientes']().map((x: any) => x.id)).toEqual([7]);
      expect(c()['rechazando']()).toBeNull();
    });

    it('si el servidor falla, el proveedor sigue en la lista y se avisa', () => {
      c()['aceptarProveedor'](7);
      backend.expectOne('/api/proveedores/7/habilitar').flush({ mensaje: 'x' }, { status: 409, statusText: 'Conflict' });

      expect(c()['pendientes']().length).toBe(2);
      expect(c()['errorDecision']()).toContain('No se pudo aceptar');
    });
  });

  it('quien no administra compras no consulta proveedores pendientes', () => {
    crear(['ALMACENISTA']);
    backend.expectNone(r => r.url === '/api/proveedores');
    expect(c()['totalAvisos']()).toBe(0);
  });

  it('el menú lateral ya no ofrece "Ver como dueño" a nadie de la empresa', () => {
    crear(['ADMIN_SISTEMA']);
    expect(html().textContent).not.toContain('Ver como dueño');
  });

  describe('menú por categorías (specs 011 y 013)', () => {
    const titulos = () => [...html().querySelectorAll('.panel-modulos .categoria .texto')].map(p => p.textContent?.trim());
    // solo las pantallas de categorías desplegadas (las plegadas siguen en el DOM, ocultas)
    const textos = () => [...html().querySelectorAll('.panel-modulos nav .cuerpo.abierta .opcion .texto')].map(s => s.textContent?.trim());
    const categoria = (t: string) => [...html().querySelectorAll<HTMLButtonElement>('.panel-modulos .categoria')]
      .find(b => b.querySelector('.texto')?.textContent?.trim() === t)!;
    const ir = async (url: string) => {
      await TestBed.inject(Router).navigateByUrl(url);
      fixture.detectChanges();
    };

    // en escritorio el menú con nombres es el panel del riel (siempre está en el DOM, oculto con CSS)
    beforeEach(() => localStorage.removeItem('sc.menu.abiertas'));

    it('el dueño ve las seis categorías con título e Inicio arriba sin título', () => {
      crear(['ADMIN_SISTEMA']);
      backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([])));
      fixture.detectChanges();
      expect(titulos()).toEqual(['Ventas', 'Compras', 'Inventario', 'Reportes', 'Gestión humana', 'Gestión']);
      expect(textos()).toEqual(['Inicio']);
    });

    it('el cajero no ve Gestión y en Gestión humana solo tiene Delegaciones', () => {
      crear(['CAJERO']);
      expect(titulos()).not.toContain('Gestión');
      categoria('Gestión humana').click();
      fixture.detectChanges();
      expect(textos()).toContain('Delegaciones');
      expect(textos()).not.toContain('Usuarios y roles');
    });

    it('abre la categoría de la pantalla actual y deja las demás recogidas', async () => {
      crear(['CAJERO']);
      await ir('/app/clientes');
      expect(categoria('Ventas').getAttribute('aria-expanded')).toBe('true');
      expect(categoria('Compras').getAttribute('aria-expanded')).toBe('false');
      expect(textos()).toContain('Clientes');
      expect(textos()).not.toContain('Solicitudes');
    });

    it('abrir otra categoría recoge la que estaba abierta (spec 017), otro clic la recoge, y se recuerda', async () => {
      crear(['CAJERO']);
      await ir('/app/clientes');
      categoria('Compras').click();
      fixture.detectChanges();
      expect(textos()).toContain('Solicitudes');
      expect(textos()).not.toContain('Clientes');
      expect(html().querySelectorAll('.panel-modulos .categoria[aria-expanded="true"]').length).toBe(1);
      expect(JSON.parse(localStorage.getItem('sc.menu.abiertas')!)).toEqual(['Compras']);

      categoria('Compras').click();
      fixture.detectChanges();
      expect(textos()).not.toContain('Solicitudes');
      expect(categoria('Compras').getAttribute('aria-expanded')).toBe('false');
    });

    it('al navegar queda abierta solo la categoría de la pantalla actual (spec 017)', async () => {
      crear(['CAJERO']);
      categoria('Inventario').click();
      fixture.detectChanges();
      await ir('/app/clientes');
      expect(html().querySelectorAll('.panel-modulos .categoria[aria-expanded="true"]').length).toBe(1);
      expect(categoria('Ventas').getAttribute('aria-expanded')).toBe('true');
      expect(categoria('Inventario').getAttribute('aria-expanded')).toBe('false');
    });

    it('si quedaron guardadas varias (de la regla vieja), abre solo una', () => {
      localStorage.setItem('sc.menu.abiertas', JSON.stringify(['Inventario', 'Compras']));
      crear(['CAJERO']);
      expect(html().querySelectorAll('.panel-modulos .categoria[aria-expanded="true"]').length).toBe(1);
    });

    it('recupera las categorías guardadas al volver a entrar', () => {
      localStorage.setItem('sc.menu.abiertas', JSON.stringify(['Inventario']));
      crear(['CAJERO']);
      expect(textos()).toContain('Productos y stock');
    });

    it('una categoría muestra la suma de los contadores de sus pantallas', () => {
      crear(['CAJERO']);
      c()['contadores'].set({ bajoMinimo: 3 });
      fixture.detectChanges();
      expect(categoria('Inventario').querySelector('.contador')?.textContent?.trim()).toBe('3');
      categoria('Inventario').click();
      fixture.detectChanges();
      expect(categoria('Inventario').querySelector('.contador')?.textContent?.trim()).toBe('3'); // el acordeón lo muestra siempre
    });
  });

  describe('riel de íconos (spec 041)', () => {
    const items = () => [...html().querySelectorAll<HTMLElement>('.riel-nav .riel-item')];
    const nombres = () => items().map(i => i.getAttribute('aria-label')?.split(':')[0]);
    const ir = async (url: string) => {
      await TestBed.inject(Router).navigateByUrl(url);
      fixture.detectChanges();
    };

    beforeEach(() => { localStorage.removeItem('sc.menu.riel'); localStorage.removeItem('sc.menu.abiertas'); localStorage.removeItem('sc.menu.fijo'); });
    afterEach(() => { localStorage.removeItem('sc.menu.riel'); localStorage.removeItem('sc.menu.fijo'); });

    it('por defecto es un riel con un ícono por categoría del rol, cada uno con aria-label', () => {
      crear(['ADMIN_SISTEMA']);
      backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([])));
      fixture.detectChanges();
      expect(html().querySelector('.lateral.riel')).not.toBeNull();
      expect(nombres()).toEqual(['Inicio', 'Ventas', 'Compras', 'Inventario', 'Reportes', 'Gestión humana', 'Gestión']);
      expect(html().querySelector('.lateral .categoria')).toBeNull();
    });

    it('el cajero no ve Gestión en el riel', () => {
      crear(['CAJERO']);
      expect(nombres()).not.toContain('Gestión');
      expect(nombres()).toContain('Ventas');
    });

    it('cada ícono lleva a la primera pantalla de su categoría y la actual sale resaltada', async () => {
      crear(['CAJERO']);
      await ir('/app/clientes');
      const ventas = items().find(i => i.getAttribute('aria-label') === 'Ventas')!;
      expect(ventas.getAttribute('href')).toBe('/app/pos');
      expect(ventas.classList).toContain('activa');
      expect(ventas.getAttribute('aria-current')).toBe('page');
      expect(items().filter(i => i.classList.contains('activa')).length).toBe(1);
    });

    it('una categoría con todos sus módulos apagados desaparece del riel, sin candado (spec 061)', () => {
      crear(['AUDITOR'], false, () => of(null), ['REPORTES', 'VENTAS', 'COMPRAS']);
      fixture.detectChanges();
      expect(nombres()).not.toContain('Reportes');
      expect(html().querySelector('.candado')).toBeNull();
    });

    it('la insignia de la categoría suma los contadores de sus pantallas', () => {
      crear(['CAJERO']);
      c()['contadores'].set({ bajoMinimo: 3 });
      fixture.detectChanges();
      const inv = items().find(i => i.getAttribute('aria-label') === 'Inventario')!;
      expect(inv.querySelector('.riel-insignia')?.textContent?.trim()).toBe('3');
    });

    it('no existe el botón "Expandir menú" en escritorio y se ignora la preferencia guardada', () => {
      localStorage.setItem('sc.menu.riel', 'expandido');
      crear(['CAJERO']);
      expect(html().querySelector('.riel-pie .expandir')).toBeNull();
      expect(html().textContent).not.toContain('Expandir');
      expect(html().textContent).not.toContain('Contraer menú');
      expect(html().querySelector('.lateral.riel')).not.toBeNull();
    });

    it('Cerrar sesión está al pie del riel con su nombre accesible', () => {
      crear(['CAJERO']);
      expect(html().querySelector('.riel-pie .salir')?.getAttribute('aria-label')).toBe('Cerrar sesión');
    });

    it('Inicio muestra el ícono home en el riel, aunque no tenga categoría propia', () => {
      crear(['CAJERO']);
      const inicio = items().find(i => i.getAttribute('aria-label') === 'Inicio')!;
      expect(inicio.querySelector('.material-symbols-outlined')?.textContent?.trim()).toBe('home');
    });

    describe('panel de módulos al pasar por el logo', () => {
      const logo = () => html().querySelector<HTMLElement>('.riel-logo')!;
      const panel = () => html().querySelector<HTMLElement>('.panel-modulos')!;
      const evento = (el: Element, tipo: string) => { el.dispatchEvent(new Event(tipo)); fixture.detectChanges(); };

      beforeEach(() => vi.useFakeTimers());
      afterEach(() => vi.useRealTimers());

      it('cerrado al inicio; el cursor sobre el logo lo abre con todas las categorías y aria-expanded', () => {
        crear(['CAJERO']);
        expect(logo().getAttribute('aria-expanded')).toBe('false');
        expect(panel().classList).not.toContain('abierto');
        evento(logo(), 'mouseenter');
        expect(logo().getAttribute('aria-expanded')).toBe('true');
        expect(panel().classList).toContain('abierto');
        const titulos = [...panel().querySelectorAll('.categoria .texto')].map(t => t.textContent?.trim());
        expect(titulos).toContain('Ventas');
        expect(titulos).toContain('Inventario');
        expect(panel().querySelector('.opcion')?.textContent).toContain('Inicio');
      });

      it('pasar el cursor por cualquier parte del riel lo abre flotando sobre el contenido (no lo corre)', () => {
        crear(['CAJERO']);
        const marco = () => html().querySelector('.marco')!;
        evento(html().querySelector('.lateral')!, 'mouseenter');
        expect(panel().classList).toContain('abierto');
        expect(marco().classList).not.toContain('panel-abierto');
        evento(html().querySelector('.lateral')!, 'mouseleave');
        vi.advanceTimersByTime(300);
        fixture.detectChanges();
        expect(panel().classList).not.toContain('abierto');
      });

      it('el botón de fijar deja el panel abierto, corre el contenido y lo recuerda; al soltarlo se esconde al salir el cursor', async () => {
        crear(['CAJERO']);
        const marco = () => html().querySelector('.marco')!;
        const fijar = () => panel().querySelector<HTMLButtonElement>('.pm-fijar')!;
        evento(html().querySelector('.lateral')!, 'mouseenter');
        expect(fijar().getAttribute('aria-pressed')).toBe('false');
        fijar().click();
        fixture.detectChanges();
        expect(fijar().getAttribute('aria-pressed')).toBe('true');
        expect(marco().classList).toContain('panel-abierto');
        expect(localStorage.getItem('sc.menu.fijo')).toBe('1');

        // fijo: no se cierra al salir el cursor, con Escape ni al navegar
        evento(panel(), 'mouseleave');
        vi.advanceTimersByTime(500);
        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
        await ir('/app/clientes');
        fixture.detectChanges();
        expect(panel().classList).toContain('abierto');

        fijar().click();
        fixture.detectChanges();
        expect(localStorage.getItem('sc.menu.fijo')).toBeNull();
        expect(marco().classList).not.toContain('panel-abierto');
        expect(panel().classList).toContain('abierto');   // el cursor sigue encima
        evento(panel(), 'mouseleave');
        vi.advanceTimersByTime(300);
        fixture.detectChanges();
        expect(panel().classList).not.toContain('abierto');
      });

      it('si el menú quedó fijo en una visita anterior, arranca abierto', () => {
        localStorage.setItem('sc.menu.fijo', '1');
        crear(['CAJERO']);
        expect(panel().classList).toContain('abierto');
        expect(html().querySelector('.marco')!.classList).toContain('panel-abierto');
        expect(logo().getAttribute('aria-expanded')).toBe('true');
      });

      it('en el panel la categoría actual viene desplegada y las otras no; el clic despliega y pliega', async () => {
        crear(['CAJERO']);
        await ir('/app/clientes');
        evento(logo(), 'mouseenter');
        const cat = (t: string) => [...panel().querySelectorAll<HTMLButtonElement>('.categoria')]
          .find(b => b.querySelector('.texto')?.textContent?.trim() === t)!;
        const ids = (b: HTMLElement) => document.getElementById(b.getAttribute('aria-controls')!)!;
        expect(cat('Ventas').getAttribute('aria-expanded')).toBe('true');
        expect(cat('Compras').getAttribute('aria-expanded')).toBe('false');
        expect(ids(cat('Compras')).classList).not.toContain('abierta');
        cat('Compras').click();
        fixture.detectChanges();
        expect(cat('Compras').getAttribute('aria-expanded')).toBe('true');
        expect(ids(cat('Compras')).classList).toContain('abierta');
        expect(ids(cat('Compras')).textContent).toContain('Solicitudes');
        cat('Compras').click();
        fixture.detectChanges();
        expect(cat('Compras').getAttribute('aria-expanded')).toBe('false');
        expect(ids(cat('Compras')).classList).not.toContain('abierta');
      });

      it('el panel abierto muestra Cerrar sesión con su ícono y al pulsarlo cierra la sesión', () => {
        crear(['CAJERO']);
        const salir = vi.spyOn(c()['sesion'], 'salir');
        evento(logo(), 'mouseenter');
        const fila = panel().querySelector<HTMLButtonElement>('.pm-pie .salir')!;
        expect(fila.textContent).toContain('Cerrar sesión');
        expect(fila.querySelector('.material-symbols-outlined')?.textContent?.trim()).toBe('logout');
        expect(panel().querySelector('.pm-pie .cambiar-sede')).toBeNull();
        fila.click();
        expect(salir).toHaveBeenCalled();
      });

      it('el panel ofrece Cambiar de sede y Tablero de mis sedes al dueño con varias sedes', () => {
        crear(['ADMIN_SISTEMA'], true);
        expect(panel().querySelector('.pm-pie .cambiar-sede')?.textContent).toContain('Cambiar de sede');
        expect(panel().querySelector('.pm-pie .tablero-sedes')?.textContent).toContain('Tablero de mis sedes');
      });

      it('el foco del teclado en el logo lo abre', () => {
        crear(['CAJERO']);
        evento(logo(), 'focus');
        expect(panel().classList).toContain('abierto');
      });

      it('al salir el cursor se cierra con retraso, y si vuelve a entrar al panel se mantiene', () => {
        crear(['CAJERO']);
        evento(logo(), 'mouseenter');
        evento(html().querySelector('.lateral')!, 'mouseleave');
        vi.advanceTimersByTime(100);
        evento(panel(), 'mouseenter');
        vi.advanceTimersByTime(500);
        fixture.detectChanges();
        expect(panel().classList).toContain('abierto');

        evento(panel(), 'mouseleave');
        vi.advanceTimersByTime(300);
        fixture.detectChanges();
        expect(panel().classList).not.toContain('abierto');
        expect(logo().getAttribute('aria-expanded')).toBe('false');
      });

      it('Escape lo cierra', () => {
        crear(['CAJERO']);
        evento(logo(), 'mouseenter');
        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
        fixture.detectChanges();
        expect(panel().classList).not.toContain('abierto');
      });
    });

    it('la barra superior muestra la empresa y el estado de la suscripción', () => {
      crear(['CAJERO']);
      expect(html().querySelector('.superior .empresa-barra')?.textContent).toContain('Ferretería Demo');
      expect(html().querySelector('.superior .empresa-barra')?.textContent).toContain('Suscripción activa');
    });
  });

  describe('pestañas de la categoría actual (spec 014)', () => {
    const pestanas = () => [...html().querySelectorAll('main nav.pestanas .pestana')];
    const ir = async (url: string) => {
      await TestBed.inject(Router).navigateByUrl(url);
      fixture.detectChanges();
    };

    const textos = () => pestanas().map(p => p.querySelector('span:not(.material-symbols-outlined)')?.textContent?.trim());

    it('el auditor en el Tablero ve sus pantallas de Reportes, con el Tablero activo', async () => {
      crear(['AUDITOR']);
      await ir('/app/tablero');
      // Spec 019: "Precios y margen" pasó a Ventas
      expect(textos()).toEqual([
        'Tablero del dueño', 'Indicadores de compras', 'Reportes de compras', 'Reportes de ventas', 'Anulaciones',
        'Rotación de productos',
      ]);
      const activa = html().querySelector('main nav.pestanas .pestana.activa');
      expect(activa?.getAttribute('href')).toBe('/app/tablero');
      expect(activa?.getAttribute('aria-current')).toBe('page');
    });

    it('el dueño ve en Reportes sus pantallas (sin Reportes de compras)', async () => {
      crear(['ADMIN_SISTEMA']);
      backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([])));
      await ir('/app/tablero');
      expect(textos()).toEqual([
        'Tablero del dueño', 'Indicadores de compras', 'Reportes de ventas', 'Anulaciones', 'Rotación de productos',
        'Informe de compras',
      ]);
    });

    it('los reportes de ventas marcan su pestaña y no la de Reportes de compras (spec 019)', async () => {
      crear(['AUDITOR']);
      await ir('/app/reportes/ventas');
      const activas = [...html().querySelectorAll('main nav.pestanas .pestana.activa')].map(a => a.textContent?.trim());
      expect(activas.length).toBe(1);
      expect(activas[0]).toContain('Reportes de ventas');
    });

    it('en una subpágina muestra las pestañas de su categoría', async () => {
      crear(['ADMIN_COMPRAS']);
      backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([])));
      await ir('/app/ordenes/15');
      expect(html().querySelector('main nav.pestanas')?.getAttribute('aria-label')).toBe('Pantallas de Compras');
    });

    it('el cajero en el punto de venta ve las siete pantallas de Ventas de su rol (Domicilios, spec 032)', async () => {
      crear(['CAJERO']);
      await ir('/app/pos');
      expect(pestanas().map(p => p.getAttribute('href'))).toEqual([
        '/app/pos', '/app/caja/mi-turno', '/app/pedidos-venta', '/app/ventas', '/app/domicilios', '/app/clientes', '/app/cartera',
      ]);
    });

    it('si las pestañas no caben, sale la flecha de la derecha y la rueda del mouse mueve la fila de lado', async () => {
      crear(['AUDITOR']);
      await ir('/app/tablero');
      expect(html().querySelector('.flecha-pestanas')).toBeNull(); // en jsdom todo "cabe"
      const pista = html().querySelector<HTMLElement>('.pista-pestanas')!;
      Object.defineProperty(pista, 'scrollWidth', { configurable: true, value: 1200 });
      Object.defineProperty(pista, 'clientWidth', { configurable: true, value: 500 });
      pista.dispatchEvent(new Event('scroll'));
      fixture.detectChanges();
      const flechas = () => [...html().querySelectorAll('.flecha-pestanas')].map(b => b.getAttribute('aria-label'));
      expect(flechas()).toEqual(['Ver más pantallas']);

      const rueda = new WheelEvent('wheel', { deltaY: 120, cancelable: true });
      pista.dispatchEvent(rueda);
      expect(pista.scrollLeft).toBe(120);
      expect(rueda.defaultPrevented).toBe(true);
      pista.dispatchEvent(new Event('scroll'));
      fixture.detectChanges();
      expect(flechas()).toEqual(['Ver las pantallas anteriores', 'Ver más pantallas']);
    });

    it('una pantalla de un módulo apagado no sale en las pestañas, sin candado (spec 061)', async () => {
      crear(['AUDITOR'], false, () => of(null), ['VENTAS']);
      await ir('/app/tablero');
      expect(pestanas().length).toBeGreaterThan(0);
      expect(pestanas().some(p => p.textContent?.includes('Reportes de ventas'))).toBe(false);
      expect(html().querySelector('.candado')).toBeNull();
    });

    describe('franja de vencimiento (spec 061)', () => {
      const franja = () => html().querySelector('[data-franja-vencimiento]');
      const poner = (vencimiento?: object) => {
        (c()['sesion'].modulos as { set: (v: unknown) => void }).set({ plan: 'X', estado: 'ACTIVA', modulos: [], vencimiento });
        fixture.detectChanges();
      };

      it('con vencimiento por vencer muestra la fecha y los días tal como llegan', () => {
        crear(['ADMIN_SISTEMA']);
        poner({ venceEn: '2027-01-10', situacion: 'POR_VENCER', graciaHasta: '2027-01-13', diasParaVencer: 3 });
        expect(franja()?.getAttribute('role')).toBe('status');
        expect(franja()?.textContent).toContain('Tu suscripción vence el');
        expect(franja()?.textContent).toContain('en 3 días');
      });

      it('en gracia dice hasta cuándo se puede pagar', () => {
        crear(['ADMIN_SISTEMA']);
        poner({ venceEn: '2027-01-10', situacion: 'EN_GRACIA', graciaHasta: '2027-01-13', diasParaVencer: -1 });
        expect(franja()?.textContent).toContain('Tu suscripción venció. Tienes hasta el');
      });

      it('sin vencimiento no hay franja', () => {
        crear(['ADMIN_SISTEMA']);
        poner(undefined);
        expect(franja()).toBeNull();
      });
    });

    it('al bajar, las pestañas pasan a la versión compacta y al subir vuelven (spec 017)', async () => {
      crear(['CAJERO']);
      await ir('/app/pos');
      const ancla = html().querySelector<HTMLElement>('.ancla-pestanas')!;
      const fila = () => html().querySelector('main nav.pestanas')!;
      ancla.getBoundingClientRect = () => ({ top: -40 } as DOMRect);
      window.dispatchEvent(new Event('scroll'));
      fixture.detectChanges();
      expect(fila().classList).toContain('compacta');
      ancla.getBoundingClientRect = () => ({ top: 120 } as DOMRect);
      window.dispatchEvent(new Event('scroll'));
      fixture.detectChanges();
      expect(fila().classList).not.toContain('compacta');
    });

    it('las pestañas no oscilan cerca del borde: entran a compactas pasados 32 px y salen solo al verse el ancla', async () => {
      crear(['CAJERO']);
      await ir('/app/pos');
      const ancla = html().querySelector<HTMLElement>('.ancla-pestanas')!;
      const fila = () => html().querySelector('main nav.pestanas')!;
      /** @param top posición del ancla tras desplazar */
      const desplazar = (top: number) => {
        ancla.getBoundingClientRect = () => ({ top } as DOMRect);
        window.dispatchEvent(new Event('scroll'));
        fixture.detectChanges();
      };
      desplazar(-20);
      expect(fila().classList).not.toContain('compacta');
      desplazar(-33);
      expect(fila().classList).toContain('compacta');
      // Al encogerse la fila, la página se acorta y el ancla baja unos 16 px: sigue compacta
      desplazar(-17);
      expect(fila().classList).toContain('compacta');
      desplazar(-1);
      expect(fila().classList).toContain('compacta');
      desplazar(0);
      expect(fila().classList).not.toContain('compacta');
    });

    it('en Inicio y en el perfil no hay fila de pestañas', async () => {
      crear(['CAJERO']);
      await ir('/app/inicio');
      expect(html().querySelector('main nav.pestanas')).toBeNull();
      await ir('/app/perfil');
      expect(html().querySelector('main nav.pestanas')).toBeNull();
    });
  });

  it('cada aviso lleva a su pantalla', () => {
    crear(['ADMIN_COMPRAS']);
    backend.expectOne(r => r.url === '/api/proveedores').flush(pagina([]));
    expect(c()['rutaDe']({ evento: 'COTIZACION_RECIBIDA' })).toBe('/app/cotizaciones');
    expect(c()['rutaDe']({ evento: 'PROVEEDOR_PENDIENTE' })).toBe('/app/proveedores');
    expect(c()['rutaDe']({ evento: 'PAGO_REGISTRADO' })).toBeUndefined();
  });

  describe('cambiar de sede (spec 065)', () => {
    const boton = () => html().querySelector<HTMLButtonElement>('.riel-pie .cambiar-sede');
    const sinProveedores = () => {
      backend.match(r => r.url === '/api/proveedores').forEach(r => r.flush(pagina([])));
      fixture.detectChanges();
    };

    it('el dueño con más de una sede ve "Cambiar de sede" y "Tablero de mis sedes"', () => {
      crear(['ADMIN_SISTEMA'], true);
      sinProveedores();
      expect(boton()?.getAttribute('aria-label')).toBe('Cambiar de sede');
      expect(html().querySelector('.riel-pie .tablero-sedes')?.getAttribute('href')).toBe('/app/tablero-sedes');
    });

    it('el dueño de una sola sede no los ve', () => {
      crear(['ADMIN_SISTEMA'], true, () => of(null), [], [DOS_SEDES[0]]);
      sinProveedores();
      expect(boton()).toBeNull();
      expect(html().querySelector('.tablero-sedes')).toBeNull();
    });

    it('un administrador que no es dueño no los ve ni dice "Dueño" en la barra', () => {
      crear(['ADMIN_SISTEMA']);
      sinProveedores();
      expect(boton()).toBeNull();
      expect(html().textContent).not.toContain('Cambiar de sede');
      expect(c()['rolPrincipal']()).toBe('Administrador · ADMIN_SISTEMA');
    });

    it('la barra muestra "Dueño" al dueño', () => {
      crear(['ADMIN_SISTEMA'], true);
      sinProveedores();
      expect(c()['rolPrincipal']()).toBe('Dueño · ADMIN_SISTEMA');
    });

    it('abre la lista con la sede actual marcada y al elegir otra llama a cambiarSede y abre el inicio', () => {
      const pedidas: number[] = [];
      crear(['ADMIN_SISTEMA'], true, id => { pedidas.push(id); return of(null); });
      sinProveedores();
      const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);

      boton()!.click();
      fixture.detectChanges();
      const filas = [...document.querySelectorAll<HTMLElement>('.sede-fila')];
      expect(filas.length).toBe(2);
      expect(filas[0].textContent).toContain('sede actual');
      expect(filas[0].querySelector<HTMLButtonElement>('button')!.disabled).toBe(true);

      filas[1].querySelector<HTMLButtonElement>('button')!.click();
      expect(pedidas).toEqual([6]);
      expect(ir).toHaveBeenCalledWith('/app/inicio');
      expect(c()['eligiendoSede']()).toBe(false);
    });

    it('si cambiar de sede falla muestra el aviso y no navega', () => {
      crear(['ADMIN_SISTEMA'], true, () => throwError(() => new HttpErrorResponse({ status: 404, error: { mensaje: 'La empresa indicada no existe' } })));
      sinProveedores();
      const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
      c()['cambiarSede'](DOS_SEDES[1]);
      expect(c()['errorSede']()).toContain('no existe');
      expect(ir).not.toHaveBeenCalled();
    });
  });
});
