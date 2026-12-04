package com.proyecto.supply_core.compra.clasificacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.DatosSalidas;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.DatosUnidad;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.Item;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.ResultadoAbcXyz;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.ResultadoKraljic;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.Umbrales;

/** Reglas de la clasificación de productos (spec 058), con los números calculados a mano. */
class MotorClasificacionTest {

    private static final Umbrales U = Umbrales.porDefecto();

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static DatosUnidad unidad(long id, String gasto, int compras, int proveedores, int plazo,
            String cumplimiento, boolean sinSustituto) {
        return new DatosUnidad(id, TipoUnidad.SIMPLE, bd(gasto), compras, proveedores, plazo,
                cumplimiento == null ? null : bd(cumplimiento), sinSustituto);
    }

    private static ResultadoKraljic de(List<ResultadoKraljic> r, long id) {
        return r.stream().filter(x -> x.productoId() == id).findFirst().orElseThrow();
    }

    private static List<BigDecimal> semanas(double... cantidades) {
        List<BigDecimal> l = new ArrayList<>(Collections.nCopies(MotorClasificacion.SEMANAS, BigDecimal.ZERO));
        for (int i = 0; i < cantidades.length; i++) {
            l.set(i, BigDecimal.valueOf(cantidades[i]));
        }
        return l;
    }

    // ------------------------------------------------------------------------------------ factores de riesgo

    @Test
    void puntosDeProveedoresEnSusBordes() {
        assertEquals(40, MotorClasificacion.puntosProveedores(0));
        assertEquals(40, MotorClasificacion.puntosProveedores(1));
        assertEquals(24, MotorClasificacion.puntosProveedores(2));
        assertEquals(8, MotorClasificacion.puntosProveedores(3));
        assertEquals(8, MotorClasificacion.puntosProveedores(9));
    }

    @Test
    void puntosDelPlazoEnSusBordes() {
        assertEquals(6, MotorClasificacion.puntosPlazo(5));
        assertEquals(18, MotorClasificacion.puntosPlazo(6));
        assertEquals(18, MotorClasificacion.puntosPlazo(15));
        assertEquals(30, MotorClasificacion.puntosPlazo(16));
    }

    @Test
    void puntosDelCumplimiento() {
        assertEquals(bd("0.00"), MotorClasificacion.puntosCumplimiento(bd("100")));
        assertEquals(bd("20.00"), MotorClasificacion.puntosCumplimiento(bd("0")));
        // 20 × (100 − 87,5) / 100 = 2,5
        assertEquals(bd("2.50"), MotorClasificacion.puntosCumplimiento(bd("87.5")));
        // D49: sin evaluaciones, la mitad del factor
        assertEquals(bd("10.00"), MotorClasificacion.puntosCumplimiento(null));
    }

    @Test
    void riesgoSumaLosCuatroFactoresYSinSustitutoSuma10() {
        // 1 proveedor 40 + plazo 20 días 30 + cumplimiento 0 -> 20 + sin sustituto 10 = 100
        assertEquals(bd("100.00"), MotorClasificacion.riesgo(1, 20, bd("0"), true));
        // 3 proveedores 8 + plazo 3 días 6 + cumplimiento 100 -> 0 + sin sustituto 0 = 14
        assertEquals(bd("14.00"), MotorClasificacion.riesgo(3, 3, bd("100"), false));
        assertEquals(bd("24.00"), MotorClasificacion.riesgo(3, 3, null, false));
        assertEquals(bd("34.00"), MotorClasificacion.riesgo(3, 3, null, true));
    }

    // ------------------------------------------------------------------------------------ acumulado y cuadrantes

    @Test
    void elProductoQueCruzaElOchentaPorCientoTambienEsDeImpactoAlto() {
        // total 100: 50 + 40 = 90 (el 2.º cruza el 80 %: antes de él hay 50 < 80) y 10 queda fuera (antes: 90)
        Set<Long> altos = MotorClasificacion.marcarAcumulado(
                List.of(new Item(3L, bd("10")), new Item(1L, bd("50")), new Item(2L, bd("40"))), bd("80"));
        assertEquals(Set.of(1L, 2L), altos);
    }

