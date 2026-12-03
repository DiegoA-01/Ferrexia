package com.proyecto.supply_core.proveedor.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.compra.rfq.repository.RfqRepository;
import com.proyecto.supply_core.notificacion.email.EmailClient;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.dto.AvisoProveedorResponse;
import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.MedioAviso;
import com.proyecto.supply_core.proveedor.repository.AvisoProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;

/**
 * Avisos al proveedor (spec 051, D31). Los proveedores no tienen cuenta desde la spec 031: el aviso sale a su correo de
 * contacto (si la empresa no apagó el correo de ese evento) y siempre queda registrado, con el texto listo para copiar a
 * WhatsApp cuando no tiene correo. El correo sale al confirmar la transacción; si falla, se registra en el log y el
 * aviso queda igual (nunca deshace la operación que lo originó).
 */
@Service
public class AvisoProveedorService {

    private static final Logger log = LoggerFactory.getLogger(AvisoProveedorService.class);
    /** Largo máximo del mensaje guardado. */
    private static final int MAXIMO = 1000;

    private final AvisoProveedorRepository avisoRepository;
    private final ProveedorRepository proveedorRepository;
    private final RfqRepository rfqRepository;
    private final NotificacionService notificacionService;
    private final EmailClient emailClient;

    /**
     * @param avisoRepository     registro de avisos
     * @param proveedorRepository proveedores (razón social para el registro)
     * @param rfqRepository       RFQ (para validar el registro que se consulta)
     * @param notificacionService canales activos por evento
     * @param emailClient         envío de correos
     */
    public AvisoProveedorService(AvisoProveedorRepository avisoRepository, ProveedorRepository proveedorRepository,
            RfqRepository rfqRepository, NotificacionService notificacionService, EmailClient emailClient) {
        this.avisoRepository = avisoRepository;
        this.proveedorRepository = proveedorRepository;
        this.rfqRepository = rfqRepository;
        this.notificacionService = notificacionService;
        this.emailClient = emailClient;
    }

    /**
     * Avisa al proveedor por correo (si tiene y el evento tiene el correo activo) y lo registra.
     *
     * @param p       proveedor
     * @param evento  qué se le avisa
     * @param rfqId   RFQ del aviso ({@code null} si es de una orden)
     * @param ordenId orden del aviso ({@code null} si es de una RFQ)
     * @param mensaje texto del aviso (el asunto sale del evento)
     * @return aviso registrado
     */
    @Transactional
    public AvisoProveedor avisar(Proveedor p, EventoNotificacion evento, Long rfqId, Long ordenId, String mensaje) {
        String correo = p.getCorreoContacto() == null || p.getCorreoContacto().isBlank() ? null : p.getCorreoContacto().trim();
        MedioAviso medio = correo == null ? MedioAviso.SIN_CORREO
                : notificacionService.correoActivo(evento) ? MedioAviso.EMAIL : MedioAviso.CORREO_DESACTIVADO;
        AvisoProveedor a = guardar(p, evento, rfqId, ordenId, medio, medio == MedioAviso.EMAIL ? correo : null,
                evento.asunto(), mensaje);
        if (medio == MedioAviso.EMAIL) {
            String asunto = a.getAsunto();
            String cuerpo = "Hola " + p.getRazonSocial() + ",\n\n" + a.getMensaje();
            despuesDelCommit(() -> enviar(correo, asunto, cuerpo));
        }
        return a;
    }

    /**
     * Registra un aviso que otro servicio ya envió (la invitación con su enlace, el PDF de la orden).
     *
     * @param p       proveedor
     * @param evento  qué se le avisó
     * @param rfqId   RFQ ({@code null} si es de una orden)
     * @param ordenId orden ({@code null} si es de una RFQ)
     * @param enviado {@code true} si salió por correo; {@code false} si no tiene correo
     * @param asunto  asunto
     * @param mensaje texto (sin enlaces para cotizar)
     * @return aviso registrado
     */
    @Transactional
    public AvisoProveedor registrar(Proveedor p, EventoNotificacion evento, Long rfqId, Long ordenId, boolean enviado,
            String asunto, String mensaje) {
        return guardar(p, evento, rfqId, ordenId, enviado ? MedioAviso.EMAIL : MedioAviso.SIN_CORREO,
                enviado ? p.getCorreoContacto() : null, asunto, mensaje);
    }

    /**
     * Como {@link #registrar}, con el id del proveedor (para quien no tiene la entidad a mano).
     *
     * @param proveedorId proveedor
     * @param evento      qué se le avisó
     * @param rfqId       RFQ ({@code null} si es de una orden)
     * @param ordenId     orden ({@code null} si es de una RFQ)
     * @param enviado     {@code true} si salió por correo
     * @param asunto      asunto
     * @param mensaje     texto
     * @return aviso registrado
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     */
    @Transactional
    public AvisoProveedor registrarDe(Long proveedorId, EventoNotificacion evento, Long rfqId, Long ordenId,
            boolean enviado, String asunto, String mensaje) {
        Proveedor p = proveedorRepository.findById(proveedorId)
                .orElseThrow(() -> new NoEncontradoException("Proveedor", proveedorId));
        return registrar(p, evento, rfqId, ordenId, enviado, asunto, mensaje);
    }

    /**
     * Avisos de una RFQ y de las órdenes que salieron de ella.
     *
     * @param rfqId RFQ
     * @return avisos, del más viejo al más nuevo
     * @throws NoEncontradoException si la RFQ no existe en la empresa
     */
    @Transactional(readOnly = true)
    public List<AvisoProveedorResponse> deRfq(Long rfqId) {
        rfqRepository.findById(rfqId).orElseThrow(() -> new NoEncontradoException("RFQ", rfqId));
        List<AvisoProveedor> avisos = avisoRepository.deRfq(rfqId);
        Map<Long, String> nombres = proveedorRepository.findAllById(avisos.stream().map(AvisoProveedor::getProveedorId)
                .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Proveedor::getId, Proveedor::getRazonSocial, (x, y) -> x));
        return avisos.stream().map(a -> AvisoProveedorResponse.of(a, nombres.getOrDefault(a.getProveedorId(), "—")))
                .toList();
    }

    // ----------------------------------------------------------------- apoyo

    private AvisoProveedor guardar(Proveedor p, EventoNotificacion evento, Long rfqId, Long ordenId, MedioAviso medio,
            String destino, String asunto, String mensaje) {
        AvisoProveedor a = new AvisoProveedor();
        a.setProveedorId(p.getId());
        a.setRfqId(rfqId);
        a.setOrdenId(ordenId);
        a.setEvento(evento);
        a.setMedio(medio);
        a.setDestino(destino);
        a.setAsunto(recortar(asunto, 200));
        a.setMensaje(recortar(mensaje, MAXIMO));
        return avisoRepository.save(a);
    }

    private void enviar(String para, String asunto, String cuerpo) {
        try {
            emailClient.enviar(para, asunto, cuerpo);
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar el aviso '{}' a {}: {}", asunto, para, e.getClass().getSimpleName());
        }
    }

    private static String recortar(String texto, int maximo) {
        String t = texto == null ? "" : texto.trim();
        return t.length() <= maximo ? t : t.substring(0, maximo - 1) + "…";
    }

    /**
     * Ejecuta la acción cuando la transacción actual confirme; sin transacción, de inmediato.
     *
     * @param accion acción
     */
    private static void despuesDelCommit(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** Envía al confirmar la transacción. */
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }
}
