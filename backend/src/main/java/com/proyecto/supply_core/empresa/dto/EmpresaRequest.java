package com.proyecto.supply_core.empresa.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Edición de los datos de la empresa.
 *
 * <p>La razón social y el NIT no se editan aquí: los cambia la consola de la plataforma (spec 062, D58). Si un
 * cliente viejo los manda, Jackson los ignora.
 *
 * @param nombreComercial    nombre comercial o marca
 * @param telefonoPrincipal  teléfono principal (opcional; vacío lo borra)
 * @param telefonoSecundario teléfono secundario (opcional; vacío lo borra)
 * @param horarioAtencion    horario de atención (opcional)
 * @param pieFactura         pie del tiquete, hasta 6 líneas (opcional)
 * @param direccionPrincipal dirección principal
 * @param monedaBase         código ISO 4217 de 3 letras (p. ej. COP)
 * @param topeAnticipoPct    tope de los anticipos como % del total de la orden (opcional; si no viene no cambia)
 * @param toleranciaFacturaPct   diferencia aceptada entre factura y recepción, en % (opcional)
 * @param toleranciaFacturaMonto diferencia aceptada entre factura y recepción, en monto fijo (opcional)
 * @param slaAprobacionHoras horas para decidir una solicitud pendiente antes de escalarla, de 0 (sin SLA) a 720 (opcional)
 * @param plazoEntregaDiasDefecto días hábiles que suele tardar un pedido, de 0 a 120 (opcional)
 * @param diasSeguridadDefecto    días hábiles de colchón, de 0 a 60 (opcional)
 * @param diasCoberturaDefecto    días de calendario que debe cubrir un pedido al llegar, de 1 a 365 (opcional)
 * @param preciosDelegadosCompras el jefe de compras también puede fijar precios de venta (opcional)
 * @param metaVentasDia meta de ventas netas por día (opcional; si no viene no cambia, 0 la quita)
 */
public record EmpresaRequest(
        @NotBlank(message = "es obligatorio")
        @Size(max = 150, message = "máximo 150 caracteres")
        String nombreComercial,

        @Pattern(regexp = "^$|^[0-9+()\\- ]{7,20}$", message = "solo números, +, paréntesis, guion y espacios (7 a 20)")
        String telefonoPrincipal,
        @Pattern(regexp = "^$|^[0-9+()\\- ]{7,20}$", message = "solo números, +, paréntesis, guion y espacios (7 a 20)")
        String telefonoSecundario,
        @Size(max = 250, message = "máximo 250 caracteres")
        String horarioAtencion,
        @Size(max = 500, message = "máximo 500 caracteres")
        String pieFactura,

        @Size(max = 250, message = "máximo 250 caracteres")
        String direccionPrincipal,

        @NotBlank(message = "es obligatoria")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "debe ser un código de 3 letras (ej. COP)")
        String monedaBase,
        @DecimalMin(value = "0", message = "no puede ser negativo")
        @DecimalMax(value = "100", message = "no puede superar 100")
        @Digits(integer = 3, fraction = 2, message = "máximo 2 decimales")
        BigDecimal topeAnticipoPct,
        @DecimalMin(value = "0", message = "no puede ser negativa")
        @DecimalMax(value = "100", message = "no puede superar 100")
        @Digits(integer = 3, fraction = 2, message = "máximo 2 decimales")
        BigDecimal toleranciaFacturaPct,
        @DecimalMin(value = "0", message = "no puede ser negativa")
        @Digits(integer = 16, fraction = 2, message = "máximo 16 enteros y 2 decimales")
        BigDecimal toleranciaFacturaMonto,
        @Min(value = 0, message = "no puede ser negativo")
        @Max(value = 720, message = "no puede superar 720 horas (30 días)")
        Integer slaAprobacionHoras,
        @Min(value = 0, message = "no puede ser negativo")
        @Max(value = 120, message = "no puede superar 120 días hábiles")
        Integer plazoEntregaDiasDefecto,
        @Min(value = 0, message = "no puede ser negativo")
        @Max(value = 60, message = "no puede superar 60 días hábiles")
        Integer diasSeguridadDefecto,
        @Min(value = 1, message = "debe ser al menos 1 día")
        @Max(value = 365, message = "no puede superar 365 días")
        Integer diasCoberturaDefecto,
        Boolean preciosDelegadosCompras,
        @DecimalMin(value = "0", message = "no puede ser negativa")
        @Digits(integer = 16, fraction = 2, message = "máximo 16 enteros y 2 decimales")
        BigDecimal metaVentasDia) {
}
