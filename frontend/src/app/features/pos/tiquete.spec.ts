import { describe, expect, it } from 'vitest';

import { Tiquete } from '../../core/api/modelos';
import { htmlTiquete } from './tiquete';

const tiquete = (copia: boolean): Tiquete => ({
  copia, impresion: copia ? 2 : 1, impresoEn: '2026-11-20T10:00:00', empresa: 'Ferretería <Demo>', nit: '900123456-7', sede: 'Centro',
  impuestos: [{ tarifaPct: 19, base: 15546.22, impuesto: 2953.78 }],
  venta: {
    consecutivo: 'C1-000001', caja: 'Caja 1', confirmadaEn: '2026-11-20T09:00:00', cajero: 'Pedro', cliente: 'Consumidor final',
    clienteDocumento: 'CC 222222222222', subtotal: 18500, descuentoTotal: 0, total: 18500, redondeo: 0, totalAPagar: 18500, cambio: 1500,
    lineas: [{ nombre: 'Cable 12', cantidad: 5, unidad: 'M', precioUnitario: 3700, totalLinea: 18500 }],
    pagos: [{ medio: 'EFECTIVO', monto: 18500, recibido: 20000 }],
  },
});

describe('Tiquete de 80 mm', () => {
  it('trae el consecutivo, el NIT, el IVA discriminado y el cambio, en 80 mm', () => {
    const html = htmlTiquete(tiquete(false));
    expect(html).toContain('size: 80mm');
    expect(html).toContain('C1-000001');
    expect(html).toContain('NIT 900123456-7');
    expect(html).toContain('IVA 19 %');
    expect(html).toContain('Cambio');
    expect(html).not.toContain('COPIA');
  });

  it('la reimpresión dice COPIA y el texto de la empresa no se interpreta como HTML', () => {
    const html = htmlTiquete(tiquete(true));
    expect(html).toContain('COPIA 1');
    expect(html).toContain('Ferretería &lt;Demo&gt;');
  });

  it("pinta el perfil comercial: logo, nombre comercial, teléfonos, horario y el pie con sus saltos de línea", () => {
    const html = htmlTiquete({
      ...tiquete(false), nombreComercial: "El Tornillo", telefonos: "601 555 0101 · 300 555 0102", horario: "Lun a Sáb 8 a 6",
      pieFactura: "Gracias\nVuelva pronto", logo: "data:image/png;base64,iVBORw0KGgo=",
    });
    expect(html).toContain("<img class=\"logo\" alt=\"\" src=\"data:image/png;base64,iVBORw0KGgo=\">");
    expect(html).toContain("<h1>El Tornillo</h1>");
    expect(html).toContain("Ferretería &lt;Demo&gt;");
    expect(html).toContain("Tel. 601 555 0101 · 300 555 0102");
    expect(html).toContain("Lun a Sáb 8 a 6");
    expect(html).toContain("Gracias<br>Vuelva pronto");
  });

  it("un logo que no es un data URL de PNG o JPEG no se pinta", () => {
    for (const logo of ["https://malo.com/x.png", "data:image/svg+xml;base64,PHN2Zz4=", "data:image/png;base64,AA\" onerror=\"x", "javascript:alert(1)"]) {
      expect(htmlTiquete({ ...tiquete(false), logo })).not.toContain("<img");
    }
  });

  it("el pie con HTML sale escapado y sin perfil el tiquete queda como antes", () => {
    const con = htmlTiquete({ ...tiquete(false), pieFactura: "<script>alert(1)</script>" });
    expect(con).not.toContain("<script>");
    expect(con).toContain("&lt;script&gt;");
    const sin = htmlTiquete(tiquete(false));
    expect(sin).toContain("Gracias por su compra");
    expect(sin).not.toContain("<img");
    expect(sin).not.toContain("Tel.");
  });
});
