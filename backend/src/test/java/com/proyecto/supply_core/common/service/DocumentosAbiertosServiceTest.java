package com.proyecto.supply_core.common.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;

/** Spec 046: la revisión de documentos abiertos arma una consulta por tipo, siempre con la empresa del contexto. */
class DocumentosAbiertosServiceTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DocumentosAbiertosService servicio = new DocumentosAbiertosService(jdbc);

    @Test
    void sinProductosNoConsultaNada() {
        assertTrue(servicio.deProductos(List.of()).isEmpty());
        verify(jdbc, never()).queryForList(anyString(), eq(String.class), org.mockito.ArgumentMatchers.any(Object[].class));
    }

    @Test
    void cadaConsultaDeProductoFiltraPorLaEmpresaDelContextoYLosProductosPedidos() {
        List<String> sqls = new ArrayList<>();
        List<List<Object>> argumentos = new ArrayList<>();
        when(jdbc.queryForList(anyString(), eq(String.class), org.mockito.ArgumentMatchers.any(Object[].class)))
                .thenAnswer(inv -> {
                    sqls.add(inv.getArgument(0));
                    List<Object> args = new ArrayList<>();
                    for (int i = 2; i < inv.getArguments().length; i++) {
                        args.add(inv.getArgument(i));
                    }
                    argumentos.add(args);
                    return List.of();
                });

        EmpresaContexto.como(5L, () -> servicio.deProductos(List.of(10L, 11L)));

        // solicitud, RFQ, orden, pedido de venta, pedido interno, despacho, contrato y traslado
        assertEquals(8, sqls.size());
        for (int i = 0; i < sqls.size() - 1; i++) {
            assertTrue(sqls.get(i).contains("empresa_id = ?"), sqls.get(i));
            assertEquals(List.of(5L, 10L, 11L), argumentos.get(i));
        }
        // el traslado toca dos empresas: la nuestra como origen o como destino
        assertTrue(sqls.get(7).contains("empresa_origen_id = ?") && sqls.get(7).contains("empresa_destino_id = ?"));
        assertEquals(List.of(5L, 10L, 11L, 5L, 10L, 11L), argumentos.get(7));
    }

    @Test
    void poneUnPrefijoALosConsecutivosEncontrados() {
        when(jdbc.queryForList(anyString(), eq(String.class), org.mockito.ArgumentMatchers.any(Object[].class)))
                .thenAnswer(inv -> ((String) inv.getArgument(0)).contains("FROM orden_compra")
                        ? List.of("OC-0001") : List.of());

        List<String> abiertos = EmpresaContexto.como(5L, () -> servicio.deProductos(List.of(10L)));

        assertEquals(List.of("Orden OC-0001"), abiertos);
    }

    @Test
    void lasConsultasDeProveedorLlevanEmpresaYProveedorYLaFacturaExcluyeLasPagadas() {
        List<String> sqls = new ArrayList<>();
        List<List<Object>> argumentos = new ArrayList<>();
        when(jdbc.queryForList(anyString(), eq(String.class), org.mockito.ArgumentMatchers.any(Object[].class)))
                .thenAnswer(inv -> {
                    sqls.add(inv.getArgument(0));
                    List<Object> args = new ArrayList<>();
                    for (int i = 2; i < inv.getArguments().length; i++) {
                        args.add(inv.getArgument(i));
                    }
                    argumentos.add(args);
                    return ((String) inv.getArgument(0)).contains("factura_proveedor") ? List.of("F-9") : List.of();
                });

        List<String> abiertos = EmpresaContexto.como(5L, () -> servicio.deProveedor(40L));

        // orden, RFQ, solicitud, cotización, adjudicación, contrato y factura
        assertEquals(7, sqls.size());
        assertTrue(sqls.get(3).contains("FROM cotizacion") && sqls.get(3).contains("'ENVIADA','EN_ANALISIS'")
                && sqls.get(3).contains("<> 'CANCELADA'"));
        assertTrue(sqls.get(4).contains("FROM adjudicacion") && sqls.get(4).contains("NOT EXISTS")
                && sqls.get(4).contains("o.empresa_id = a.empresa_id"));
        argumentos.forEach(a -> assertEquals(List.of(5L, 40L), a));
        sqls.forEach(s -> assertTrue(s.contains("empresa_id = ?"), s));
        assertTrue(sqls.get(6).contains("PAGO_FINAL") && sqls.get(6).contains("<> 'ANULADA'"));
        assertEquals(List.of("Factura F-9"), abiertos);
    }

    @Test
    void elMensajeNombraHastaCincoDocumentosYCuentaElResto() {
        assertEquals("A, B", DocumentosAbiertosService.resumir(List.of("A", "B")));
        assertEquals("A, B, C, D, E", DocumentosAbiertosService.resumir(List.of("A", "B", "C", "D", "E")));
        assertEquals("A, B, C, D, E y 2 más",
                DocumentosAbiertosService.resumir(List.of("A", "B", "C", "D", "E", "F", "G")));
    }
}
