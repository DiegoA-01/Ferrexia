import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { Page, expect, test } from '@playwright/test';

/** Cuentas que deja `scripts/sembrar_demo.py` (archivo local, nunca se sube a git). */
interface Credenciales {
  /** Correo del cajero (por defecto el de la siembra). */
  cajero?: string;
  /** Correo del supervisor de ventas (por defecto el de la siembra). */
  supervisor?: string;
  cuentas: Record<string, string>;
  pinSupervisor: string;
  caja: string;
  producto: string;
}

const ARCHIVO = process.env.E2E_CREDENCIALES ?? resolve(__dirname, '..', '..', 'credenciales-docker.local.json');
const CAJERO_SIEMBRA = 'cajero@ferreteriademo.local';
const SUPERVISOR_SIEMBRA = 'supervisor.ventas@ferreteriademo.local';

/** @returns las cuentas de la demo sembrada */
function credenciales(): Credenciales {
  return JSON.parse(readFileSync(ARCHIVO, 'utf-8')) as Credenciales;
}

/**
 * Inicia sesión con correo y contraseña (spec 037).
 *
 * @param page   página
 * @param c      cuentas de la demo
 * @param correo usuario
 */
async function entrar(page: Page, c: Credenciales, correo: string): Promise<void> {
  await page.goto('/ingreso');
  await page.locator('#correo').fill(correo);
  await page.locator('#password').fill(c.cuentas[correo]);
  await page.getByRole('button', { name: 'Ingresar' }).click();
  await page.waitForURL(/\/app\//);
}

test.beforeEach(async ({ page }) => {
  // La impresión del tiquete abre el diálogo del sistema: en la prueba se anota en vez de imprimir
  await page.addInitScript(() => {
    (window as unknown as { __impresiones: number }).__impresiones = 0;
    const agregar = Node.prototype.appendChild;
    Node.prototype.appendChild = function <T extends Node>(this: Node, nodo: T): T {
      const r = agregar.call(this, nodo) as T;
      if (nodo instanceof HTMLIFrameElement && nodo.contentWindow) {
        nodo.contentWindow.print = () => { (window as unknown as { __impresiones: number }).__impresiones++; };
      }
      return r;
    };
  });
});

/**
 * Spec 010: el recorrido completo del mostrador en el stack de Docker.
 * Abrir turno → vender con el lector y efectivo → anular con el PIN del supervisor → cerrar con el prearqueo a ciegas, cuadrado, y el arqueo final.
 */
test('abrir turno, vender, anular con PIN y cerrar el turno con prearqueo cuadrado', async ({ page }) => {
  const c = credenciales();
  const cajero = c.cajero ?? CAJERO_SIEMBRA;
  const supervisor = c.supervisor ?? SUPERVISOR_SIEMBRA;
  await entrar(page, c, cajero);

  // 1. Sin turno, el POS lleva a Mi turno: se abre con una base de $100.000
  await page.goto('/app/pos');
  await page.waitForURL(/\/app\/caja\/mi-turno/);
  const opcionCaja = page.locator('#ab-caja option', { hasText: c.caja }).first();
  await expect(opcionCaja).toBeAttached();
  await page.locator('#ab-caja').selectOption((await opcionCaja.getAttribute('value'))!);
  await page.locator('#ab-base').fill('100000');
  await page.getByRole('button', { name: 'Abrir turno' }).click();
  // spec 018: con el turno abierto ya no está el formulario de abrir; hay selector de acción y "Cerrar turno"
  await expect(page.getByLabel('¿Qué quiere hacer?')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Cerrar turno' })).toBeVisible();
  await expect(page.locator('#ab-caja')).toHaveCount(0);

  // 2. Venta: el lector tiene el foco; Enter agrega el producto y F9 abre el cobro
  await page.goto('/app/pos');
  const lector = page.locator('#lector');
  await expect(lector).toBeFocused();
  await lector.fill(c.producto);
  await lector.press('Enter');
  await expect(page.locator('.carrito tbody tr').first()).toContainText(c.producto);
  // spec 027: también se elige por categoría; un clic en la tarjeta agrega el producto
  await page.locator('.chip-categoria').nth(1).click();
  const tarjeta = page.locator('.producto-tarjeta:not([disabled])').first();
  await expect(tarjeta).toBeVisible();
  const lineas = await page.locator('.carrito tbody tr').count();
  const nombre = (await tarjeta.locator('strong').innerText()).trim();
  await tarjeta.click();
  await expect(page.locator('.carrito tbody')).toContainText(nombre);
  expect(await page.locator('.carrito tbody tr').count()).toBeGreaterThanOrEqual(lineas);
  await expect(page.locator('.totales')).toContainText('Total');
  await page.keyboard.press('F9');
  const cobro = page.getByRole('dialog', { name: /Cobrar/ });
  await expect(cobro).toBeVisible();
  // spec 027: cliente y pago en el mismo paso
  await expect(cobro.getByText('Cliente (F4)')).toBeVisible();
  await expect(cobro.locator('[data-prueba="cliente-cobro"]')).toHaveText('Consumidor final');
  // spec 016: el cobro abre sin medio elegido y no deja confirmar hasta elegir; E elige Efectivo
  await expect(cobro.getByText(/Elige cómo paga el cliente/)).toBeVisible();
  await expect(cobro.getByRole('button', { name: 'Confirmar venta' })).toBeDisabled();
  await page.keyboard.press('e');
  await expect(cobro.getByRole('radio', { name: 'Efectivo' })).toHaveAttribute('aria-checked', 'true');
  await cobro.getByRole('button', { name: 'Exacto' }).click();
  await expect(cobro.getByText(/Cambio/)).toBeVisible();
  await cobro.getByRole('button', { name: 'Confirmar venta' }).click();
  const ultima = page.locator('.ultima');
  await expect(ultima).toContainText(/C1-\d{6}/);
  const consecutivo = (await ultima.innerText()).match(/C1-\d{6}/)![0];
  await expect.poll(() => page.evaluate(() => (window as unknown as { __impresiones: number }).__impresiones)).toBeGreaterThan(0);

  // 3. Anular la venta en el turno con el PIN del supervisor
  await page.goto('/app/ventas');
  await page.locator('#vf-cons').fill(consecutivo);
  await page.locator('#vf-cons').press('Enter');
  await page.getByRole('button', { name: 'Detalle' }).first().click();
  // el detalle de la venta se abre en la ventana flotante (sc-ventana-vidrio)
  const detalle = page.getByRole('dialog');
  await detalle.getByRole('button', { name: 'Anular', exact: true }).click();
  await page.locator('#an-motivo').fill('Error de digitación en la prueba');
  await page.getByRole('button', { name: 'Anular (pide PIN)' }).click();
  await page.locator('#ap-correo').fill(supervisor);
  await page.locator('#ap-pin').fill(c.pinSupervisor);
  await page.getByRole('button', { name: 'Autorizar' }).click();
  await expect(detalle).toContainText('Anulada');

  // 4. Prearqueo a ciegas (spec 066): la venta anulada devolvió el dinero, así que en la caja está solo la base
  await page.goto('/app/caja/mi-turno');
  await page.getByRole('button', { name: 'Cerrar turno' }).click();
  await expect(page.getByRole('heading', { name: 'Prearqueo' })).toBeVisible();
  // spec 023: se cuenta por billete y moneda; la base de 100.000 es un billete de 100.000
  await page.locator('#cc-BILLETE-100000').fill('1');
  await expect(page.locator('[data-prueba="total-efectivo"]')).toContainText('100.000');
  // spec 066: los otros cuatro medios son obligatorios (0 vale)
  for (const medio of ['TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA']) {
    await page.locator('#cc-' + medio).fill('0');
  }
  await page.getByRole('button', { name: 'Enviar conteo' }).click();
  // el servidor responde solo el semáforo (sin montos): los cinco medios cuadran
  await expect(page.getByText('Cuadra', { exact: true })).toHaveCount(5);
  await page.getByRole('button', { name: 'Cerrar turno', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Turno cerrado' })).toBeVisible();
  await expect(page.getByText('El turno cuadró dentro de la tolerancia.')).toBeVisible();
});
