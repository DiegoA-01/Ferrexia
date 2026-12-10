package com.proyecto.supply_core.empresa.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.documento.enums.TipoArchivo;
import com.proyecto.supply_core.documento.storage.StorageClient;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;

/**
 * Logo de la empresa (spec 062): subir, quitar y leer. Solo se aceptan PNG y JPEG, decididos por la firma del
 * contenido (no por el nombre ni por el {@code Content-Type}), de hasta 256 KB. La empresa sale siempre del
 * contexto de la sesión.
 */
@Service
public class LogoEmpresaService {

    /** Tamaño máximo del logo en bytes (256 KB). */
    public static final long TAMANO_MAXIMO = 262_144L;

    /** Lado máximo del logo en píxeles. */
    public static final int LADO_MAXIMO_PX = 2000;

    private static final Logger log = LoggerFactory.getLogger(LogoEmpresaService.class);

    private final EmpresaRepository empresaRepository;
    private final StorageClient storageClient;
    private final AuditoriaService auditoriaService;

    /**
     * @param empresaRepository acceso a la empresa
     * @param storageClient     almacenamiento de archivos
     * @param auditoriaService  registro de cambios
     */
    public LogoEmpresaService(EmpresaRepository empresaRepository, StorageClient storageClient,
            AuditoriaService auditoriaService) {
        this.empresaRepository = empresaRepository;
        this.storageClient = storageClient;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Logo ya leído: bytes y tipo MIME.
     *
     * @param bytes contenido del archivo
     * @param mime  {@code image/png} o {@code image/jpeg}
     */
    public record Logo(byte[] bytes, String mime) {
    }

    /**
     * Guarda el logo de la empresa; si ya había uno, lo reemplaza y borra el anterior después del commit.
     *
     * @param archivo imagen recibida
     * @throws ParametroInvalidoException {@code LOGO_VACIO}, {@code LOGO_MUY_GRANDE}, {@code LOGO_FORMATO} o
     *                                    {@code LOGO_DIMENSIONES}
     */
    @Transactional
    public void subir(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ParametroInvalidoException("LOGO_VACIO", "El archivo está vacío");
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ParametroInvalidoException("LOGO_MUY_GRANDE", "El logo supera el máximo de 256 KB");
        }
        TipoArchivo tipo = tipoPorFirma(archivo);
        validarDimensiones(archivo);
        Empresa e = buscar();
        String anterior = e.getLogoClave();

        String clave;
        try (InputStream in = archivo.getInputStream()) {
            clave = storageClient.guardar(in, tipo.extensionPrincipal());
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer el archivo recibido", ex);
        }
        borrarSiSeRevierte(clave);
        e.setLogoClave(clave);
        e.setLogoMime(tipo.mime());
        borrarDespuesDelCommit(anterior);
        auditoriaService.exito(AccionAuditoria.EMPRESA_LOGO, EntidadAuditada.EMPRESA, e.getId(),
                "subido; tipo=" + tipo.mime() + "; bytes=" + archivo.getSize());
    }

    /**
     * Quita el logo (idempotente: sin logo no hace nada) y borra el archivo después del commit.
     */
    @Transactional
    public void quitar() {
        Empresa e = buscar();
        String anterior = e.getLogoClave();
        if (anterior == null) {
            return;
        }
        e.setLogoClave(null);
        e.setLogoMime(null);
        borrarDespuesDelCommit(anterior);
        auditoriaService.exito(AccionAuditoria.EMPRESA_LOGO, EntidadAuditada.EMPRESA, e.getId(), "quitado");
    }

    /**
     * Lee el logo de la empresa de la sesión.
     *
     * @return logo, o vacío si no tiene o el archivo ya no está en el almacenamiento
     */
    @Transactional(readOnly = true)
    public Optional<Logo> logo() {
        Empresa e = buscar();
        if (e.getLogoClave() == null || e.getLogoMime() == null) {
            return Optional.empty();
        }
        try (InputStream in = storageClient.abrir(e.getLogoClave()).getInputStream()) {
            return Optional.of(new Logo(in.readAllBytes(), e.getLogoMime()));
        } catch (IOException | RuntimeException ex) { // incluye NoEncontradoException, clave inválida, etc.
            log.warn("No se pudo leer el logo de la empresa {}: {}", e.getId(), ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Logo como data URL ya validado, para incrustarlo en el tiquete.
     *
     * @return {@code data:image/png;base64,...} o {@code null} si no hay logo
     */
    @Transactional(readOnly = true)
    public String logoDataUrl() {
        return logo().map(l -> "data:" + l.mime() + ";base64," + Base64.getEncoder().encodeToString(l.bytes()))
                .orElse(null);
    }

    /**
     * Reconoce el tipo real por la firma: solo PNG o JPEG.
     *
     * @param archivo archivo recibido
     * @return tipo detectado
     * @throws ParametroInvalidoException {@code LOGO_FORMATO} si no es PNG ni JPEG
     */
    private static TipoArchivo tipoPorFirma(MultipartFile archivo) {
        byte[] cabecera;
        try (InputStream in = archivo.getInputStream()) {
            cabecera = in.readNBytes(TipoArchivo.BYTES_FIRMA);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer el archivo recibido", ex);
        }
        for (TipoArchivo t : new TipoArchivo[] { TipoArchivo.PNG, TipoArchivo.JPEG }) {
            if (t.coincide(cabecera)) {
                return t;
            }
        }
        throw new ParametroInvalidoException("LOGO_FORMATO", "Suba un PNG o JPG");
    }

    /**
     * Lee solo la cabecera de la imagen (sin decodificar píxeles) y rechaza la que no se pueda leer o pase del
     * máximo de píxeles por lado.
     *
     * @param archivo archivo recibido
     * @throws ParametroInvalidoException {@code LOGO_DIMENSIONES}
     */
    private static void validarDimensiones(MultipartFile archivo) {
        try (InputStream in = archivo.getInputStream(); ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> lectores = iis == null ? null : ImageIO.getImageReaders(iis);
            if (lectores == null || !lectores.hasNext()) {
                throw new ParametroInvalidoException("LOGO_DIMENSIONES", "No se pudo leer la imagen");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(iis, true, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if (ancho <= 0 || alto <= 0 || ancho > LADO_MAXIMO_PX || alto > LADO_MAXIMO_PX) {
                    throw new ParametroInvalidoException("LOGO_DIMENSIONES",
                            "El logo no puede pasar de " + LADO_MAXIMO_PX + " x " + LADO_MAXIMO_PX + " px");
                }
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ParametroInvalidoException p) {
                throw p;
            }
            throw new ParametroInvalidoException("LOGO_DIMENSIONES", "No se pudo leer la imagen");
        }
    }

    /**
     * Si la transacción termina en rollback, borra el archivo nuevo.
     *
     * @param clave clave del archivo recién guardado
     */
    private void borrarSiSeRevierte(String clave) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    storageClient.eliminar(clave);
                }
            }
        });
    }

    /**
     * Borra el archivo viejo solo si la transacción termina bien.
     *
     * @param clave clave del archivo anterior ({@code null} = no había)
     */
    private void borrarDespuesDelCommit(String clave) {
        if (clave == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storageClient.eliminar(clave); // sin transacción no hay commit que esperar
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storageClient.eliminar(clave);
            }
        });
    }

    /**
     * Carga la empresa de la sesión.
     *
     * @return entidad
     * @throws NoEncontradoException si no existe
     */
    private Empresa buscar() {
        Long id = EmpresaContexto.requerida();
        return empresaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Empresa", id));
    }
}