    @Test
    void elAcumuladoExactoDelUmbralNoMarcaAlSiguiente() {
        // 80 + 20: el segundo tiene antes exactamente 80 % (no es menor) y queda fuera
        assertEquals(Set.of(1L), MotorClasificacion.marcarAcumulado(
                List.of(new Item(1L, bd("80")), new Item(2L, bd("20"))), bd("80")));
    }

    @Test
    void elEmpateDeGastoSeResuelvePorIdMenorPrimero() {
        // 40, 40, 20: con id menor primero el acumulado previo es 0, 40, 80 -> altos 1 y 2
        assertEquals(Set.of(1L, 2L), MotorClasificacion.marcarAcumulado(
                List.of(new Item(2L, bd("40")), new Item(3L, bd("20")), new Item(1L, bd("40"))), bd("80")));
    }

    @Test
    void conUnSoloProductoConGastoEseProductoEsAlto() {
        assertEquals(Set.of(7L), MotorClasificacion.marcarAcumulado(List.of(new Item(7L, bd("5"))), bd("80")));
    }

    @Test
    void gastoCeroNuncaEsAltoYLaParticipacionEsCero() {
        List<Item> items = List.of(new Item(1L, bd("0")), new Item(2L, bd("0")));
        assertTrue(MotorClasificacion.marcarAcumulado(items, bd("80")).isEmpty());
        assertEquals(bd("0.0000"), MotorClasificacion.participaciones(items).get(1L));
    }

    @Test
    void laParticipacionTieneEscala4() {
        List<Item> items = List.of(new Item(1L, bd("1")), new Item(2L, bd("2")));
        assertEquals(bd("33.3333"), MotorClasificacion.participaciones(items).get(1L));
        assertEquals(bd("66.6667"), MotorClasificacion.participaciones(items).get(2L));
    }

    @Test
    void losCuatroCuadrantes() {
        assertEquals(Cuadrante.ESTRATEGICO, MotorClasificacion.cuadrante(true, true, false));
        assertEquals(Cuadrante.APALANCADO, MotorClasificacion.cuadrante(true, false, false));
        assertEquals(Cuadrante.CUELLO_BOTELLA, MotorClasificacion.cuadrante(false, true, false));
        assertEquals(Cuadrante.RUTINARIO, MotorClasificacion.cuadrante(false, false, false));
        assertEquals(Cuadrante.RUTINARIO, MotorClasificacion.cuadrante(true, true, true));
    }

