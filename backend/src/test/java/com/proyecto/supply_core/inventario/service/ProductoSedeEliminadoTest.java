package com.proyecto.supply_core.inventario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.inventario.dto.ProductoSedeRequest;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.ProductoSedeRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;

/** Spec 046: los límites por sede no se editan en un producto eliminado. */
class ProductoSedeEliminadoTest {

    private final ProductoSedeRepository limites = mock(ProductoSedeRepository.class);
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final ProductoSedeService servicio = new ProductoSedeService(limites, productos,
            mock(SedeRepository.class), mock(StockProductoBodegaRepository.class), mock(AuditoriaService.class));

    @Test
    void guardarLimitesDeUnProductoEliminadoDaConflicto() {
        Producto p = new Producto();
        p.setId(5L);
        p.setCodigo("TOR");
        p.setEliminadoEn(LocalDateTime.now());
        when(productos.findById(5L)).thenReturn(Optional.of(p));

        NegocioException ex = assertThrows(NegocioException.class,
                () -> servicio.guardar(5L, 1L, new ProductoSedeRequest(BigDecimal.ONE, null)));

        assertEquals("PRODUCTO_ELIMINADO", ex.getCodigo());
        verify(limites, never()).save(any());
    }
}
