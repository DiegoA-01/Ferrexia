package com.proyecto.supply_core.empresa.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.empresa.dto.SedeRequest;
import com.proyecto.supply_core.empresa.dto.SedeResponse;
import com.proyecto.supply_core.empresa.service.SedeService;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/**
 * Sede física de la empresa: cualquier usuario interno la consulta y quien tenga {@code SEDE_GESTIONAR} edita su nombre,
 * dirección y enlace de mapa. Las sedes se contratan aparte: cada una es una empresa del grupo que abre la plataforma
 * (spec 060, D54), así que aquí no se crean ni se activan o desactivan.
 */
@RestController
@RequestMapping("/api/sedes")
@UsuarioInterno
public class SedeController {

    private final SedeService sedeService;

    /**
     * @param sedeService lógica de sedes
     */
    public SedeController(SedeService sedeService) {
        this.sedeService = sedeService;
    }

    /**
     * Lista las sedes ({@code ?activo=true} para los selectores del frontend).
     *
     * @param activo filtro opcional por estado
     * @return sedes por nombre
     */
    @GetMapping
    public List<SedeResponse> listar(@RequestParam(required = false) Boolean activo) {
        return sedeService.listar(activo);
    }

    /**
     * Detalle de una sede.
     *
     * @param id id positivo
     * @return sede
     */
    @GetMapping("/{id}")
    public SedeResponse obtener(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return sedeService.obtener(id);
    }

    /**
     * Edita una sede.
     *
     * @param id      id positivo
     * @param request datos validados
     * @return sede actualizada
     */
    @PutMapping("/{id}")
    @RequierePermiso(Permisos.SEDE_GESTIONAR)
    public SedeResponse actualizar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody SedeRequest request) {
        return sedeService.actualizar(id, request);
    }

}
