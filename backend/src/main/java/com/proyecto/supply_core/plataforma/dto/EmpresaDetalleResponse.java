package com.proyecto.supply_core.plataforma.dto;

import java.util.List;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;

/**
 * Empresa con sus módulos: cuáles trae su plan, cuáles tienen una excepción y cuáles quedan activos.
 *
 * @param empresa         empresa y suscripción
 * @param modulos         todos los módulos del catálogo, con su situación para esta empresa
 * @param administrador   quien administra la empresa (el primero de {@code administradores}); {@code null} si no tiene;
 *                        se conserva para no romper de golpe lo que ya lo lee
 * @param administradores todos los administradores de la empresa (sin el usuario interno del super administrador del
 *                        grupo)
 * @param grupo           grupo al que pertenece la empresa, con sus sedes (empresas del grupo); {@code null} si no
 *                        tiene grupo. No incluye sedes físicas: la consola no lee datos de negocio
 */
public record EmpresaDetalleResponse(EmpresaPlataformaResponse empresa, List<ModuloEmpresa> modulos,
        Administrador administrador, List<Administrador> administradores, GrupoDeEmpresa grupo) {

    /**
     * Detalle sin administrador ni grupo conocidos.
     *
     * @param empresa empresa y suscripción
     * @param modulos módulos con su situación
     */
    public EmpresaDetalleResponse(EmpresaPlataformaResponse empresa, List<ModuloEmpresa> modulos) {
        this(empresa, modulos, null, List.of(), null);
    }

    /**
     * Administrador de la empresa: solo su nombre y su correo, nunca su contraseña ni datos de negocio.
     *
     * @param nombre nombre completo
     * @param correo correo con el que entra
     */
    public record Administrador(String nombre, String correo) {
    }

    /**
     * Grupo de la empresa (spec 035) con sus sedes, que son las empresas del grupo.
     *
     * @param id         id del grupo
     * @param nombre     nombre del grupo
     * @param duenos     dueños del grupo (activos o no), para las tablas de la plataforma (spec 065)
     * @param sedes      empresas del grupo, incluida la que se consulta
     */
    public record GrupoDeEmpresa(Long id, String nombre, List<DuenoResumen> duenos, List<SedeDelGrupo> sedes) {
    }

    /**
     * Dueño de un grupo: solo lo que la consola necesita para mostrarlo y repararlo, nunca su clave ni su secreto.
     *
     * @param id     id de la cuenta de dueño
     * @param nombre nombre
     * @param correo correo con el que entra
     * @param activo si puede entrar
     */
    public record DuenoResumen(Long id, String nombre, String correo, boolean activo) {
    }

    /**
     * Empresa del grupo vista como sede.
     *
     * @param id              id de la empresa
     * @param nombreComercial nombre comercial
     * @param nit             NIT
     * @param estado          estado de su suscripción ({@code null} si no tiene)
     */
    public record SedeDelGrupo(Long id, String nombreComercial, String nit, EstadoSuscripcion estado) {
    }

    /**
     * Situación de un módulo para una empresa.
     *
     * @param codigo    código del módulo
     * @param nombre    nombre
     * @param enPlan    siempre {@code true} desde la spec 024 (sin planes, todo módulo se puede habilitar); se
     *                  conserva por compatibilidad
     * @param excepcion {@code false} si la plataforma lo apagó; {@code null} si está habilitado
     * @param activo    si la empresa lo puede usar hoy
     */
    public record ModuloEmpresa(String codigo, String nombre, boolean enPlan, Boolean excepcion, boolean activo) {
    }
}
