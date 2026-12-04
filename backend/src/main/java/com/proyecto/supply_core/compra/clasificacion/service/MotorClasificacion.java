package com.proyecto.supply_core.compra.clasificacion.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;

/**
 * Motor de la clasificación de productos (spec 058): Kraljic (impacto en el gasto contra riesgo de suministro) y
 * ABC-XYZ (valor y variabilidad de las salidas). Java puro, sin Spring ni base de datos, como {@code MotorComparacion}:
 * recibe los datos ya leídos y devuelve los resultados; toda regla vive aquí y se prueba con números a mano.
 */
public final class MotorClasificacion {

    /** Semanas de la ventana (52 semanas exactas = 364 días). */
    public static final int SEMANAS = 52;
    /** Compras (órdenes distintas) mínimas para clasificar; con menos el resultado es provisional. */
    public static final int COMPRAS_MINIMAS = 3;
    /** ABC: la clase A llega hasta este porcentaje acumulado del valor de las salidas. */
    public static final BigDecimal CORTE_A = new BigDecimal("80");
    /** ABC: la clase B llega hasta este porcentaje acumulado del valor de las salidas. */
    public static final BigDecimal CORTE_B = new BigDecimal("95");
    /** Puntos de cumplimiento cuando el producto no tiene evaluaciones (decisión D49: la mitad del factor). */
    public static final BigDecimal PUNTOS_CUMPLIMIENTO_SIN_DATOS = new BigDecimal("10.00");

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal PUNTOS_MAXIMOS_CUMPLIMIENTO = new BigDecimal("20");

    /** Clase de utilidades: no se instancia. */
    private MotorClasificacion() {
    }

    /**
     * Umbrales de la empresa (decisión D40).
     *
     * @param impacto          porcentaje acumulado de gasto hasta donde el impacto es alto
     * @param riesgo           puntaje de riesgo desde donde es alto
     * @param xyzX             coeficiente de variación bajo el cual la demanda es X
     * @param xyzZ             coeficiente de variación sobre el cual la demanda es Z
     * @param minEstrategico   proveedores mínimos para un producto estratégico
     * @param minApalancado    proveedores mínimos para un producto apalancado
     * @param minCuelloBotella proveedores mínimos para un producto cuello de botella
     * @param minRutinario     proveedores mínimos para un producto rutinario
     */
    public record Umbrales(BigDecimal impacto, BigDecimal riesgo, BigDecimal xyzX, BigDecimal xyzZ,
            int minEstrategico, int minApalancado, int minCuelloBotella, int minRutinario) {

        /** @return los umbrales por defecto: 80 %, 50, X menor que 0,5, Z mayor que 1 y mínimos 2/3/2/1 */
        public static Umbrales porDefecto() {
            return new Umbrales(new BigDecimal("80.00"), new BigDecimal("50.00"), new BigDecimal("0.50"),
                    new BigDecimal("1.00"), 2, 3, 2, 1);
        }

        /**
         * @param cuadrante cuadrante efectivo
         * @return proveedores mínimos que pide la empresa para ese cuadrante
         */
        public int minimoDe(Cuadrante cuadrante) {
            return switch (cuadrante) {
                case ESTRATEGICO -> minEstrategico;
                case APALANCADO -> minApalancado;
                case CUELLO_BOTELLA -> minCuelloBotella;
                case RUTINARIO -> minRutinario;
            };
        }
    }

    /**
     * Datos de una unidad Kraljic (producto simple o agrupador).
     *
     * @param productoId   producto
     * @param tipo         SIMPLE o AGRUPADOR
     * @param gasto        gasto de los últimos 12 meses
     * @param compras      órdenes distintas con la unidad en la ventana
     * @param proveedores  proveedores activos de su categoría
     * @param plazoDias    plazo de entrega en días hábiles
     * @param cumplimiento promedio de puntualidad y cumplimiento de cantidad (0 a 100), {@code null} sin evaluaciones
     * @param sinSustituto el producto no tiene sustituto o es importado
     */
    public record DatosUnidad(Long productoId, TipoUnidad tipo, BigDecimal gasto, int compras, int proveedores,
            int plazoDias, BigDecimal cumplimiento, boolean sinSustituto) {
    }

    /**
     * Salidas de una unidad ABC-XYZ (producto simple o variante).
     *
     * @param productoId producto
     * @param tipo       SIMPLE o VARIANTE
     * @param valor      valor de las salidas netas de la ventana
     * @param semanas    cantidad neta de salida de cada una de las 52 semanas (con las que valen cero)
     */
    public record DatosSalidas(Long productoId, TipoUnidad tipo, BigDecimal valor, List<BigDecimal> semanas) {
    }

