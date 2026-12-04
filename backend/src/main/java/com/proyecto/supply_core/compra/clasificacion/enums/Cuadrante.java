package com.proyecto.supply_core.compra.clasificacion.enums;

/**
 * Cuadrante de la matriz de Kraljic (ENUM de {@code clasificacion_producto.cuadrante_*}, spec 058): impacto en el
 * gasto contra riesgo de suministro. Cada cuadrante trae el texto que muestra la pantalla.
 */
public enum Cuadrante {
    /** Impacto alto y riesgo alto. */
    ESTRATEGICO("Estratégico", "Asegurar el suministro y construir una relación de largo plazo con el proveedor",
            "Alianza con pocos proveedores: contratos de largo plazo, precios pactados y desarrollo conjunto",
            "Pactar contrato con precio y tener un segundo proveedor calificado"),
    /** Impacto alto y riesgo bajo. */
    APALANCADO("Apalancado", "Bajar el costo aprovechando el volumen de compra",
            "Competir entre varios proveedores: cotizar y negociar el precio",
            "Pedir cotización a varios proveedores y negociar descuento por volumen"),
    /** Impacto bajo y riesgo alto. */
    CUELLO_BOTELLA("Cuello de botella", "Garantizar que no falte, aunque cueste algo más",
            "Asegurar el abastecimiento: stock de seguridad y proveedores alternos",
            "Subir el stock de seguridad y buscar un segundo proveedor"),
    /** Impacto bajo y riesgo bajo. */
    RUTINARIO("Rutinario", "Gastar poco esfuerzo en lo que cuesta poco y se consigue fácil",
            "Simplificar: compras estándar, pocos pedidos grandes y reorden automática",
            "Dejarlo en reorden automática y agrupar los pedidos");

    private final String nombre;
    private final String objetivo;
    private final String estrategia;
    private final String accion;

    /**
     * @param nombre     nombre para la pantalla
     * @param objetivo   qué se busca con estos productos
     * @param estrategia cómo se compran
     * @param accion     qué hacer primero
     */
    Cuadrante(String nombre, String objetivo, String estrategia, String accion) {
        this.nombre = nombre;
        this.objetivo = objetivo;
        this.estrategia = estrategia;
        this.accion = accion;
    }

    /** @return nombre para la pantalla */
    public String nombre() {
        return nombre;
    }

    /** @return qué se busca con estos productos */
    public String objetivo() {
        return objetivo;
    }

    /** @return cómo se compran */
    public String estrategia() {
        return estrategia;
    }

    /** @return qué hacer primero */
    public String accion() {
        return accion;
    }

    /** @return {@code true} si el producto es crítico para la operación (estratégico o cuello de botella) */
    public boolean critico() {
        return this == ESTRATEGICO || this == CUELLO_BOTELLA;
    }
}
