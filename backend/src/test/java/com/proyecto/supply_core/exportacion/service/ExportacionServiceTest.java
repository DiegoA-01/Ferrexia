package com.proyecto.supply_core.exportacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.FormatoNoSoportadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.compra.orden.dto.OrdenResponse;
import com.proyecto.supply_core.compra.orden.enums.EstadoOrden;
import com.proyecto.supply_core.compra.orden.service.OrdenCompraService;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudResumenResponse;
import com.proyecto.supply_core.compra.solicitud.enums.EstadoSolicitud;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.empresa.dto.CentroCostoResponse;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.service.CentroCostoService;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.exportacion.dto.ArchivoExportado;
import com.proyecto.supply_core.exportacion.enums.DestinoExportacion;
import com.proyecto.supply_core.exportacion.enums.FormatoExportacion;
import com.proyecto.supply_core.exportacion.generador.ExcelGenerador;
import com.proyecto.supply_core.exportacion.generador.OrdenPdfGenerador;
import com.proyecto.supply_core.inventario.dto.MovimientoFiltro;
import com.proyecto.supply_core.inventario.dto.MovimientoResponse;
import com.proyecto.supply_core.inventario.dto.StockResponse;
import com.proyecto.supply_core.inventario.enums.TipoMovimiento;
import com.proyecto.supply_core.inventario.service.MovimientoInventarioService;
import com.proyecto.supply_core.notificacion.email.Adjunto;
import com.proyecto.supply_core.notificacion.email.EmailClient;
import com.proyecto.supply_core.proveedor.dto.ProveedorResponse;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;
import com.proyecto.supply_core.proveedor.service.ProveedorService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.dto.UsuarioResponse;
import com.proyecto.supply_core.usuario.service.UsuarioService;

class ExportacionServiceTest {

