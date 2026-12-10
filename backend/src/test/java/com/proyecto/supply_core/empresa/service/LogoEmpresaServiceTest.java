package com.proyecto.supply_core.empresa.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.documento.storage.LocalStorageClient;
import com.proyecto.supply_core.documento.storage.StorageClient;
import com.proyecto.supply_core.documento.storage.StorageProperties;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/** Subir, quitar y leer el logo de la empresa (spec 062). */
class LogoEmpresaServiceTest {

    private static final byte[] PNG = imagen("png", 4, 4);
    private static final byte[] JPG = imagen("jpg", 4, 4);

    /**
     * @param formato {@code png} o {@code jpg}
     * @param ancho   ancho en píxeles
     * @param alto    alto en píxeles
     * @return imagen real codificada
     */
    private static byte[] imagen(String formato, int ancho, int alto) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(ancho, alto,
                    java.awt.image.BufferedImage.TYPE_INT_RGB), formato, out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * @param ancho ancho que declara el IHDR
     * @param alto  alto que declara el IHDR
     * @return PNG real con el IHDR reescrito (el CRC no se recalcula: la cabecera se lee sin validarlo)
     */
    private static byte[] pngQueDeclara(int ancho, int alto) {
        byte[] b = imagen("png", 1, 1).clone();
        java.nio.ByteBuffer.wrap(b).putInt(16, ancho).putInt(20, alto);
        return b;
    }

    @TempDir
    Path carpeta;

