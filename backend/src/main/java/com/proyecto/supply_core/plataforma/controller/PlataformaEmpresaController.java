package com.proyecto.supply_core.plataforma.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.dto.EmpresaDetalleResponse;
import com.proyecto.supply_core.plataforma.dto.EmpresaPlataformaResponse;
import com.proyecto.supply_core.plataforma.dto.PagoDtos;
import com.proyecto.supply_core.plataforma.service.EmpresaPlataformaService;
import com.proyecto.supply_core.plataforma.service.PagoSuscripcionService;
import com.proyecto.supply_core.plataforma.service.SuscripcionPlataformaService;
import com.proyecto.supply_core.plataforma.service.SedeClientePlataformaService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Consola de la plataforma: empresas clientes, su plan, sus módulos y el estado de su suscripción. Solo con el token
 * de la plataforma (el filtro rechaza cualquier otro). No expone datos de negocio de ninguna empresa.
 */
@RestController
@RequestMapping("/api/plataforma/empresas")
public class PlataformaEmpresaController {

    private final EmpresaPlataformaService empresaService;
    private final SedeClientePlataformaService sedeClienteService;
    private final SuscripcionPlataformaService suscripcionService;
    private final PagoSuscripcionService pagoService;

    /**
     * @param empresaService     lógica de empresas de la plataforma
     * @param sedeClienteService agregar sedes a un cliente (spec 060)
     * @param suscripcionService vencimiento y situación de la suscripción (spec 061)
     * @param pagoService        historial de pagos de la empresa (spec 061)
     */
    public PlataformaEmpresaController(EmpresaPlataformaService empresaService,
            SedeClientePlataformaService sedeClienteService, SuscripcionPlataformaService suscripcionService,
            PagoSuscripcionService pagoService) {
        this.suscripcionService = suscripcionService;
        this.pagoService = pagoService;
        this.empresaService = empresaService;
        this.sedeClienteService = sedeClienteService;
    }

    /**
     * Lista las empresas con su plan y estado.
     *
     * @return empresas, la más nueva primero
     */
    @GetMapping
    public List<EmpresaPlataformaResponse> listar() {
        return empresaService.listar();
    }

    /**
     * Detalle de una empresa con la situación de cada módulo.
     *
     * @param id id positivo
     * @return empresa y módulos
     */
    @GetMapping("/{id}")
    public EmpresaDetalleResponse obtener(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return empresaService.obtener(id);
    }