    @Test
    void criterioUnoProductoDelOchentaPorCientoConUnProveedorYPlazoLargoEsEstrategico() {
        // A gasta 80 de 100 (y es el primero: antes 0 < 80), 1 proveedor, 20 días: riesgo 40 + 30 + 10 = 80 >= 50
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(
                unidad(1, "80", 5, 1, 20, null, false),
                unidad(2, "20", 5, 3, 3, null, false)), U);
        ResultadoKraljic a = de(r, 1);
        assertEquals(Cuadrante.ESTRATEGICO, a.cuadrante());
        assertEquals(bd("80.00"), a.puntaje());
        assertEquals(bd("80.0000"), a.participacion());
        assertFalse(a.provisional());
    }

    @Test
    void criterioDosGastoBajoConTresProveedoresYEntregaEnTresDiasEsRutinario() {
        // B: 3 proveedores 8 + plazo 3 días 6 + sin evaluaciones 10 = 24 < 50; su impacto es bajo (antes 80 % exacto)
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(
                unidad(1, "80", 5, 1, 20, null, false),
                unidad(2, "20", 5, 3, 3, null, false)), U);
        assertEquals(Cuadrante.RUTINARIO, de(r, 2).cuadrante());
        assertEquals(bd("24.00"), de(r, 2).puntaje());
    }

    @Test
    void impactoAltoConRiesgoBajoEsApalancadoYBajoConRiesgoAltoEsCuelloDeBotella() {
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(
                unidad(1, "90", 6, 3, 3, "100", false),   // 8 + 6 + 0 = 14 -> apalancado
                unidad(2, "10", 6, 1, 20, "50", false)), U); // 40 + 30 + 10 = 80, impacto bajo -> cuello de botella
        assertEquals(Cuadrante.APALANCADO, de(r, 1).cuadrante());
        assertEquals(Cuadrante.CUELLO_BOTELLA, de(r, 2).cuadrante());
    }

    @Test
    void conMenosDeTresComprasEsProvisionalYRutinarioAunqueGuardaLosFactores() {
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(unidad(1, "100", 2, 1, 20, null, true)), U);
        ResultadoKraljic a = de(r, 1);
        assertTrue(a.provisional());
        assertEquals(Cuadrante.RUTINARIO, a.cuadrante());
        assertEquals(bd("90.00"), a.puntaje());
        assertEquals(bd("100.0000"), a.participacion());
        // con tres compras ya se clasifica
        assertEquals(Cuadrante.ESTRATEGICO,
                de(MotorClasificacion.kraljic(List.of(unidad(1, "100", 3, 1, 20, null, true)), U), 1).cuadrante());
    }

    @Test
    void empresaSinGastoTodoRutinarioConParticipacionCero() {
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(
                unidad(1, "0", 0, 1, 20, null, false), unidad(2, "0", 0, 0, 20, null, false)), U);
        assertTrue(r.stream().allMatch(x -> x.cuadrante() == Cuadrante.RUTINARIO && x.provisional()));
        assertTrue(r.stream().allMatch(x -> x.participacion().signum() == 0));
    }

    @Test
    void elUmbralDeRiesgoEsInclusivo() {
        // 24 + 18 + 8 sin sustituto 0 -> usa cumplimiento 100 y 3 prov: 8 + 18 + 0 = 26; con umbral 26 es alto
        Umbrales u26 = new Umbrales(bd("80"), bd("26"), bd("0.5"), bd("1"), 2, 3, 2, 1);
        List<ResultadoKraljic> r = MotorClasificacion.kraljic(List.of(unidad(1, "10", 3, 3, 10, "100", false)), u26);
        assertEquals(bd("26.00"), de(r, 1).puntaje());
        assertEquals(Cuadrante.ESTRATEGICO, de(r, 1).cuadrante());
    }

    @Test
    void fuenteUnicaSoloEnCriticosConUnProveedorOMenos() {
        assertTrue(MotorClasificacion.fuenteUnica(Cuadrante.ESTRATEGICO, 1));
        assertTrue(MotorClasificacion.fuenteUnica(Cuadrante.CUELLO_BOTELLA, 0));
        assertFalse(MotorClasificacion.fuenteUnica(Cuadrante.CUELLO_BOTELLA, 2));
        assertFalse(MotorClasificacion.fuenteUnica(Cuadrante.APALANCADO, 1));
        assertFalse(MotorClasificacion.fuenteUnica(null, 0));
    }

    // ------------------------------------------------------------------------------------ ABC

    @Test
    void abcConCortesDe80Y95() {
        // valores 60, 25, 10, 5 (total 100): previos 0, 60, 85, 95 -> A, A, B, C
        List<DatosSalidas> s = List.of(
                new DatosSalidas(4L, TipoUnidad.SIMPLE, bd("5"), semanas(1)),
                new DatosSalidas(1L, TipoUnidad.SIMPLE, bd("60"), semanas(1)),
                new DatosSalidas(3L, TipoUnidad.VARIANTE, bd("10"), semanas(1)),
                new DatosSalidas(2L, TipoUnidad.SIMPLE, bd("25"), semanas(1)));
        List<ResultadoAbcXyz> r = MotorClasificacion.abcXyz(s, U);
        assertEquals(List.of('A', 'A', 'B', 'C'), r.stream().map(ResultadoAbcXyz::claseAbc).toList());
        assertEquals(List.of(1L, 2L, 3L, 4L), r.stream().map(ResultadoAbcXyz::productoId).toList());
    }

    @Test
    void valorCeroEsClaseCYSinSalidasNoHayClaseXyz() {
        List<ResultadoAbcXyz> r = MotorClasificacion.abcXyz(List.of(
                new DatosSalidas(1L, TipoUnidad.SIMPLE, bd("0"), semanas())), U);
        assertEquals('C', r.get(0).claseAbc());
        assertNull(r.get(0).claseXyz());
        assertNull(r.get(0).coeficiente());
    }

    // ------------------------------------------------------------------------------------ XYZ

    @Test
    void diezEnUnaSemanaYCeroEnLas51RestantesEsZ() {
        // μ = 10/52, σ² = ((10-μ)² + 51 μ²)/52 = 100/52 - μ² -> CV = sqrt(52 - 1) = sqrt(51) = 7,1414
        BigDecimal cv = MotorClasificacion.coeficiente(semanas(10));
        assertEquals(bd("7.1414"), cv);
        assertEquals('Z', MotorClasificacion.claseXyz(cv, bd("0.50"), bd("1.00")));
    }

    @Test
    void cincoTodasLasSemanasEsXConCoeficienteCero() {
        double[] cinco = new double[MotorClasificacion.SEMANAS];
        java.util.Arrays.fill(cinco, 5);
        BigDecimal cv = MotorClasificacion.coeficiente(semanas(cinco));
        assertEquals(bd("0.0000"), cv);
        assertEquals('X', MotorClasificacion.claseXyz(cv, bd("0.50"), bd("1.00")));
    }

    @Test
    void sinConsumoElCoeficienteYLaClaseSonNulos() {
        assertNull(MotorClasificacion.coeficiente(semanas()));
        assertNull(MotorClasificacion.claseXyz(null, bd("0.50"), bd("1.00")));
    }

    @Test
    void losBordesDelXyzSonY() {
        BigDecimal x = bd("0.50");
        BigDecimal z = bd("1.00");
        assertEquals('X', MotorClasificacion.claseXyz(bd("0.4999"), x, z));
        assertEquals('Y', MotorClasificacion.claseXyz(bd("0.5000"), x, z));
        assertEquals('Y', MotorClasificacion.claseXyz(bd("1.0000"), x, z));
        assertEquals('Z', MotorClasificacion.claseXyz(bd("1.0001"), x, z));
    }

    @Test
    void lasSemanasEnCeroCuentanEnLaMedia() {
        // 26 semanas con 2 y 26 con 0: μ = 1, σ = 1 -> CV = 1,0000 (si se ignoraran los ceros sería 0)
        double[] a = new double[MotorClasificacion.SEMANAS];
        for (int i = 0; i < 26; i++) {
            a[i] = 2;
        }
        assertEquals(bd("1.0000"), MotorClasificacion.coeficiente(semanas(a)));
    }

    @Test
    void probabilidadDelProveedorSegunSuPromedio() {
        assertEquals(1, MotorClasificacion.probabilidad(bd("90")));
        assertEquals(2, MotorClasificacion.probabilidad(bd("89.99")));
        assertEquals(2, MotorClasificacion.probabilidad(bd("75")));
        assertEquals(3, MotorClasificacion.probabilidad(bd("74.99")));
        assertEquals(2, MotorClasificacion.probabilidad(null));
    }

    @Test
    void impactoDelProveedorYNivelDeRiesgo() {
        assertEquals(3, MotorClasificacion.impactoProveedor(List.of(Cuadrante.RUTINARIO, Cuadrante.CUELLO_BOTELLA)));
        assertEquals(2, MotorClasificacion.impactoProveedor(List.of(Cuadrante.APALANCADO, Cuadrante.RUTINARIO)));
        assertEquals(1, MotorClasificacion.impactoProveedor(List.of()));
        assertEquals("ALTO", MotorClasificacion.nivelRiesgo(6));
        assertEquals("ALTO", MotorClasificacion.nivelRiesgo(9));
        assertEquals("MEDIO", MotorClasificacion.nivelRiesgo(4));
        assertEquals("MEDIO", MotorClasificacion.nivelRiesgo(3));
        assertEquals("BAJO", MotorClasificacion.nivelRiesgo(2));
        assertEquals("BAJO", MotorClasificacion.nivelRiesgo(1));
    }

    @Test
    void losUmbralesPorDefectoYSuMinimoPorCuadrante() {
        assertEquals(2, U.minimoDe(Cuadrante.ESTRATEGICO));
        assertEquals(3, U.minimoDe(Cuadrante.APALANCADO));
        assertEquals(2, U.minimoDe(Cuadrante.CUELLO_BOTELLA));
        assertEquals(1, U.minimoDe(Cuadrante.RUTINARIO));
    }
}
