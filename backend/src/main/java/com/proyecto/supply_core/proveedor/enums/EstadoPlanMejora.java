package com.proyecto.supply_core.proveedor.enums;

/** Estado de un plan de mejora de un proveedor (spec 059, tabla {@code plan_mejora_proveedor}). */
public enum EstadoPlanMejora {
    /** Se abrió y aún no se comunicó al proveedor. */
    ABIERTO,
    /** Ya se comunicó al proveedor y está en seguimiento. */
    EN_CURSO,
    /** El proveedor cumplió lo acordado. */
    CUMPLIDO,
    /** El proveedor no cumplió lo acordado. */
    INCUMPLIDO;

    /**
     * Un plan está vigente mientras sigue abierto o en curso (solo puede haber uno por proveedor).
     *
     * @return {@code true} si es ABIERTO o EN_CURSO
     */
    public boolean vigente() {
        return this == ABIERTO || this == EN_CURSO;
    }
}