    /**
     * Da de alta una empresa con su administrador inicial.
     *
     * @param request datos del alta
     * @return empresa creada (HTTP 201)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpresaDetalleResponse crear(@Valid @RequestBody EmpresaCrearRequest request) {
        return empresaService.crear(request);
    }


    /**
     * Edita los datos de una empresa (spec 060). Errores: 409 {@code NIT_DUPLICADO} (el NIT solo se repite dentro de un
     * grupo) y {@code SUBDOMINIO_DUPLICADO}; 400 {@code SUBDOMINIO_RESERVADO}; 404 si no existe.
     *
     * @param id      id positivo
     * @param request datos nuevos
     * @return empresa con sus módulos
     */
    @PutMapping("/{id}")
    public EmpresaDetalleResponse editar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.EditarEmpresa request) {
        return empresaService.editar(id, request);
    }

    /**
     * Ajusta los días o el inicio de la prueba (spec 060). Errores: 409 {@code NO_ESTA_EN_PRUEBA} fuera de prueba;
     * 400 {@code INICIO_FUERA_DE_RANGO}; 404 si no existe.
     *
     * @param id      id positivo
     * @param request inicio y días de prueba
     * @return empresa con sus módulos
     */
    @PutMapping("/{id}/prueba")
    public EmpresaDetalleResponse ajustarPrueba(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.AjustarPrueba request) {
        return empresaService.ajustarPrueba(id, request);
    }

    /**
     * Restablece la contraseña de un administrador de la empresa y, si se pide, reinicia su segundo factor (spec 060).
     * Errores: 400 {@code CONFIRMACION_NO_COINCIDE} o clave no fuerte; 404 si la empresa no existe o el correo no es de
     * un administrador de ella; 409 {@code USUARIO_DE_GRUPO} para el usuario interno del super administrador.
     *
     * @param id      id positivo
     * @param request correo del administrador, clave nueva dos veces y si se reinicia el MFA
     */
    @PostMapping("/{id}/administrador/clave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecerAdmin(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.RestablecerAdmin request) {
        empresaService.restablecerAdmin(id, request);
    }

    /**
     * Agrega una sede a un cliente (spec 060, D54 = c): crea una empresa nueva dentro del grupo del cliente (creándolo
     * si hace falta, con su super administrador). Todo se valida antes de crear nada. Errores: 400
     * {@code FALTA_SUPER_ADMIN} o {@code CONFIRMACION_NO_COINCIDE}; 404 si la empresa de origen no existe; 409
     * {@code NIT_DUPLICADO} (un NIT de una empresa fuera del grupo), {@code GRUPO_DUPLICADO},
     * {@code GRUPO_CON_SUPER_ADMIN}, {@code GRUPO_INACTIVO}, {@code CORREO_DUPLICADO}, {@code CORREO_EN_USO_EMPRESA} y
     * {@code SUBDOMINIO_DUPLICADO}. Si algo falla después del alta, la sede queda creada y se repara en Grupos.
     *
     * @param id      empresa del cliente a la que se le agrega la sede (id positivo)
     * @param request datos de la sede, grupo y super administrador
     * @return la sede creada y lo que se creó con ella (HTTP 201)
     */
    @PostMapping("/{id}/sedes")
    @ResponseStatus(HttpStatus.CREATED)
    public EmpresaCambiosRequests.SedeAgregadaResponse agregarSede(
            @PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.AgregarSede request) {
        return sedeClienteService.agregar(id, request);
    }

    /**
     * Cambia el plan de una empresa.
     *
     * @param id      id positivo
     * @param request plan nuevo
     * @return empresa con sus módulos
     */
    @PutMapping("/{id}/plan")
    public EmpresaDetalleResponse cambiarPlan(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.CambiarPlan request) {
        return empresaService.cambiarPlan(id, request.planCodigo());
    }

    /**
     * Da, quita o restablece un módulo de la empresa aparte de su plan.
     *
     * @param id     id positivo
     * @param modulo código del módulo
     * @param request {@code habilitado}: true lo da, false lo quita, null borra la excepción
     * @return empresa con sus módulos
     */
    @PutMapping("/{id}/modulos/{modulo}")
    public EmpresaDetalleResponse excepcionDeModulo(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PathVariable @NotBlank(message = "es obligatorio") @Size(max = 40, message = "máximo 40 caracteres")
            String modulo, @Valid @RequestBody EmpresaCambiosRequests.ModuloExcepcion request) {
        return empresaService.excepcionDeModulo(id, modulo, request.habilitado());
    }

    /**
     * Cambia el estado de la suscripción: suspender, reactivar, marcar morosa o cancelar.
     *
     * @param id      id positivo
     * @param request estado nuevo y motivo
     * @return empresa con sus módulos
     */
    @PatchMapping("/{id}/estado")
    public EmpresaDetalleResponse cambiarEstado(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody EmpresaCambiosRequests.CambiarEstado request) {
        return empresaService.cambiarEstado(id, request.estado(), request.motivo());
    }

    /**
     * Suscripción de la empresa con su vencimiento, su situación (por vencer, en gracia...) y los días que faltan
     * (spec 061). Errores: 404 si no existe.
     *
     * @param id id positivo
     * @return suscripción con su situación
     */
    @GetMapping("/{id}/suscripcion")
    public PagoDtos.SuscripcionResponse suscripcion(
            @PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return suscripcionService.obtener(id);
    }

    /**
     * Historial completo de pagos de la empresa, el más reciente primero (spec 061). Errores: 404 si no existe.
     *
     * @param id id positivo
     * @return pagos de la empresa
     */
    @GetMapping("/{id}/pagos")
    public List<PagoDtos.PagoResponse> pagos(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return pagoService.historialDe(id);
    }

    /**
     * Fija el vencimiento a mano, con motivo (spec 061). No cambia el estado. Errores: 400 si falta el motivo o la
     * fecha es pasada; 404 si no existe; 409 {@code SUSCRIPCION_CANCELADA}.
     *
     * @param id      id positivo
     * @param request nuevo vencimiento y motivo
     * @return suscripción actualizada
     */
    @PutMapping("/{id}/vencimiento")
    public PagoDtos.SuscripcionResponse fijarVencimiento(
            @PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody PagoDtos.FijarVencimiento request) {
        return suscripcionService.fijarVencimiento(id, request);
    }
}