    private final MovimientoInventarioService movimientos = mock(MovimientoInventarioService.class);
    private final SolicitudService solicitudes = mock(SolicitudService.class);
    private final OrdenCompraService ordenes = mock(OrdenCompraService.class);
    private final EmpresaService empresas = mock(EmpresaService.class);
    private final UsuarioService usuarios = mock(UsuarioService.class);
    private final CentroCostoService centros = mock(CentroCostoService.class);
    private final ProveedorService proveedores = mock(ProveedorService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final EmailClient email = mock(EmailClient.class);
    private final com.proyecto.supply_core.reporte.service.VentaReporteService ventaReporte =
            mock(com.proyecto.supply_core.reporte.service.VentaReporteService.class);
    private final com.proyecto.supply_core.reporte.service.CajaReporteService cajaReporte =
            mock(com.proyecto.supply_core.reporte.service.CajaReporteService.class);
    private final com.proyecto.supply_core.empresa.service.LogoEmpresaService logoService =
            mock(com.proyecto.supply_core.empresa.service.LogoEmpresaService.class);
    private final ExportacionService service = new ExportacionService(movimientos, solicitudes, ordenes, empresas,
            usuarios, centros, proveedores, new ExcelGenerador(), new OrdenPdfGenerador(), auditoria, email, null,
            ventaReporte, cajaReporte, new com.proyecto.supply_core.exportacion.generador.TablaPdfGenerador(),
            logoService);

    @BeforeEach
    void sesion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "ana@ferreteria.com", "Ana", Set.of("COMPRADOR"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(empresas.obtener()).thenReturn(new EmpresaResponse(1L, "Ferretería El Tornillo", "900123456-7",
                "Calle 10 # 5-20", "COP", null, null, null, 24, null, "tornillo", 5, 2, 30, false, null, "Tornillo", null, null, null, null, false));
        when(usuarios.obtener(3L)).thenReturn(usuario(3L, "Ana Compras"));
        when(centros.listar(null)).thenReturn(List.of(new CentroCostoResponse(2L, "CC-02", "Obras", true, false)));
        when(proveedores.obtener(11L)).thenReturn(new ProveedorResponse(11L, "Eléctricos del Norte", "901555444-1",
                "ventas@norte.com", "3001234567", "Cra 7 # 12-30", null, EstadoProveedor.HABILITADO, null, List.of(),
                null, null, null, null));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void stockSaleEnExcelConEncabezadoYFilasYQuedaAuditado() throws Exception {
        when(movimientos.existencias(null, 4L)).thenReturn(List.of(
                new StockResponse(1L, "CAB-12", "Cable 12 AWG", "M", 4L, "Principal", new BigDecimal("150.50")),
                new StockResponse(2L, "=CMD()", "Producto con fórmula", "UND", 4L, "Principal", BigDecimal.ONE)));

        ArchivoExportado a = service.stock("xlsx", null, 4L, DestinoExportacion.DESCARGA);

        assertEquals(FormatoExportacion.XLSX, a.formato());
        assertEquals(2, a.filas());
        assertTrue(a.nombre().startsWith("inventario-stock-") && a.nombre().endsWith(".xlsx"));
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertTrue(hoja.getRow(0).getCell(0).getStringCellValue().contains("Ferretería El Tornillo"));
            assertEquals("Código", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("CAB-12", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals(150.5, hoja.getRow(5).getCell(4).getNumericCellValue());
            // una cantidad con decimales los muestra; una entera, no (1 y no 1,00)
            assertEquals("#,##0.####", hoja.getRow(5).getCell(4).getCellStyle().getDataFormatString());
            assertEquals("#,##0", hoja.getRow(6).getCell(4).getCellStyle().getDataFormatString());
            // un texto que parece fórmula se guarda como texto, no se ejecuta
            assertEquals("=CMD()", hoja.getRow(6).getCell(0).getStringCellValue());
            // la columna alcanza para el dato más largo, no solo para su título
            assertTrue(hoja.getColumnWidth(1) >= "Producto con fórmula".length() * 256);
        }
        verify(auditoria).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), eq(EntidadAuditada.EXPORTACION), eq(4L),
                contains("formato=XLSX; filas=2"));
        verifyNoInteractions(email);
    }

    @Test
    void formatoQueElDatoNoOfreceODesconocidoSeRechazaSinConsultarNiAuditar() {
        assertThrows(FormatoNoSoportadoException.class, () -> service.stock("pdf", null, null, DestinoExportacion.DESCARGA));
        assertThrows(FormatoNoSoportadoException.class, () -> service.stock("docx", null, null, DestinoExportacion.DESCARGA));
        assertThrows(FormatoNoSoportadoException.class, () -> service.orden(null, 1L, DestinoExportacion.DESCARGA));
        assertThrows(FormatoNoSoportadoException.class, () -> service.orden("xlsx", 1L, DestinoExportacion.DESCARGA));
        verifyNoInteractions(movimientos, ordenes, auditoria);
    }

    @Test
    void elFormatoNoDistingueMayusculas() {
        when(movimientos.existencias(null, null)).thenReturn(List.of());
        assertEquals(FormatoExportacion.XLSX, service.stock("XLSX", null, null, DestinoExportacion.DESCARGA).formato());
    }

    @Test
    void kardexExigeProductoYVaDelMasAntiguoAlMasReciente() throws Exception {
        assertThrows(ParametroInvalidoException.class,
                () -> service.kardex("xlsx", new MovimientoFiltro(null, null, null, null, null), DestinoExportacion.DESCARGA));
        MovimientoFiltro filtro = new MovimientoFiltro(7L, null, null, null, null);
        MovimientoResponse m = new MovimientoResponse(1L, TipoMovimiento.ENTRADA_COMPRA, 7L, "CAB-12", "Cable", null, null,
                2L, "Principal", BigDecimal.TEN, BigDecimal.TEN, null, "Recepción", "RECEPCION", 5L, 3L,
                LocalDateTime.of(2026, 10, 1, 8, 0));
        ArgumentCaptor<Pageable> pagina = ArgumentCaptor.forClass(Pageable.class);
        when(movimientos.buscar(eq(filtro), pagina.capture())).thenReturn(new PageResponse<>(List.of(m), 0, 1, 1, 1));

        ArchivoExportado a = service.kardex("xlsx", filtro, DestinoExportacion.DESCARGA);

        assertEquals(PageRequest.of(0, ExportacionService.MAX_FILAS, Sort.by(Sort.Direction.ASC, "creadoEn")),
                pagina.getValue());
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("Kardex CAB-12 - Cable", hoja.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Entrada por compra", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("#,##0", hoja.getRow(5).getCell(4).getCellStyle().getDataFormatString());
            assertEquals("Recepción #5", hoja.getRow(5).getCell(8).getStringCellValue());
            assertEquals("Usuario", hoja.getRow(4).getCell(9).getStringCellValue());
            assertEquals("Ana Compras", hoja.getRow(5).getCell(9).getStringCellValue());
            // una fecha en una columna angosta se vería como ####
            assertTrue(hoja.getColumnWidth(0) >= "yyyy-mm-dd hh:mm".length() * 256);
        }
        verify(auditoria).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), eq(EntidadAuditada.EXPORTACION), eq(7L), anyString());
    }

    @Test
    void solicitudesUsanLaBusquedaQueYaLimitaLoQueVeCadaRolYRespetanElTope() throws Exception {
        SolicitudResumenResponse s = new SolicitudResumenResponse(9L, "SOL-000009", EstadoSolicitud.APROBADA, 2L, 3L,
                LocalDate.of(2026, 11, 1), new BigDecimal("1200000.00"), false, LocalDateTime.of(2026, 10, 20, 9, 0),
                LocalDateTime.of(2026, 10, 19, 9, 0));
        when(solicitudes.buscar(isNull(), eq(EstadoSolicitud.APROBADA), isNull(), isNull(), any()))
                .thenReturn(new PageResponse<>(List.of(s), 0, 1, 1, 1));

        ArchivoExportado a = service.solicitudes("xlsx", null, EstadoSolicitud.APROBADA, null, null,
                DestinoExportacion.DESCARGA);
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("SOL-000009", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Aprobada", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("CC-02 - Obras", hoja.getRow(5).getCell(2).getStringCellValue());
            assertEquals("Ana Compras", hoja.getRow(5).getCell(3).getStringCellValue());
            assertEquals("No", hoja.getRow(5).getCell(6).getStringCellValue());
            // el monto conserva sus dos decimales
            assertEquals("#,##0.00##", hoja.getRow(5).getCell(5).getCellStyle().getDataFormatString());
        }

        when(solicitudes.buscar(isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 0, ExportacionService.MAX_FILAS + 1L, 2));
        assertThrows(ParametroInvalidoException.class,
                () -> service.solicitudes("xlsx", null, null, null, null, DestinoExportacion.DESCARGA));
    }

    @Test
    void ordenSaleEnPdfConEncabezadoDeLaEmpresaYLosTotalesGuardados() throws Exception {
        when(ordenes.obtener(5L)).thenReturn(orden());

        ArchivoExportado a = service.orden("pdf", 5L, DestinoExportacion.DESCARGA);

        assertEquals("OC-000005-v2.pdf", a.nombre());
        assertEquals(1, a.filas());
        String texto;
        try (PDDocument pdf = Loader.loadPDF(a.contenido())) {
            texto = new PDFTextStripper().getText(pdf);
        }
        assertTrue(texto.contains("Ferretería El Tornillo"));
        assertTrue(texto.contains("NIT 900123456-7"));
        assertTrue(texto.contains("OC-000005"));
        assertTrue(texto.contains("Eléctricos del Norte"));
        assertTrue(texto.contains("901555444-1"), texto);
        assertTrue(texto.contains("ventas@norte.com · 3001234567"), texto);
        assertTrue(texto.contains("Cra 7 # 12-30"), texto);
        assertTrue(texto.contains("Emitida"), texto);
        assertFalse(texto.contains("EMITIDA"), texto);
        // cantidad e IVA sin decimales sobrantes; los montos con dos
        assertTrue(texto.contains("M 100 10.000,00 19 1.000.000,00"), texto);
        assertTrue(texto.contains("Cambio de cantidad"));
        assertTrue(texto.contains("1.190.000,00 COP"), texto);
        verify(auditoria).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), eq(EntidadAuditada.EXPORTACION), eq(5L),
                contains("OC-000005 v2"));
    }

    /** PNG real de 10 x 10 píxeles para el logo de los PDF. */
    private static byte[] pngReal() throws Exception {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(10, 10, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /** Cuenta las imágenes de la primera página del PDF. */
    private static int imagenes(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            int n = 0;
            for (var nombre : doc.getPage(0).getResources().getXObjectNames()) {
                if (doc.getPage(0).getResources().getXObject(nombre) instanceof
                        org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject) {
                    n++;
                }
            }
            return n;
        }
    }

    @Test
    void laOrdenEnPdfLlevaElLogoYLosTelefonosDeLaEmpresa() throws Exception {
        when(ordenes.obtener(5L)).thenReturn(orden());
        when(empresas.obtener()).thenReturn(new EmpresaResponse(1L, "Ferretería El Tornillo", "900123456-7",
                "Calle 10 # 5-20", "COP", null, null, null, 24, null, "tornillo", 5, 2, 30, false, null, "Tornillos",
                "601 555 0101", "300 555 0102", null, null, true));
        when(logoService.logo()).thenReturn(java.util.Optional.of(
                new com.proyecto.supply_core.empresa.service.LogoEmpresaService.Logo(pngReal(), "image/png")));

        ArchivoExportado a = service.orden("pdf", 5L, DestinoExportacion.DESCARGA);

        assertEquals("%PDF", new String(a.contenido(), 0, 4));
        assertEquals(1, imagenes(a.contenido()));
        try (PDDocument pdf = Loader.loadPDF(a.contenido())) {
            assertTrue(new PDFTextStripper().getText(pdf).contains("Tel. 601 555 0101 · 300 555 0102"));
        }
    }

    @Test
    void unLogoCorruptoNoRompeElPdfDeLaOrdenNiDelReporte() throws Exception {
        when(ordenes.obtener(5L)).thenReturn(orden());
        when(logoService.logo()).thenReturn(java.util.Optional.of(
                new com.proyecto.supply_core.empresa.service.LogoEmpresaService.Logo("no soy una imagen".getBytes(),
                        "image/png")));

        ArchivoExportado a = service.orden("pdf", 5L, DestinoExportacion.DESCARGA);
        assertEquals("%PDF", new String(a.contenido(), 0, 4));
        assertEquals(0, imagenes(a.contenido()));

        byte[] tabla = new com.proyecto.supply_core.exportacion.generador.TablaPdfGenerador().generar("Reporte",
                "Mes", empresas.obtener(), "Ana", List.of(new com.proyecto.supply_core.exportacion.generador
                        .TablaPdfGenerador.Seccion("S", List.of("A"), List.of(List.of("x")))), "basura".getBytes());
        assertEquals("%PDF", new String(tabla, 0, 4));
    }

    @Test
    void elPdfDeReportesLlevaElLogoYElNombreComercial() throws Exception {
        when(empresas.obtener()).thenReturn(new EmpresaResponse(1L, "Razón S.A.S.", "900123456-7", null, "COP", null,
                null, null, 24, null, "tornillo", 5, 2, 30, false, null, "Marca Comercial", null, null, null, null,
                true));
        byte[] tabla = new com.proyecto.supply_core.exportacion.generador.TablaPdfGenerador().generar("Reporte", "Mes",
                empresas.obtener(), "Ana", List.of(new com.proyecto.supply_core.exportacion.generador
                        .TablaPdfGenerador.Seccion("S", List.of("A"), List.of(List.of("x")))), pngReal());
        assertEquals(1, imagenes(tabla));
        try (PDDocument pdf = Loader.loadPDF(tabla)) {
            assertTrue(new PDFTextStripper().getText(pdf).contains("Marca Comercial — Reporte"));
        }
    }

    @Test
    void ordenDeOtraEmpresaONoVisibleNoSeExportaNiSeAudita() {
        when(ordenes.obtener(99L)).thenThrow(new NoEncontradoException("Orden", 99L));
        assertThrows(NoEncontradoException.class, () -> service.orden("pdf", 99L, DestinoExportacion.DESCARGA));
        verifyNoInteractions(auditoria, email);
    }

    @Test
    void elCorreoVaSoloAlUsuarioDeLaSesionConElAdjuntoYQuedaAuditado() {
        when(ordenes.obtener(5L)).thenReturn(orden());

        ArchivoExportado a = service.orden("pdf", 5L, DestinoExportacion.CORREO);

        ArgumentCaptor<Adjunto> adjunto = ArgumentCaptor.forClass(Adjunto.class);
        verify(email).enviarConAdjunto(eq("ana@ferreteria.com"), contains("OC-000005-v2.pdf"), anyString(),
                adjunto.capture());
        assertEquals("application/pdf", adjunto.getValue().contentType());
        assertEquals(a.contenido().length, adjunto.getValue().contenido().length);
        verify(auditoria).exito(eq(AccionAuditoria.EXPORTAR_CORREO), eq(EntidadAuditada.EXPORTACION), eq(5L),
                contains("para=ana@ferreteria.com"));
        verify(auditoria, never()).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), any(), any(), any());
    }

    @Test
    void siElCorreoFallaQuedaElFalloEnAuditoriaYSeAvisa() {
        when(movimientos.existencias(null, null)).thenReturn(List.of());
        doThrow(new IllegalStateException("SMTP caído")).when(email).enviarConAdjunto(any(), any(), any(), any());

        NegocioException ex = assertThrows(NegocioException.class,
                () -> service.stock("xlsx", null, null, DestinoExportacion.CORREO));

        assertEquals("CORREO_NO_ENVIADO", ex.getCodigo());
        verify(auditoria).fallo(eq(3L), eq(AccionAuditoria.EXPORTAR_CORREO), eq(EntidadAuditada.EXPORTACION), isNull(),
                contains("IllegalStateException"));
        verify(auditoria, never()).exito(any(), any(), any(), any());
    }

    @Test
    void unTextoLarguisimoNoEnsanchaLaColumnaSinLimite() throws Exception {
        when(movimientos.existencias(null, null)).thenReturn(List.of(
                new StockResponse(1L, "C-1", "x".repeat(300), "M", 4L, "Principal", BigDecimal.ONE)));

        ArchivoExportado a = service.stock("xlsx", null, null, DestinoExportacion.DESCARGA);

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.contenido()))) {
            assertEquals(ExcelGenerador.ANCHO_MAXIMO * 256, libro.getSheetAt(0).getColumnWidth(1));
        }
    }

    @Test
    void unUsuarioOCentroQueYaNoSeEncuentraSaleConSuIdSinRomperLaExportacion() throws Exception {
        SolicitudResumenResponse s = new SolicitudResumenResponse(9L, "SOL-000009", EstadoSolicitud.EN_RFQ, 8L, 40L,
                null, BigDecimal.ONE, true, null, LocalDateTime.of(2026, 10, 19, 9, 0));
        when(solicitudes.buscar(isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageResponse<>(List.of(s, s), 0, 2, 2, 1));
        when(usuarios.obtener(40L)).thenThrow(new NoEncontradoException("Usuario", 40L));

        ArchivoExportado a = service.solicitudes("xlsx", null, null, null, null, DestinoExportacion.DESCARGA);

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("En cotización (RFQ)", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("#8", hoja.getRow(5).getCell(2).getStringCellValue());
            assertEquals("#40", hoja.getRow(5).getCell(3).getStringCellValue());
        }
        // el mismo solicitante en varias filas se consulta una sola vez
        verify(usuarios, times(1)).obtener(40L);
    }

    /**
     * Spec 034: sin REPORTE_MARGEN la exportación no trae las columnas de costo y margen; con él sí.
     *
     * @throws Exception si falla leer el Excel
     */
    @Test
    void elReporteDeVentasExportaCostoYMargenSoloConElPermiso() throws Exception {
        com.proyecto.supply_core.reporte.dto.VentaReporte r = new com.proyecto.supply_core.reporte.dto.VentaReporte(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 27),
                com.proyecto.supply_core.reporte.enums.AgrupacionVenta.TIPO_SERVICIO,
                List.of(new com.proyecto.supply_core.reporte.dto.VentaReporte.Fila("MOSTRADOR", "Mostrador", 1,
                        BigDecimal.ONE, new BigDecimal("119.00"), BigDecimal.ZERO, new BigDecimal("119.00"),
                        new BigDecimal("100.00"), new BigDecimal("60.00"), new BigDecimal("40.00"),
                        new BigDecimal("40.00"), BigDecimal.ZERO)),
                new com.proyecto.supply_core.reporte.dto.VentaReporte.Totales(1, new BigDecimal("119.00"), BigDecimal.ZERO,
                        BigDecimal.ZERO, new BigDecimal("119.00"), new BigDecimal("100.00"), new BigDecimal("60.00"),
                        new BigDecimal("40.00"), new BigDecimal("40.00"), BigDecimal.ZERO, new BigDecimal("119.00")),
                false);
        when(ventaReporte.reporte(null, null, null, 4L)).thenReturn(r);

        ArchivoExportado sin = service.ventas("xlsx", null, null, null, 4L, DestinoExportacion.DESCARGA);
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(sin.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("Tipo de servicio", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("Base sin IVA", hoja.getRow(4).getCell(6).getStringCellValue());
            assertEquals(7, hoja.getRow(4).getLastCellNum(), "sin costo, margen ni margen %");
        }

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "ana@ferreteria.com", "Ana", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ArchivoExportado con = service.ventas("xlsx", null, null, null, 4L, DestinoExportacion.DESCARGA);
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(con.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals(10, hoja.getRow(4).getLastCellNum());
            assertEquals("Costo", hoja.getRow(4).getCell(7).getStringCellValue());
        }
    }

    /** Ventas anuladas (spec 049): el archivo trae las filas del filtro, quién anuló y autorizó, y queda auditado. */
    @Test
    void ventasAnuladasSalenEnExcelYPdfConElMismoFiltro() throws Exception {
        var reporteAnulaciones = mock(com.proyecto.supply_core.reporte.service.AnulacionesReporteService.class);
        service.setAnulaciones(reporteAnulaciones);
        var fila = new com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Fila(8L, "R1-000003",
                LocalDateTime.of(2026, 11, 1, 9, 0), LocalDateTime.of(2026, 12, 2, 10, 0), 2L, "Caja 1", 5L, "Carlos",
                6L, "Diana", "Supervisor Sergio", "Se registró dos veces", new BigDecimal("10000.00"), "TURNO_CERRADO");
        var reporte = new com.proyecto.supply_core.reporte.dto.AnulacionesReporte(LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2), new PageResponse<>(List.of(fila), 0, 1, 1, 1),
                new com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Totales(1, new BigDecimal("10000.00"), 1),
                List.of(new com.proyecto.supply_core.reporte.dto.AnulacionesReporte.PorPersona(6L, "Diana", 1,
                        new BigDecimal("10000.00"))), List.of(), List.of(), List.of());
        LocalDate desde = LocalDate.of(2026, 12, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 2);
        when(reporteAnulaciones.todas(desde, hasta, 2L, 5L, 6L, null)).thenReturn(reporte);

        ArchivoExportado xlsx = service.ventasAnuladas("xlsx", desde, hasta, 2L, 5L, 6L, null,
                DestinoExportacion.DESCARGA);

        assertEquals(1, xlsx.filas());
        assertTrue(xlsx.nombre().startsWith("ventas-anuladas-") && xlsx.nombre().endsWith(".xlsx"));
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("Venta", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("R1-000003", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Diana", hoja.getRow(5).getCell(5).getStringCellValue());
            assertEquals("Supervisor Sergio", hoja.getRow(5).getCell(6).getStringCellValue());
            assertEquals(10000.0, hoja.getRow(5).getCell(8).getNumericCellValue());
            assertEquals("Turno cerrado", hoja.getRow(5).getCell(9).getStringCellValue());
        }
        ArchivoExportado pdf = service.ventasAnuladas("pdf", desde, hasta, 2L, 5L, 6L, null,
                DestinoExportacion.DESCARGA);
        String texto;
        try (PDDocument doc = Loader.loadPDF(pdf.contenido())) {
            texto = new PDFTextStripper().getText(doc);
        }
        assertTrue(texto.contains("Ventas anuladas") && texto.contains("R1-000003") && texto.contains("Diana"), texto);
        verify(auditoria, times(2)).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), eq(EntidadAuditada.EXPORTACION),
                isNull(), contains("VENTAS_ANULADAS"));
        assertThrows(FormatoNoSoportadoException.class, () -> service.ventasAnuladas("csv", desde, hasta, null, null,
                null, null, DestinoExportacion.DESCARGA));
    }

    @Test
    void laClasificacionDeProductosSaleEnExcelYPdfConLosMismosDatosDeLaLista() throws Exception {
        var clasificacion = mock(com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService.class);
        service.setClasificacionService(clasificacion);
        var filtro = new com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService.Filtro(
                com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.ESTRATEGICO, null, null, false, null);
        var fila = new com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionFila(7L, "TUB-1", "Tubo cobre",
                com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad.SIMPLE, null,
                com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.ESTRATEGICO,
                com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.ESTRATEGICO, false,
                new BigDecimal("1500000.00"), new BigDecimal("80.0000"), 6, 1, 20, null, new BigDecimal("80.00"), "A",
                "Z", new BigDecimal("900000.00"), new BigDecimal("7.1414"), true, true, LocalDateTime.of(2026, 12, 1, 2, 30));
        when(clasificacion.lista(eq(filtro), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(fila), 0, 10000, 1, 1));

        ArchivoExportado xlsx = service.clasificacion("xlsx", filtro, DestinoExportacion.DESCARGA);

        assertEquals(1, xlsx.filas());
        assertTrue(xlsx.nombre().startsWith("clasificacion-productos-") && xlsx.nombre().endsWith(".xlsx"));
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx.contenido()))) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals("Código", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("TUB-1", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Estratégico", hoja.getRow(5).getCell(3).getStringCellValue());
            assertEquals("Sí", hoja.getRow(5).getCell(4).getStringCellValue());
        }
        ArchivoExportado pdf = service.clasificacion("pdf", filtro, DestinoExportacion.DESCARGA);
        try (PDDocument doc = Loader.loadPDF(pdf.contenido())) {
            assertTrue(new PDFTextStripper().getText(doc).contains("Clasificación de productos"));
        }
        verify(auditoria, times(2)).exito(eq(AccionAuditoria.EXPORTAR_ARCHIVO), eq(EntidadAuditada.EXPORTACION),
                isNull(), contains("CLASIFICACION_PRODUCTOS"));
        assertThrows(FormatoNoSoportadoException.class,
                () -> service.clasificacion("csv", filtro, DestinoExportacion.DESCARGA));
    }

    private static UsuarioResponse usuario(Long id, String nombre) {
        return new UsuarioResponse(id, nombre, "u" + id + "@ferreteria.com", true, Set.of("COMPRADOR"), null, null,
                null, null, false, com.proyecto.supply_core.usuario.enums.TipoCredencial.CLAVE, false);
    }

    private static OrdenResponse orden() {
        return new OrdenResponse(5L, "OC-000005", 2, 4L, "Cambio de cantidad", EstadoOrden.EMITIDA, 8L, null, 6L, 11L,
                "Eléctricos del Norte", 2L, "Principal", "Calle 10 # 5-20", LocalDate.of(2026, 11, 5),
                new BigDecimal("1000000.00"), new BigDecimal("190000.00"), new BigDecimal("1190000.00"),
                LocalDateTime.of(2026, 10, 28, 10, 0),
                List.of(new OrdenResponse.Linea(1L, 7L, "CAB-12", "Cable 12 AWG", "M", new BigDecimal("100"),
                        new BigDecimal("10000.00"), new BigDecimal("19.00"), new BigDecimal("1000000.00"), null, null, null, null)),
                List.of());
    }
}