    /**
     * Elemento de un ranking por valor.
     *
     * @param id    identificador
     * @param valor valor (gasto o valor de salidas), nunca negativo
     */
    public record Item(Long id, BigDecimal valor) {
    }

    /**
     * Resultado Kraljic de una unidad.
     *
     * @param productoId    producto
     * @param tipo          SIMPLE o AGRUPADOR
     * @param cuadrante     cuadrante calculado
     * @param provisional   con menos de 3 compras: se guarda rutinario hasta tener historia
     * @param gasto         gasto de la ventana (escala 2)
     * @param participacion porcentaje del gasto total (escala 4)
     * @param compras       órdenes distintas
     * @param proveedores   proveedores activos
     * @param plazoDias     plazo usado
     * @param cumplimiento  cumplimiento 0 a 100 o {@code null}
     * @param puntaje       puntaje de riesgo 0 a 100 (escala 2)
     */
    public record ResultadoKraljic(Long productoId, TipoUnidad tipo, Cuadrante cuadrante, boolean provisional,
            BigDecimal gasto, BigDecimal participacion, int compras, int proveedores, int plazoDias,
            BigDecimal cumplimiento, BigDecimal puntaje) {
    }

    /**
     * Resultado ABC-XYZ de una unidad.
     *
     * @param productoId  producto
     * @param tipo        SIMPLE o VARIANTE
     * @param claseAbc    A, B o C
     * @param claseXyz    X, Y o Z; {@code null} si no tuvo salidas
     * @param valor       valor de las salidas (escala 2)
     * @param coeficiente coeficiente de variación (escala 4) o {@code null} sin salidas
     */
    public record ResultadoAbcXyz(Long productoId, TipoUnidad tipo, char claseAbc, Character claseXyz,
            BigDecimal valor, BigDecimal coeficiente) {
    }

    // ------------------------------------------------------------------------------------------------ Kraljic

    /**
     * Clasifica las unidades Kraljic con las reglas de la spec 058.
     *
     * @param unidades datos de cada unidad
     * @param umbrales umbrales de la empresa
     * @return un resultado por unidad, de mayor a menor gasto (empate: id menor primero)
     */
    public static List<ResultadoKraljic> kraljic(List<DatosUnidad> unidades, Umbrales umbrales) {
        List<DatosUnidad> ordenadas = new ArrayList<>(unidades);
        ordenadas.sort(Comparator.comparing(DatosUnidad::gasto).reversed().thenComparing(DatosUnidad::productoId));
        List<Item> items = ordenadas.stream().map(u -> new Item(u.productoId(), u.gasto())).toList();
        Map<Long, BigDecimal> participaciones = participaciones(items);
        Set<Long> impactoAlto = marcarAcumulado(items, umbrales.impacto());
        List<ResultadoKraljic> resultado = new ArrayList<>();
        for (DatosUnidad u : ordenadas) {
            BigDecimal puntaje = riesgo(u.proveedores(), u.plazoDias(), u.cumplimiento(), u.sinSustituto());
            boolean riesgoAlto = puntaje.compareTo(umbrales.riesgo()) >= 0;
            boolean provisional = u.compras() < COMPRAS_MINIMAS;
            Cuadrante cuadrante = cuadrante(impactoAlto.contains(u.productoId()), riesgoAlto, provisional);
            resultado.add(new ResultadoKraljic(u.productoId(), u.tipo(), cuadrante, provisional,
                    u.gasto().setScale(2, RoundingMode.HALF_UP), participaciones.get(u.productoId()), u.compras(),
                    u.proveedores(), u.plazoDias(), u.cumplimiento(), puntaje));
        }
        return resultado;
    }

    /**
     * Cuadrante según impacto y riesgo; un resultado provisional siempre es rutinario.
     *
     * @param impactoAlto el gasto de la unidad está entre los que suman el umbral de impacto
     * @param riesgoAlto  el puntaje de riesgo llegó al umbral
     * @param provisional faltan compras para clasificar
     * @return cuadrante calculado
     */
    public static Cuadrante cuadrante(boolean impactoAlto, boolean riesgoAlto, boolean provisional) {
        if (provisional) {
            return Cuadrante.RUTINARIO;
        }
        if (impactoAlto) {
            return riesgoAlto ? Cuadrante.ESTRATEGICO : Cuadrante.APALANCADO;
        }
        return riesgoAlto ? Cuadrante.CUELLO_BOTELLA : Cuadrante.RUTINARIO;
    }

