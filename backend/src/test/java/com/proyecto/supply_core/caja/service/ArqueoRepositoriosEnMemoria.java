package com.proyecto.supply_core.caja.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.proyecto.supply_core.caja.entity.TurnoArqueoIntento;
import com.proyecto.supply_core.caja.entity.TurnoArqueoMedio;
import com.proyecto.supply_core.caja.entity.TurnoArqueoSoporte;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.OrigenArqueo;
import com.proyecto.supply_core.caja.repository.TurnoArqueoIntentoRepository;
import com.proyecto.supply_core.caja.repository.TurnoArqueoMedioRepository;
import com.proyecto.supply_core.caja.repository.TurnoArqueoSoporteRepository;

/**
 * Repositorios del arqueo (spec 066) que guardan en listas en vez de en la base, para probar los servicios sin MySQL.
 * Se comportan como los reales: asignan el id al guardar y responden las mismas consultas.
 */
final class ArqueoRepositoriosEnMemoria {

    /** Intentos guardados, en orden. */
    final List<TurnoArqueoIntento> intentos = new ArrayList<>();
    /** Filas por medio guardadas, en orden. */
    final List<TurnoArqueoMedio> medios = new ArrayList<>();
    /** Soportes guardados, en orden. */
    final List<TurnoArqueoSoporte> soportes = new ArrayList<>();
    /** Repositorio de intentos (doble que escribe en {@link #intentos}). */
    final TurnoArqueoIntentoRepository intentoRepository = mock(TurnoArqueoIntentoRepository.class);
    /** Repositorio de medios (doble que escribe en {@link #medios}). */
    final TurnoArqueoMedioRepository medioRepository = mock(TurnoArqueoMedioRepository.class);
    /** Repositorio de soportes (doble que escribe en {@link #soportes}). */
    final TurnoArqueoSoporteRepository soporteRepository = mock(TurnoArqueoSoporteRepository.class);

    /** Arma los tres dobles con sus respuestas. */
    ArqueoRepositoriosEnMemoria() {
        lenient().when(intentoRepository.saveAndFlush(any())).thenAnswer(i -> {
            TurnoArqueoIntento n = i.getArgument(0);
            n.setId((long) intentos.size() + 1);
            intentos.add(n);
            return n;
        });
        lenient().when(intentoRepository.countByTurnoIdAndOrigen(anyLong(), any())).thenAnswer(i ->
                intentos.stream().filter(n -> n.getTurnoId().equals(i.getArgument(0)) && n.getOrigen() == i.getArgument(1)).count());
        lenient().when(intentoRepository.findFirstByTurnoIdAndOrigenOrderByNumeroDesc(anyLong(), any())).thenAnswer(i ->
                intentos.stream().filter(n -> n.getTurnoId().equals(i.getArgument(0)) && n.getOrigen() == i.getArgument(1))
                        .max(Comparator.comparingInt(TurnoArqueoIntento::getNumero)));
        lenient().when(intentoRepository.existsByTurnoIdAndOrigenAndContadoPorUsuarioId(anyLong(), any(), anyLong())).thenAnswer(i ->
                intentos.stream().anyMatch(n -> n.getTurnoId().equals(i.getArgument(0)) && n.getOrigen() == i.getArgument(1)
                        && n.getContadoPorUsuarioId().equals(i.getArgument(2))));
        lenient().when(intentoRepository.findByTurnoIdOrderByOrigenAscNumeroAsc(anyLong())).thenAnswer(i ->
                intentos.stream().filter(n -> n.getTurnoId().equals(i.getArgument(0)))
                        .sorted(Comparator.comparing(TurnoArqueoIntento::getOrigen).thenComparingInt(TurnoArqueoIntento::getNumero))
                        .toList());
        lenient().when(medioRepository.saveAll(any())).thenAnswer(i -> {
            Iterable<TurnoArqueoMedio> filas = i.getArgument(0);
            List<TurnoArqueoMedio> guardadas = new ArrayList<>();
            filas.forEach(m -> {
                m.setId((long) medios.size() + 1);
                medios.add(m);
                guardadas.add(m);
            });
            return guardadas;
        });
        lenient().when(medioRepository.findByIntentoIdIn(anyCollection())).thenAnswer(i -> {
            java.util.Collection<Long> ids = i.getArgument(0);
            return medios.stream().filter(m -> ids.contains(m.getIntentoId())).toList();
        });
        lenient().when(soporteRepository.findByTurnoIdOrderByIdAsc(anyLong())).thenAnswer(i ->
                soportes.stream().filter(s -> s.getTurnoId().equals(i.getArgument(0))).toList());
        lenient().when(soporteRepository.countByTurnoIdAndMedio(anyLong(), any())).thenAnswer(i ->
                soportes.stream().filter(s -> s.getTurnoId().equals(i.getArgument(0)) && s.getMedio() == i.getArgument(1)).count());
        lenient().when(soporteRepository.save(any())).thenAnswer(i -> {
            TurnoArqueoSoporte s = i.getArgument(0);
            s.setId((long) soportes.size() + 1);
            soportes.add(s);
            return s;
        });
    }

    /**
     * Guarda de una vez un intento del cajero con los cinco medios, como si ya se hubiera enviado.
     *
     * @param turnoId   turno
     * @param origen    cajero o supervisor
     * @param numero    número del intento
     * @param usuarioId quien contó
     * @param contado   contado por medio, en el orden del enum (EFECTIVO, TARJETA_DEBITO, TARJETA_CREDITO, TRANSFERENCIA, BILLETERA)
     * @param esperado  esperado por medio, mismo orden
     * @param tolerancia tolerancia con la que se decide el semáforo
     * @return el intento guardado
     */
    TurnoArqueoIntento sembrar(long turnoId, OrigenArqueo origen, int numero, long usuarioId, long[] contado,
            long[] esperado, long tolerancia) {
        TurnoArqueoIntento n = new TurnoArqueoIntento();
        n.setTurnoId(turnoId);
        n.setOrigen(origen);
        n.setNumero(numero);
        n.setContadoPorUsuarioId(usuarioId);
        n.setCreadoEn(java.time.LocalDateTime.now());
        n.setId((long) intentos.size() + 1);
        boolean todo = true;
        intentos.add(n);
        for (int k = 0; k < MedioPago.values().length; k++) {
            TurnoArqueoMedio m = new TurnoArqueoMedio();
            m.setId((long) medios.size() + 1);
            m.setIntentoId(n.getId());
            m.setMedio(MedioPago.values()[k]);
            m.setContado(java.math.BigDecimal.valueOf(contado[k]).setScale(2));
            m.setEsperado(java.math.BigDecimal.valueOf(esperado[k]).setScale(2));
            m.setDiferencia(m.getContado().subtract(m.getEsperado()));
            m.setCuadra(m.getDiferencia().abs().compareTo(java.math.BigDecimal.valueOf(tolerancia)) <= 0);
            m.setRecontado(true);
            todo &= m.isCuadra();
            medios.add(m);
        }
        n.setTodoCuadra(todo);
        return n;
    }
}
