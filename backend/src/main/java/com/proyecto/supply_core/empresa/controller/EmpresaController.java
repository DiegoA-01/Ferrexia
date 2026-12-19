package com.proyecto.supply_core.empresa.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.dto.EmpresaRequest;
import com.proyecto.supply_core.empresa.dto.ModulosEmpresaResponse;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.empresa.service.LogoEmpresaService;
import com.proyecto.supply_core.plataforma.service.AccesoEmpresaService;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;

import jakarta.validation.Valid;

/** Datos de la empresa: cualquier usuario interno consulta; ADMIN_SISTEMA edita. */
@RestController
@RequestMapping("/api/empresa")
@UsuarioInterno
public class EmpresaController {

    private final EmpresaService empresaService;
    private final AccesoEmpresaService accesoEmpresa;
    private final LogoEmpresaService logoService;
    private final DuenoVinculos duenoVinculos;

    /**
     * @param empresaService lógica de la empresa
     * @param accesoEmpresa  suscripción y módulos de la empresa
     * @param logoService    logo de la empresa
     * @param duenoVinculos  si la sesión es la de un dueño: solo él ve el aviso de vencimiento (spec 065, D72)
     */
    public EmpresaController(EmpresaService empresaService, AccesoEmpresaService accesoEmpresa,
            LogoEmpresaService logoService, DuenoVinculos duenoVinculos) {
        this.duenoVinculos = duenoVinculos;
        this.logoService = logoService;
        this.empresaService = empresaService;
        this.accesoEmpresa = accesoEmpresa;
    }

    /**
     * Estado de la suscripción y módulos que la empresa puede usar hoy (los decide el dueño de la plataforma).
     *
     * @return estado, plan, módulos activos y, solo para el dueño, el vencimiento si está por vencer o en gracia
     */
    @GetMapping("/modulos")
    public ModulosEmpresaResponse modulos() {
        AccesoEmpresaService.Resumen r = accesoEmpresa.resumen(SesionActual.usuario().empresaId());
        var vencimiento = accesoEmpresa.vencimientoParaDueno(EmpresaContexto.requerida(),
                duenoVinculos.sesionEsDueno());
        return new ModulosEmpresaResponse(r.estado(), r.plan(), r.modulos().stream().sorted().toList(), vencimiento);
    }

    /**
     * Datos de la empresa.
     *
     * @return empresa
     */
    @GetMapping
    public EmpresaResponse obtener() {
        return empresaService.obtener();
    }

    /**
     * Edita los datos de la empresa (menos la razón social y el NIT, que cambia la plataforma).
     *
     * @param request datos validados
     * @return empresa actualizada
     */
    @PutMapping
    @RequierePermiso(Permisos.EMPRESA_GESTIONAR)
    public EmpresaResponse actualizar(@Valid @RequestBody EmpresaRequest request) {
        return empresaService.actualizar(request);
    }

    /**
     * Sube o reemplaza el logo (PNG o JPEG de hasta 256 KB, validado por su contenido). Responde 204 sin
     * cuerpo; 400 {@code LOGO_VACIO}, {@code LOGO_MUY_GRANDE} o {@code LOGO_FORMATO}.
     *
     * @param archivo imagen (parte {@code archivo})
     */
    @PostMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequierePermiso(Permisos.EMPRESA_GESTIONAR)
    public void subirLogo(@RequestPart("archivo") MultipartFile archivo) {
        logoService.subir(archivo);
    }

    /** Quita el logo (idempotente). */
    @DeleteMapping("/logo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequierePermiso(Permisos.EMPRESA_GESTIONAR)
    public void quitarLogo() {
        logoService.quitar();
    }

    /**
     * Devuelve los bytes del logo con su tipo; nunca se sirve como HTML y no se guarda en cachés compartidas.
     *
     * @return imagen
     * @throws NoEncontradoException si la empresa no tiene logo
     */
    @GetMapping("/logo")
    @RequierePermiso(Permisos.EMPRESA_GESTIONAR)
    public ResponseEntity<byte[]> logo() {
        LogoEmpresaService.Logo l = logoService.logo()
                .orElseThrow(() -> new NoEncontradoException("La empresa no tiene logo"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(l.mime()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(l.bytes());
    }
}
