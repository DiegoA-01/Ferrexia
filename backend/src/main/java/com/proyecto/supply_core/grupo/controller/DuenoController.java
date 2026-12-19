package com.proyecto.supply_core.grupo.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.grupo.dto.GrupoDtos.TableroGrupoResponse;
import com.proyecto.supply_core.grupo.service.GrupoTableroService;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.context.Permisos;

/**
 * Lo que solo ve el dueño del negocio (spec 065): el tablero de sus sedes. Es una API de empresa (la sesión es la de una
 * sede): lleva {@code @RequierePermiso(TABLERO_VER)} y, además, el servicio responde 404 si el usuario de la sesión no es
 * un dueño vigente (un administrador sin vínculo tiene los mismos permisos pero no ve las demás sedes).
 */
@RestController
@RequestMapping("/api/dueno")
public class DuenoController {

    private final GrupoTableroService tableroService;

    /**
     * @param tableroService tablero de las sedes del dueño
     */
    public DuenoController(GrupoTableroService tableroService) {
        this.tableroService = tableroService;
    }

    /**
     * Tablero de las sedes del dueño: ventas netas, compras e inventario valorizado por sede y en total.
     *
     * @param desde primer día (vacío = primer día del mes en curso)
     * @param hasta último día (vacío = hoy)
     * @return cifras por sede y total
     */
    @GetMapping("/tablero")
    @RequierePermiso(Permisos.TABLERO_VER)
    public TableroGrupoResponse tablero(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return tableroService.tablero(desde, hasta);
    }
}
