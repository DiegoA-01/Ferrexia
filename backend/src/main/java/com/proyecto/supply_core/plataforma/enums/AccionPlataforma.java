package com.proyecto.supply_core.plataforma.enums;

/** Acciones que quedan en la auditoría global de la plataforma ({@code auditoria_plataforma.accion}). */
public enum AccionPlataforma {
    /** Contraseña verificada y desafío de MFA entregado (EXITO o FALLO). */
    LOGIN,
    /** Código de MFA verificado: sesión de plataforma emitida (EXITO o FALLO). */
    MFA,
    /** Primer código válido: el usuario dejó configurado su MFA. */
    MFA_CONFIGURAR,
    /** Alta de una empresa con su administrador inicial. */
    EMPRESA_CREAR,
    /** Cambio de plan de una empresa. */
    EMPRESA_CAMBIAR_PLAN,
    /** Excepción de módulo para una empresa. */
    EMPRESA_MODULO,
    /** Cambio de estado de la suscripción de una empresa. */
    EMPRESA_ESTADO,
    /** Alta de un plan. */
    PLAN_CREAR,
    /** Cambio de los módulos o del nombre de un plan. */
    PLAN_EDITAR,
    /** Alta de un grupo de empresas (spec 035). */
    GRUPO_CREAR,
    /** La plataforma cambió el nombre de un grupo (spec 064); el detalle guarda el antes y el después. */
    GRUPO_RENOMBRAR,
    /** La plataforma eliminó un grupo vacío, sin dueños ni traslados (spec 064). */
    GRUPO_ELIMINAR,
    /** Una empresa entró a un grupo, cambió de grupo o salió de él. */
    GRUPO_ASIGNAR_EMPRESA,
    /** Alta del super administrador de un grupo. */
    GRUPO_SUPER_ADMIN_CREAR,
    /** Un super administrador de grupo se activó o se desactivó. */
    GRUPO_SUPER_ADMIN_ESTADO,
    /** Ingreso de un super administrador de grupo con correo y contraseña: sesión de grupo emitida (EXITO o FALLO). */
    GRUPO_LOGIN,
    /** Código de MFA de un super administrador de grupo verificado: sesión de grupo emitida (EXITO o FALLO). */
    GRUPO_MFA,
    /** La plataforma borró el segundo factor de un super administrador de grupo y cortó sus sesiones. */
    GRUPO_SUPER_ADMIN_REINICIAR_MFA,
    /** La plataforma restableció la clave de un dueño (spec 065); nunca guarda la clave. */
    GRUPO_DUENO_CLAVE,
    /** La plataforma editó los datos de una empresa (spec 060); el detalle guarda el antes y el después. */
    EMPRESA_EDITAR,
    /** La plataforma ajustó los días o el inicio de la prueba de una empresa (spec 060). */
    EMPRESA_PRUEBA,
    /** La plataforma restableció la contraseña del administrador de una empresa (spec 060); nunca guarda la clave. */
    EMPRESA_ADMIN_CLAVE,
    /** La plataforma agregó una sede (empresa del grupo) a un cliente (spec 060). */
    EMPRESA_SEDE_AGREGAR,
    /** Se registró un pago de suscripción (spec 061). */
    PAGO_REGISTRAR,
    /** Un pago de suscripción cambió de estado (en proceso o recibido, spec 061). */
    PAGO_ESTADO,
    /** Se anuló un pago de suscripción con motivo (spec 061). */
    PAGO_ANULAR,
    /** El dueño fijó el vencimiento de una suscripción a mano (spec 061). */
    SUSCRIPCION_VENCIMIENTO,
    /** El proceso diario avisó un vencimiento o su gracia (spec 061; sin usuario). */
    SUSCRIPCION_AVISO,
    /** El proceso diario suspendió una empresa por falta de pago (spec 061; sin usuario). */
    SUSCRIPCION_SUSPENDER_AUTO,
    /** Un pago recibido reactivó una suscripción suspendida por falta de pago (spec 061). */
    SUSCRIPCION_REACTIVAR_AUTO
}
