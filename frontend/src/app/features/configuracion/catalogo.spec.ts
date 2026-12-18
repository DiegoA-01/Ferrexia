import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { SesionService } from '../../core/sesion/sesion.service';
import { Catalogo } from './catalogo';
import { Configuracion } from './configuracion';

describe('Catálogo simple', () => {
  let fixture: ComponentFixture<Catalogo>;
  let backend: HttpTestingController;

  const c = () => fixture.componentInstance as unknown as Record<string, any>;
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  const crear = (clave: string, roles: string[], filas: object[], extra: () => void = () => undefined) => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Admin', correo: 'a@x.co', roles });
    fixture = TestBed.createComponent(Catalogo);
    fixture.componentRef.setInput('catalogo', clave);
    fixture.detectChanges();
    extra();
    fixture.detectChanges();
    backend.expectOne(r => r.url === `/api/${clave}`).flush(filas);
    fixture.detectChanges();
  };

  afterEach(() => backend.verify());

  const dosSedes = [{ id: 2, nombre: 'Sede Norte', activo: true }, { id: 3, nombre: 'Sede Sur', activo: true }];

  it('con varios locales, lista las bodegas con el nombre de su sede y pide las sedes para el formulario', () => {
    crear('bodegas', ['ADMIN_SISTEMA'], [{ id: 1, nombre: 'Central', direccion: 'Cra 1', sedeId: 2, sedeNombre: 'Sede Norte', activo: true }],
      () => backend.expectOne(r => r.url === '/api/sedes').flush(dosSedes));

    expect(texto()).toContain('Central');
    expect(texto()).toContain('Sede Norte');
    expect(texto()).toContain('Desactivar');
  });

  it('crear manda el sede como número y omite los opcionales vacíos', () => {
    crear('bodegas', ['ADMIN_SISTEMA'], [], () => backend.expectOne(r => r.url === '/api/sedes').flush(dosSedes));
    c()['nuevo']();
    c()['escribir'](c()['config']().campos[0], 'Bodega Sur');
    c()['escribir'](c()['config']().campos[2], '2');
    c()['guardar']();

    const p = backend.expectOne('/api/bodegas');
    expect(p.request.method).toBe('POST');
    expect(p.request.body).toEqual({ nombre: 'Bodega Sur', sedeId: 2 });
    p.flush({ id: 5, nombre: 'Bodega Sur', activo: true });
    backend.expectOne(r => r.url === '/api/bodegas').flush([]);
  });

  it('con un solo local no se ve la sede: la bodega nueva queda en ese local sin preguntar', () => {
    crear('bodegas', ['ADMIN_SISTEMA'], [{ id: 1, nombre: 'Central', direccion: 'Cra 1', sedeId: 2, sedeNombre: 'Sede principal', activo: true }],
      () => backend.expectOne(r => r.url === '/api/sedes').flush([{ id: 2, nombre: 'Sede principal', activo: true }]));
    expect(texto()).toContain('Central');
    expect(texto()).not.toContain('Sede principal');

    c()['nuevo']();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('#campo-sedeId')).toBeNull();
    c()['escribir'](c()['config']().campos[0], 'Bodega Norte');
    c()['escribir'](c()['config']().campos[1], 'Cra 50 # 80-12');
    c()['guardar']();

    const p = backend.expectOne('/api/bodegas');
    expect(p.request.body).toEqual({ nombre: 'Bodega Norte', direccion: 'Cra 50 # 80-12', sedeId: 2 });
    p.flush({ id: 6, nombre: 'Bodega Norte', activo: true });
    backend.expectOne(r => r.url === '/api/bodegas').flush([]);
  });

  it('un campo obligatorio vacío no sale al servidor', () => {
    crear('categorias', ['ADMIN_COMPRAS'], []);
    c()['nuevo']();
    c()['guardar']();

    backend.expectNone('/api/categorias');
  });

  it('en una unidad de medida existente solo se cambia el nombre y lo demás va bloqueado', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    TestBed.inject(SesionService).usuario.set({ id: 3, nombre: 'Compras', correo: 'c@x.co', roles: ['ADMIN_COMPRAS'] });
    fixture = TestBed.createComponent(Catalogo);
    fixture.componentRef.setInput('catalogo', 'unidades-medida');
    fixture.detectChanges();
    // la pantalla pide la lista de la tabla y, aparte, la de unidades para el convertidor
    const pedidos = backend.match(r => r.url === '/api/unidades-medida');
    expect(pedidos.length).toBe(2);
    pedidos[0]!.flush([{ id: 5, codigo: 'KG', nombre: 'Kilo', magnitud: 'MASA', factorConversionBase: 1000, activo: true }]);
    pedidos[1]!.flush([]);
    fixture.detectChanges();

    c()['editar'](c()['filas']()[0]);
    c()['escribir'](c()['config']().campos[1], 'Kilogramo');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const bloqueados = (fixture.nativeElement as HTMLElement).querySelectorAll('form input:disabled, form select:disabled').length;
    c()['guardar']();

    const p = backend.expectOne('/api/unidades-medida/5');
    expect(p.request.method).toBe('PUT');
    expect(p.request.body).toEqual({ nombre: 'Kilogramo' });
    expect(bloqueados).toBe(3);
    p.flush({ id: 5, nombre: 'Kilogramo' });
    backend.expectOne(r => r.url === '/api/unidades-medida').flush([]);
  });

  describe('sede con enlace de Google Maps (spec 020)', () => {
    it('el formulario de editar pide el enlace, no latitud ni longitud, y lo envía con PUT', () => {
      crear('sedes', ['ADMIN_SISTEMA'], [{ id: 9, nombre: 'Sede principal', activo: true }]);
      c()['editar'](c()['filas']()[0]);
      fixture.detectChanges();
      const html = fixture.nativeElement as HTMLElement;
      expect(html.querySelector('#campo-enlaceMapa')?.getAttribute('type')).toBe('url');
      expect(html.querySelector('#campo-latitud')).toBeNull();
      expect(html.querySelector('#campo-longitud')).toBeNull();
      const campos = c()['config']().campos;
      c()['escribir'](campos[0], 'Sede principal');
      c()['escribir'](campos.find((k: { clave: string }) => k.clave === 'enlaceMapa'), 'https://maps.app.goo.gl/AbC123');
      c()['guardar']();
      const p = backend.expectOne('/api/sedes/9');
      expect(p.request.method).toBe('PUT');
      expect(p.request.body).toEqual({ nombre: 'Sede principal', enlaceMapa: 'https://maps.app.goo.gl/AbC123' });
      p.flush({ id: 9, nombre: 'Sede principal', activo: true });
      backend.expectOne(r => r.url === '/api/sedes').flush([]);
    });

    it('la tabla muestra "Ver en el mapa" que abre el enlace en otra pestaña', () => {
      crear('sedes', ['ADMIN_SISTEMA'], [
        { id: 1, nombre: 'Norte', enlaceMapa: 'https://maps.app.goo.gl/AbC123', activo: true },
        { id: 2, nombre: 'Sin mapa', activo: true },
      ]);
      const enlaces = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLAnchorElement>('a')].filter(a => a.textContent?.includes('Ver en el mapa'));
      expect(enlaces.length).toBe(1);
      expect(enlaces[0].getAttribute('href')).toBe('https://maps.app.goo.gl/AbC123');
      expect(enlaces[0].getAttribute('target')).toBe('_blank');
      expect(enlaces[0].getAttribute('rel')).toContain('noopener');
    });

    it('un enlace que no es https no se vuelve un enlace', () => {
      crear('sedes', ['ADMIN_SISTEMA'], [{ id: 1, nombre: 'Rara', enlaceMapa: 'javascript:alert(1)', activo: true }]);
      expect([...(fixture.nativeElement as HTMLElement).querySelectorAll('a')].some(a => a.textContent?.includes('Ver en el mapa'))).toBe(false);
    });
  });

  it('crear y editar se abren en la ventana flotante con su título y se cierran con la X', () => {
    crear('categorias', ['ADMIN_COMPRAS'], [{ id: 1, nombre: 'Tornillería', activo: true }]);
    const html = fixture.nativeElement as HTMLElement;
    expect(html.querySelector('[role=dialog]')).toBeNull();

    c()['nuevo']();
    fixture.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Nueva categoría');
    expect(html.querySelector('button[type=submit][form=form-catalogo]')).not.toBeNull();
    html.querySelector<HTMLButtonElement>('button[aria-label="Cerrar la ventana"]')!.click();
    fixture.detectChanges();
    expect(html.querySelector('[role=dialog]')).toBeNull();

    c()['editar'](c()['filas']()[0]);
    fixture.detectChanges();
    expect(html.querySelector('[role=dialog] h2')?.textContent).toContain('Editar categoría');
  });

  it('mientras guarda, la ventana no se cierra', () => {
    crear('sedes', ['ADMIN_SISTEMA'], []);
    c()['nuevo']();
    c()['trabajando'].set(true);
    c()['cerrarFormulario']();
    expect(c()['abierto']()).toBe(true);
    c()['trabajando'].set(false);
    c()['cerrarFormulario']();
    expect(c()['abierto']()).toBe(false);
  });

  it('desactivar pide confirmación y activa con PATCH', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    crear('centros-costo', ['ADMIN_SISTEMA'], [{ id: 1, codigo: 'ADM', nombre: 'Administración', activo: true }]);
    c()['alternar'](c()['filas']()[0]);

    const p = backend.expectOne('/api/centros-costo/1/desactivar');
    expect(p.request.method).toBe('PATCH');
    p.flush({ id: 1, activo: false });
    backend.expectOne(r => r.url === '/api/centros-costo').flush([]);
  });

  describe('sede de la empresa (spec 060)', () => {
    it('no ofrece "Nueva sede" ni activar o desactivar, y muestra la nota de que cada sede se contrata aparte', () => {
      crear('sedes', ['ADMIN_SISTEMA'], [{ id: 1, nombre: 'Sede principal', activo: true }]);
      const html = fixture.nativeElement as HTMLElement;
      expect(texto()).toContain('Cada sede se contrata aparte. Para abrir otra, comunícate con Ferrexia.');
      expect(texto()).not.toContain('Nueva sede');
      expect(html.querySelector('button.primario')).toBeNull();
      expect(texto()).not.toContain('Desactivar');
      expect(texto()).not.toContain('Activar');
    });

    it('Editar sigue disponible para quien administra y la pantalla se llama "Sede"', () => {
      crear('sedes', ['ADMIN_SISTEMA'], [{ id: 1, nombre: 'Sede principal', activo: true }]);
      expect(c()['config']().titulo).toBe('Sede');
      const botones = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].map(b => b.textContent?.trim());
      expect(botones).toContain('Editar');
    });

    it('con el permiso SEDE_GESTIONAR de la sesión puede editar aunque no tenga el rol de siempre', () => {
      TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
      backend = TestBed.inject(HttpTestingController);
      const sesion = TestBed.inject(SesionService);
      sesion.usuario.set({ id: 4, nombre: 'Gerente', correo: 'g@x.co', roles: ['GERENTE_PROPIO'] });
      sesion.permisos.set(new Set(['SEDE_GESTIONAR']));
      fixture = TestBed.createComponent(Catalogo);
      fixture.componentRef.setInput('catalogo', 'sedes');
      fixture.detectChanges();
      backend.expectOne(r => r.url === '/api/sedes').flush([{ id: 1, nombre: 'Sede principal', activo: true }]);
      fixture.detectChanges();
      expect(texto()).toContain('Editar');
      expect(texto()).not.toContain('Solo consulta');
    });
  });

  it('quien no administra el catálogo lo ve en modo consulta, sin botones', () => {
    crear('sedes', ['AUDITOR'], [{ id: 1, nombre: 'Norte', activo: true }]);

    expect(texto()).toContain('Solo consulta');
    expect(texto()).not.toContain('Desactivar');
    expect(texto()).not.toContain('Nueva sede');
  });

  it('el centro General sale "Del sistema", sin Desactivar y con el código bloqueado al editar; los demás siguen igual', async () => {
    crear('centros-costo', ['ADMIN_SISTEMA'], [
      { id: 1, codigo: 'GEN', nombre: 'General', activo: true, sistema: true },
      { id: 2, codigo: 'OBR', nombre: 'Obras', activo: true, sistema: false },
    ]);
    const filas = [...(fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr')];
    expect(filas[0].textContent).toContain('Del sistema');
    expect(filas[0].textContent).not.toContain('Desactivar');
    expect(filas[1].textContent).not.toContain('Del sistema');
    expect(filas[1].textContent).toContain('Desactivar');

    const codigo = () => (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('#campo-codigo')!;
    c()['editar'](c()['filas']()[0]);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(codigo().disabled).toBe(true);
    c()['abierto'].set(false);
    fixture.detectChanges();
    c()['editar'](c()['filas']()[1]);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(codigo().disabled).toBe(false);
  });

  it('un catálogo que no existe lo dice y no pide nada', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Catalogo);
    fixture.componentRef.setInput('catalogo', 'inventado');
    fixture.detectChanges();

    expect(texto()).toContain('Ese catálogo no existe');
  });
});

describe('Índice de configuración', () => {
  it('muestra solo lo del módulo activo y marca qué puede cambiar cada rol', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
    const sesion = TestBed.inject(SesionService);
    sesion.usuario.set({ id: 3, nombre: 'Compras', correo: 'c@x.co', roles: ['ADMIN_COMPRAS'] });
    sesion.modulos.set({ modulos: ['COMPRAS', 'INVENTARIO'], estado: 'ACTIVA' });
    const f = TestBed.createComponent(Configuracion);
    f.detectChanges();
    const t = (f.nativeElement as HTMLElement).textContent ?? '';

    expect(t).toContain('Políticas de aprobación');
    expect(t).toContain('Productos');
    expect(t).not.toContain('Pesos de evaluación');          // módulo RFQ_COTIZACIONES apagado
    expect(t).not.toContain('Proveedores');                  // módulo PROVEEDORES apagado
    expect(t).toContain('Puedes cambiarlo');
    expect(t).toContain('Solo consulta');                    // bodegas las administra ADMIN_SISTEMA
    expect(t).not.toContain('El local de la empresa');       // la ficha del local (sede) ya no sale en el menú
  });
});