    private final EmpresaRepository repo = mock(EmpresaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private StorageClient storage;
    private LogoEmpresaService service;
    private Empresa empresa;


    @BeforeEach
    void preparar() {
        storage = new LocalStorageClient(new StorageProperties(carpeta.toString(), 1024));
        service = new LogoEmpresaService(repo, storage, auditoria);
        empresa = new Empresa();
        empresa.setId(1L);
        when(repo.findById(1L)).thenReturn(Optional.of(empresa));
        EmpresaContexto.fijar(1L);
    }

    @AfterEach
    void limpiar() {
        EmpresaContexto.limpiar();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static MockMultipartFile archivo(String nombre, byte[] bytes) {
        return new MockMultipartFile("archivo", nombre, "image/png", bytes);
    }

    private long archivosEnDisco() throws Exception {
        try (var f = Files.walk(carpeta)) {
            return f.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void unPngValidoSeGuardaConSuClaveYMimeYQuedaAuditado() throws Exception {
        service.subir(archivo("logo.png", PNG));

        assertNotNull(empresa.getLogoClave());
        assertEquals("image/png", empresa.getLogoMime());
        assertEquals(1, archivosEnDisco());
        verify(auditoria).exito(eq(AccionAuditoria.EMPRESA_LOGO), eq(EntidadAuditada.EMPRESA), eq(1L),
                eq("subido; tipo=image/png; bytes=" + PNG.length));
        assertArrayEquals(PNG, service.logo().orElseThrow().bytes());
        assertTrue(service.logoDataUrl().startsWith("data:image/png;base64,"));
    }

    @Test
    void unJpegTambienSeAcepta() {
        service.subir(archivo("foto.jpg", JPG));
        assertEquals("image/jpeg", empresa.getLogoMime());
    }

    @Test
    void unPngQueEnRealidadEsPdfSeRechazaPorSuFirma() throws Exception {
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.png", "%PDF-1.7 contenido".getBytes())));
        assertEquals("LOGO_FORMATO", e.getCodigo());
        assertEquals(0, archivosEnDisco());
        assertNull(empresa.getLogoClave());
        verifyNoInteractions(auditoria);
    }

    @Test
    void svgYWebpSeRechazan() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes();
        byte[] webp = { 'R', 'I', 'F', 'F', 1, 0, 0, 0, 'W', 'E', 'B', 'P' };
        assertEquals("LOGO_FORMATO", assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.svg", svg))).getCodigo());
        assertEquals("LOGO_FORMATO", assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.png", webp))).getCodigo());
    }

    @Test
    void masDe256KbSeRechaza() {
        byte[] grande = new byte[262_145];
        System.arraycopy(PNG, 0, grande, 0, PNG.length);
        assertEquals("LOGO_MUY_GRANDE", assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.png", grande))).getCodigo());
        // justo en el límite sí pasa
        byte[] limite = new byte[262_144];
        System.arraycopy(PNG, 0, limite, 0, PNG.length);
        service.subir(archivo("logo.png", limite));
        assertNotNull(empresa.getLogoClave());
    }

    @Test
    void unPngQueDeclaraDimensionesEnormesSeRechazaSinDecodificarlo() throws Exception {
        for (byte[] enorme : new byte[][] { pngQueDeclara(50_000, 50_000), pngQueDeclara(2001, 10),
                pngQueDeclara(10, 2001) }) {
            assertEquals("LOGO_DIMENSIONES", assertThrows(ParametroInvalidoException.class,
                    () -> service.subir(archivo("logo.png", enorme))).getCodigo());
        }
        assertEquals(0, archivosEnDisco());
        assertNull(empresa.getLogoClave());
        verifyNoInteractions(auditoria);
    }

    @Test
    void unaImagenIlegibleSeRechazaConLogoDimensiones() {
        byte[] roto = java.util.Arrays.copyOf(PNG, 12); // firma y nada más
        assertEquals("LOGO_DIMENSIONES", assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.png", roto))).getCodigo());
    }

    @Test
    void justoEn2000PorLadoSePermite() {
        service.subir(archivo("logo.png", pngQueDeclara(2000, 2000)));
        assertNotNull(empresa.getLogoClave());
    }

    @Test
    void unaClaveInvalidaDelAlmacenamientoNoRompeLaLectura() {
        empresa.setLogoClave("../fuera");
        empresa.setLogoMime("image/png");
        assertTrue(service.logo().isEmpty());
        assertNull(service.logoDataUrl());
    }

    @Test
    void unArchivoVacioSeRechaza() {
        assertEquals("LOGO_VACIO", assertThrows(ParametroInvalidoException.class,
                () -> service.subir(archivo("logo.png", new byte[0]))).getCodigo());
    }

    @Test
    void cambiarElLogoBorraElAnteriorSoloDespuesDelCommit() throws Exception {
        service.subir(archivo("a.png", PNG));
        String primera = empresa.getLogoClave();

        TransactionSynchronizationManager.initSynchronization();
        service.subir(archivo("b.png", PNG));
        String segunda = empresa.getLogoClave();
        assertFalse(primera.equals(segunda));
        // antes del commit los dos archivos siguen en disco
        assertEquals(2, archivosEnDisco());
        List<TransactionSynchronization> sincros = TransactionSynchronizationManager.getSynchronizations();
        sincros.forEach(TransactionSynchronization::afterCommit);
        assertEquals(1, archivosEnDisco());
        assertTrue(Files.exists(carpeta.resolve(segunda)));
    }

    @Test
    void siLaTransaccionSeRevierteSeBorraElNuevoYSeConservaElAnterior() throws Exception {
        service.subir(archivo("a.png", PNG));

        TransactionSynchronizationManager.initSynchronization();
        service.subir(archivo("b.png", PNG));
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertEquals(1, archivosEnDisco());
    }

    @Test
    void quitarLimpiaBorraElArchivoYEsIdempotente() throws Exception {
        service.quitar(); // sin logo: no hace nada ni audita
        verify(auditoria, never()).exito(eq(AccionAuditoria.EMPRESA_LOGO), eq(EntidadAuditada.EMPRESA), eq(1L), anyString());

        service.subir(archivo("a.png", PNG));
        service.quitar();
        assertNull(empresa.getLogoClave());
        assertNull(empresa.getLogoMime());
        assertEquals(0, archivosEnDisco());
        verify(auditoria).exito(AccionAuditoria.EMPRESA_LOGO, EntidadAuditada.EMPRESA, 1L, "quitado");
        assertTrue(service.logo().isEmpty());
        assertNull(service.logoDataUrl());
    }

    @Test
    void siElArchivoYaNoEstaEnDiscoElLogoSaleVacioSinFallar() throws Exception {
        service.subir(archivo("a.png", PNG));
        try (var f = Files.walk(carpeta)) {
            for (Path p : f.filter(Files::isRegularFile).toList()) {
                Files.delete(p);
            }
        }
        assertTrue(service.logo().isEmpty());
    }
}