    /**
     * Puntaje de riesgo de suministro: suma de los cuatro factores (0 a 100).
     *
     * @param proveedores  proveedores activos de la categoría
     * @param plazoDias    plazo de entrega en días hábiles
     * @param cumplimiento cumplimiento 0 a 100 o {@code null} sin evaluaciones
     * @param sinSustituto el producto no tiene sustituto
     * @return puntaje con escala 2
     */
    public static BigDecimal riesgo(int proveedores, int plazoDias, BigDecimal cumplimiento, boolean sinSustituto) {
        return BigDecimal.valueOf(puntosProveedores(proveedores) + puntosPlazo(plazoDias))
                .add(puntosCumplimiento(cumplimiento)).add(BigDecimal.valueOf(sinSustituto ? 10 : 0))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * @param proveedores proveedores activos
     * @return 40 con cero o uno, 24 con dos, 8 con tres o más
     */
    public static int puntosProveedores(int proveedores) {
        if (proveedores <= 1) {
            return 40;
        }
        return proveedores == 2 ? 24 : 8;
    }

    /**
     * @param plazoDias plazo de entrega en días hábiles
     * @return 30 sobre 15 días, 18 de 6 a 15, 6 hasta 5
     */
    public static int puntosPlazo(int plazoDias) {
        if (plazoDias > 15) {
            return 30;
        }
        return plazoDias >= 6 ? 18 : 6;
    }

    /**
     * @param cumplimiento cumplimiento 0 a 100 o {@code null} sin evaluaciones
     * @return {@code 20 × (100 − cumplimiento) / 100} con escala 2; sin evaluaciones, 10 (decisión D49)
     */
    public static BigDecimal puntosCumplimiento(BigDecimal cumplimiento) {
        if (cumplimiento == null) {
            return PUNTOS_CUMPLIMIENTO_SIN_DATOS;
        }
        return PUNTOS_MAXIMOS_CUMPLIMIENTO.multiply(CIEN.subtract(cumplimiento)).divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------------------------------------ ABC-XYZ

    /**
     * Clasifica por valor (ABC) y por variabilidad (XYZ) las salidas de cada unidad.
     *
     * @param salidas  salidas de cada unidad
     * @param umbrales umbrales de la empresa
     * @return un resultado por unidad, de mayor a menor valor (empate: id menor primero)
     */
    public static List<ResultadoAbcXyz> abcXyz(List<DatosSalidas> salidas, Umbrales umbrales) {
        List<DatosSalidas> ordenadas = new ArrayList<>(salidas);
        ordenadas.sort(Comparator.comparing(DatosSalidas::valor).reversed().thenComparing(DatosSalidas::productoId));
        List<Item> items = ordenadas.stream().map(s -> new Item(s.productoId(), s.valor())).toList();
        Set<Long> a = marcarAcumulado(items, CORTE_A);
        Set<Long> ab = marcarAcumulado(items, CORTE_B);
        List<ResultadoAbcXyz> resultado = new ArrayList<>();
        for (DatosSalidas s : ordenadas) {
            char abc = a.contains(s.productoId()) ? 'A' : ab.contains(s.productoId()) ? 'B' : 'C';
            BigDecimal cv = coeficiente(s.semanas());
            resultado.add(new ResultadoAbcXyz(s.productoId(), s.tipo(), abc,
                    claseXyz(cv, umbrales.xyzX(), umbrales.xyzZ()), s.valor().setScale(2, RoundingMode.HALF_UP), cv));
        }
        return resultado;
    }

    /**
     * Coeficiente de variación de las cantidades semanales: desviación estándar poblacional entre la media, contando
     * las semanas en cero (las cantidades negativas cuentan como cero).
     *
     * @param semanas cantidad de cada semana
     * @return coeficiente con escala 4, o {@code null} si no hubo consumo (media cero)
     */
    public static BigDecimal coeficiente(List<BigDecimal> semanas) {
        if (semanas == null || semanas.isEmpty()) {
            return null;
        }
        List<BigDecimal> datos = semanas.stream().map(x -> x.signum() < 0 ? BigDecimal.ZERO : x).toList();
        BigDecimal n = BigDecimal.valueOf(datos.size());
        BigDecimal media = datos.stream().reduce(BigDecimal.ZERO, BigDecimal::add).divide(n, MathContext.DECIMAL128);
        if (media.signum() == 0) {
            return null;
        }
        BigDecimal varianza = datos.stream().map(x -> x.subtract(media).pow(2)).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(n, MathContext.DECIMAL128);
        return varianza.sqrt(MathContext.DECIMAL128).divide(media, 4, RoundingMode.HALF_UP);
    }

    /**
     * @param coeficiente coeficiente de variación o {@code null}
     * @param xyzX        bajo este valor la demanda es X
     * @param xyzZ        sobre este valor la demanda es Z
     * @return 'X', 'Y' (incluidos los dos bordes) o 'Z'; {@code null} sin consumo
     */
    public static Character claseXyz(BigDecimal coeficiente, BigDecimal xyzX, BigDecimal xyzZ) {
        if (coeficiente == null) {
            return null;
        }
        if (coeficiente.compareTo(xyzX) < 0) {
            return 'X';
        }
        return coeficiente.compareTo(xyzZ) > 0 ? 'Z' : 'Y';
    }

    // ------------------------------------------------------------------------------------------------ ranking

    /**
     * Porcentaje del total que representa cada elemento.
     *
     * @param items elementos con su valor
     * @return porcentaje por id con escala 4; todo cero si el total es cero
     */
    public static Map<Long, BigDecimal> participaciones(List<Item> items) {
        BigDecimal total = items.stream().map(Item::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        Function<Item, BigDecimal> pct = i -> total.signum() == 0 ? BigDecimal.ZERO.setScale(4)
                : i.valor().multiply(CIEN).divide(total, 4, RoundingMode.HALF_UP);
        return items.stream().collect(Collectors.toMap(Item::id, pct));
    }

    /**
     * Marca los elementos cuyo acumulado <b>antes de ellos</b> es menor que el umbral: el que cruza el umbral también
     * queda marcado. Ordena por valor descendente y, a igualdad, por id ascendente. Un valor cero nunca se marca.
     * Sirve al impacto de Kraljic y a la clase ABC.
     *
     * @param items  elementos con su valor (en cualquier orden)
     * @param umbral porcentaje acumulado (0 a 100)
     * @return ids marcados
     */
    public static Set<Long> marcarAcumulado(List<Item> items, BigDecimal umbral) {
        List<Item> ordenados = new ArrayList<>(items);
        ordenados.sort(Comparator.comparing(Item::valor).reversed().thenComparing(Item::id));
        BigDecimal total = ordenados.stream().map(Item::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        Set<Long> marcados = new HashSet<>();
        BigDecimal previo = BigDecimal.ZERO;
        for (Item i : ordenados) {
            // previo / total < umbral / 100, sin dividir: así el borde es exacto
            if (i.valor().signum() > 0 && previo.multiply(CIEN).compareTo(umbral.multiply(total)) < 0) {
                marcados.add(i.id());
            }
            previo = previo.add(i.valor());
        }
        return marcados;
    }

    // ------------------------------------------------------------------------------------------------ proveedores

    /**
     * Probabilidad de falla de un proveedor según el promedio de sus evaluaciones.
     *
     * @param promedio promedio 0 a 100 de puntualidad, cumplimiento e incidencias; {@code null} sin evaluaciones
     * @return 1 con 90 o más, 2 de 75 a menos de 90 (y sin evaluaciones, decisión D49), 3 con menos de 75
     */
    public static int probabilidad(BigDecimal promedio) {
        if (promedio == null) {
            return 2;
        }
        if (promedio.compareTo(bd("90")) >= 0) {
            return 1;
        }
        return promedio.compareTo(bd("75")) >= 0 ? 2 : 3;
    }

    /**
     * Impacto de perder a un proveedor según lo más crítico que se le compra.
     *
     * @param cuadrantes cuadrantes efectivos de sus productos (los sin clasificar no se incluyen)
     * @return 3 si alguno es estratégico o cuello de botella, 2 si alguno es apalancado, 1 en otro caso
     */
    public static int impactoProveedor(java.util.Collection<Cuadrante> cuadrantes) {
        if (cuadrantes.stream().anyMatch(Cuadrante::critico)) {
            return 3;
        }
        return cuadrantes.contains(Cuadrante.APALANCADO) ? 2 : 1;
    }

    /**
     * @param riesgo probabilidad por impacto (1 a 9)
     * @return ALTO de 6 a 9, MEDIO de 3 a 4, BAJO de 1 a 2
     */
    public static String nivelRiesgo(int riesgo) {
        if (riesgo >= 6) {
            return "ALTO";
        }
        return riesgo >= 3 ? "MEDIO" : "BAJO";
    }

    /**
     * @param valor número como texto
     * @return el número
     */
    private static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    /**
     * Fuente única: unidad crítica (estratégica o cuello de botella) con a lo sumo un proveedor activo.
     *
     * @param efectivo    cuadrante efectivo (el manual si existe)
     * @param proveedores proveedores activos
     * @return {@code true} si es fuente única
     */
    public static boolean fuenteUnica(Cuadrante efectivo, int proveedores) {
        return efectivo != null && efectivo.critico() && proveedores <= 1;
    }
}
