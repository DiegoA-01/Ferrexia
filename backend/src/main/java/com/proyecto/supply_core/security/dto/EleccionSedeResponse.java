package com.proyecto.supply_core.security.dto;

import java.util.List;

/**
 * Lo que recibe un dueño con más de una sede después de acertar su clave (y su segundo factor): todavía no hay sesión;
 * con el comprobante y la sede escogida se llama a {@code /api/auth/sedes/elegir} (spec 065).
 *
 * @param comprobante JWT de 5 minutos que prueba que la cuenta ya se autenticó
 * @param sedes       sedes a las que puede entrar ahora
 */
public record EleccionSedeResponse(String comprobante, List<SedeDuenoResponse> sedes) {
}
