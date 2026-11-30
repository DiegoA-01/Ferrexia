package com.proyecto.supply_core.pedido.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.pedido.entity.PedidoInterno;
import com.proyecto.supply_core.pedido.entity.PedidoInternoLinea;

/** Resumen de lo que pide un pedido interno con varias líneas (spec 039). */
class PedidoInternoServiceTest {

    /**
     * @param codigo   código del producto
     * @param nombre   nombre del producto
     * @param cantidad cantidad pedida
     * @return línea con producto del catálogo
     */
    private static PedidoInternoLinea conProducto(String codigo, String nombre, String cantidad) {
        UnidadMedida und = new UnidadMedida();
        und.setCodigo("UND");
        Producto pr = new Producto();
        pr.setCodigo(codigo);
        pr.setNombre(nombre);
        pr.setUnidadMedida(und);
        PedidoInternoLinea l = new PedidoInternoLinea();
        l.setProducto(pr);
        l.setCantidad(new BigDecimal(cantidad));
        return l;
    }

    /**
     * @param texto descripción libre
     * @return línea solo con descripción
     */
    private static PedidoInternoLinea conDescripcion(String texto) {
        PedidoInternoLinea l = new PedidoInternoLinea();
        l.setDescripcion(texto);
        return l;
    }

    @Test
    void queResumeUnaLineaLaPrimeraYCuantasMas() {
        PedidoInterno p = new PedidoInterno();
        p.getLineas().add(conProducto("BRK-20", "Breaker 20 A", "50.0000"));
        assertEquals("50 UND de BRK-20 - Breaker 20 A", PedidoInternoService.que(p));

        p.getLineas().add(conDescripcion("Guantes de carnaza"));
        p.getLineas().add(conProducto("CAB-1", "Cable", "2"));
        assertEquals("50 UND de BRK-20 - Breaker 20 A y 2 más", PedidoInternoService.que(p));
    }

    @Test
    void queDeUnaDescripcionLibreSinCantidad() {
        PedidoInterno p = new PedidoInterno();
        p.getLineas().add(conDescripcion("Guantes de carnaza"));
        assertEquals("Guantes de carnaza", PedidoInternoService.que(p));
    }
}
