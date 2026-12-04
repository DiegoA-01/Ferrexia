package com.proyecto.supply_core.compra.clasificacion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.compra.clasificacion.dto.ClaseAbcXyz;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle.FactorRiesgo;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle.ProveedorCategoria;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionDetalle.VersionClasificacion;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionFila;
import com.proyecto.supply_core.compra.clasificacion.dto.EtiquetaResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.MatrizResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.MatrizResponse.CuadranteResumen;
import com.proyecto.supply_core.compra.clasificacion.dto.ProveedorRiesgoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesRequest;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesResponse;
import com.proyecto.supply_core.compra.clasificacion.entity.ClasificacionProducto;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;
import com.proyecto.supply_core.compra.clasificacion.repository.ClasificacionProductoRepository;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.CumplimientoFila;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.GastoFila;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.ProveedorFila;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.SalidaDia;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.UnidadFila;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.DatosSalidas;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.DatosUnidad;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.ResultadoAbcXyz;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.ResultadoKraljic;
import com.proyecto.supply_core.compra.clasificacion.service.MotorClasificacion.Umbrales;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;

import jakarta.persistence.EntityManager;

/**
 * Clasificación de productos (spec 058): Kraljic y ABC-XYZ. El motor ({@link MotorClasificacion}) decide; este servicio
 * lee los datos, guarda cada recálculo como una versión nueva (la anterior queda en la historia), arrastra la
 * corrección manual y avisa cuando un producto crítico queda con un solo proveedor. Todo lo calcula Java; una persona
 * puede corregir el cuadrante con una justificación.
 */
@Service
public class ClasificacionService {

    /** Días de la ventana de cálculo: 52 semanas exactas. */
    static final int VENTANA_DIAS = 52 * 7;
    /** Versiones que se muestran en la historia de un producto. */
    static final int VERSIONES_EN_HISTORIA = 24;
    /** Filas que se guardan antes de vaciar la sesión de JPA. */
    static final int LOTE = 500;
    /** Productos que admite una consulta de etiquetas. */
    static final int MAXIMO_ETIQUETAS = 200;
    /** Aviso que acompaña a los umbrales. */
    static final String NOTA_UMBRALES = "Los cambios se aplican en el próximo recálculo";

    private static final int LINEAS_EN_AVISO = 15;

    private final ClasificacionProductoRepository repository;
    private final DatosClasificacionRepository datos;
    private final ProductoRepository productoRepository;
    private final EmpresaRepository empresaRepository;
    private final AuditoriaService auditoriaService;
    private final NotificacionService notificacionService;
    private final EntityManager entityManager;
    private final Clock reloj;

    /**
     * @param repository          clasificaciones
     * @param datos               lecturas de gasto, proveedores y salidas
     * @param productoRepository  productos
     * @param empresaRepository   empresa y sus umbrales
     * @param auditoriaService    registro de acciones sensibles
     * @param notificacionService avisos de fuente única
     * @param entityManager       para vaciar la sesión entre lotes
     */
    @Autowired
    public ClasificacionService(ClasificacionProductoRepository repository, DatosClasificacionRepository datos,
            ProductoRepository productoRepository, EmpresaRepository empresaRepository,
            AuditoriaService auditoriaService, NotificacionService notificacionService,
            EntityManager entityManager) {
        this(repository, datos, productoRepository, empresaRepository, auditoriaService, notificacionService,
                entityManager, Clock.systemDefaultZone());
    }

    /**
     * @param repository          clasificaciones
     * @param datos               lecturas de gasto, proveedores y salidas
     * @param productoRepository  productos
     * @param empresaRepository   empresa y sus umbrales
     * @param auditoriaService    registro de acciones sensibles
     * @param notificacionService avisos de fuente única
     * @param entityManager       para vaciar la sesión entre lotes
     * @param reloj               reloj para saber qué día es hoy (se cambia en las pruebas)
     */
    ClasificacionService(ClasificacionProductoRepository repository, DatosClasificacionRepository datos,
            ProductoRepository productoRepository, EmpresaRepository empresaRepository,
            AuditoriaService auditoriaService, NotificacionService notificacionService,
            EntityManager entityManager, Clock reloj) {
        this.repository = repository;
        this.datos = datos;
        this.productoRepository = productoRepository;
        this.empresaRepository = empresaRepository;
        this.auditoriaService = auditoriaService;
        this.notificacionService = notificacionService;
        this.entityManager = entityManager;
        this.reloj = reloj;
    }

    /**
     * Filtros de la lista de clasificaciones.
     *
     * @param cuadrante   cuadrante efectivo, opcional
     * @param abc         clase ABC (A, B o C), opcional
     * @param xyz         clase XYZ (X, Y o Z), opcional
     * @param fuenteUnica solo las críticas con un proveedor activo o menos
     * @param q           texto a buscar en el código o el nombre, opcional
     */
    public record Filtro(Cuadrante cuadrante, String abc, String xyz, boolean fuenteUnica, String q) {
    }

    /**
     * Estado anterior de una unidad que el recálculo necesita arrastrar.
     *
     * @param manual        cuadrante manual
     * @param justificacion justificación de la corrección
     * @param usuarioId     quién corrigió
     * @param manualEn      cuándo se corrigió
     * @param fuenteUnica   era fuente única
     */
    private record Previo(Cuadrante manual, String justificacion, Long usuarioId, LocalDateTime manualEn,
            boolean fuenteUnica) {
    }

    // ------------------------------------------------------------------------------------------ recálculo

    /**
     * Recalcula la clasificación de toda la empresa y la guarda como versión vigente. Arrastra las correcciones
     * manuales y avisa de los productos críticos que pasaron a tener un solo proveedor.
     *
     * @param usuarioId quien pidió el recálculo, o {@code null} si fue la tarea programada
     * @return resumen del recálculo
     */
    @Transactional
    public RecalculoResponse recalcular(Long usuarioId) {
        long inicio = System.nanoTime();
        Long empresaId = EmpresaContexto.requerida();
        datos.bloquearEmpresa(empresaId);
        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        Umbrales umbrales = umbralesDe(empresa);
        LocalDate hoy = LocalDate.now(reloj);
        LocalDate desde = hoy.minusDays(VENTANA_DIAS - 1L);
        LocalDate hasta = hoy.plusDays(1);
        LocalDateTime ahora = LocalDateTime.now(reloj);

        List<UnidadFila> productos = datos.unidades();
        Map<Long, List<UnidadFila>> variantes = productos.stream().filter(p -> p.agrupadorId() != null)
                .collect(Collectors.groupingBy(UnidadFila::agrupadorId));
        List<UnidadFila> unidadesKraljic = productos.stream().filter(p -> esSimple(p)
                || (p.esAgrupador() && variantes.containsKey(p.productoId()))).toList();

        List<ResultadoKraljic> kraljic = MotorClasificacion.kraljic(
                datosKraljic(unidadesKraljic, variantes, empresa.getPlazoEntregaDiasDefecto(), desde, hasta),
                umbrales);
        List<ResultadoAbcXyz> abcXyz = MotorClasificacion.abcXyz(
                datosSalidas(productos.stream().filter(p -> !p.esAgrupador()).toList(), desde, hasta), umbrales);

        Map<Long, Previo> previos = new HashMap<>();
        for (ClasificacionProducto c : repository.vigentes()) {
            previos.put(c.getProductoId(), new Previo(c.getCuadranteManual(), c.getJustificacionManual(),
                    c.getManualUsuarioId(), c.getManualEn(), c.esFuenteUnica()));
        }

        Map<Long, ClasificacionProducto> filas = new LinkedHashMap<>();
        for (ResultadoKraljic k : kraljic) {
            ClasificacionProducto c = filaNueva(k.productoId(), k.tipo(), usuarioId, ahora);
            c.setCuadranteCalculado(k.cuadrante());
            c.setProvisional(k.provisional());
            c.setGasto12m(k.gasto());
            c.setParticipacionGasto(k.participacion());
            c.setCompras12m(k.compras());
            c.setProveedoresActivos(k.proveedores());
            c.setPlazoDias(k.plazoDias());
            c.setCumplimiento(k.cumplimiento());
            c.setPuntajeRiesgo(k.puntaje());
            Previo anterior = previos.get(k.productoId());
            if (anterior != null && anterior.manual() != null) {
                c.setCuadranteManual(anterior.manual());
                c.setJustificacionManual(anterior.justificacion());
                c.setManualUsuarioId(anterior.usuarioId());
                c.setManualEn(anterior.manualEn());
            }
            filas.put(k.productoId(), c);
        }
        for (ResultadoAbcXyz r : abcXyz) {
            ClasificacionProducto c = filas.computeIfAbsent(r.productoId(),
                    id -> filaNueva(id, r.tipo(), usuarioId, ahora));
            c.setClaseAbc(String.valueOf(r.claseAbc()));
            c.setClaseXyz(r.claseXyz() == null ? null : String.valueOf(r.claseXyz()));
            c.setValorSalidas12m(r.valor());
            c.setCoefVariacion(r.coeficiente());
        }

        Map<String, Integer> porCuadrante = new LinkedHashMap<>();
        for (Cuadrante q : Cuadrante.values()) {
            porCuadrante.put(q.name(), 0);
        }
        List<Long> nuevasFuentes = new ArrayList<>();
        int fuentes = 0;
        for (ClasificacionProducto c : filas.values()) {
            if (c.getTipoUnidad() == TipoUnidad.VARIANTE) {
                continue;
            }
            porCuadrante.merge(c.cuadranteEfectivo().name(), 1, Integer::sum);
            if (c.esFuenteUnica()) {
                fuentes++;
                Previo anterior = previos.get(c.getProductoId());
                if (anterior == null || !anterior.fuenteUnica()) {
                    nuevasFuentes.add(c.getProductoId());
                }
            }
        }

        repository.cerrarVigentes();
        guardar(new ArrayList<>(filas.values()));
        avisarFuentesUnicas(nuevasFuentes);

        long duracionMs = (System.nanoTime() - inicio) / 1_000_000;
        if (usuarioId != null) {
            auditoriaService.exitoDe(usuarioId, AccionAuditoria.CLASIFICACION_RECALCULAR,
                    EntidadAuditada.CLASIFICACION_PRODUCTO, null, "unidades=" + filas.size() + ", fuentesUnicas="
                            + fuentes + ", nuevasFuentes=" + nuevasFuentes.size());
        }
        return new RecalculoResponse(filas.size(), porCuadrante, fuentes, nuevasFuentes.size(), duracionMs);
    }

    /**
     * @param p producto de la lista de unidades
     * @return {@code true} si no tiene variantes ni las agrupa
     */
    private static boolean esSimple(UnidadFila p) {
        return !p.esAgrupador() && p.agrupadorId() == null;
    }

    /**
     * Junta el gasto, las compras, los proveedores, el plazo y el cumplimiento de cada unidad Kraljic.
     *
     * @param unidades      productos simples y generales
     * @param variantes     variantes activas de cada general
     * @param plazoEmpresa  plazo de entrega por defecto de la empresa
     * @param desde         primer día de la ventana
     * @param hasta         primer día fuera de la ventana
     * @return datos para el motor
     */
    private List<DatosUnidad> datosKraljic(List<UnidadFila> unidades, Map<Long, List<UnidadFila>> variantes,
            int plazoEmpresa, LocalDate desde, LocalDate hasta) {
        Map<Long, BigDecimal> gasto = new HashMap<>();
        Map<Long, Set<String>> compras = new HashMap<>();
        for (GastoFila g : datos.gastoYCompras(desde, hasta)) {
            Long clave = g.agrupadorId() != null ? g.agrupadorId() : g.productoId();
            gasto.merge(clave, g.subtotal(), BigDecimal::add);
            compras.computeIfAbsent(clave, k -> new HashSet<>()).add(g.consecutivo());
        }
        Map<Long, Integer> proveedores = datos.proveedoresActivosPorCategoria();
        Map<Long, Map<Long, BigDecimal>> evaluaciones = new HashMap<>();
        for (CumplimientoFila c : datos.cumplimientoPorProducto(desde)) {
            Long clave = c.agrupadorId() != null ? c.agrupadorId() : c.productoId();
            evaluaciones.computeIfAbsent(clave, k -> new HashMap<>()).put(c.evaluacionId(), c.valor());
        }
        List<DatosUnidad> resultado = new ArrayList<>();
        for (UnidadFila u : unidades) {
            int plazo = plazoDe(u, variantes.getOrDefault(u.productoId(), List.of()), plazoEmpresa);
            resultado.add(new DatosUnidad(u.productoId(), u.esAgrupador() ? TipoUnidad.AGRUPADOR : TipoUnidad.SIMPLE,
                    gasto.getOrDefault(u.productoId(), BigDecimal.ZERO),
                    compras.getOrDefault(u.productoId(), Set.of()).size(),
                    proveedores.getOrDefault(u.categoriaId(), 0), plazo,
                    promedio(evaluaciones.get(u.productoId())), u.sinSustituto()));
        }
        return resultado;
    }

    /**
     * Plazo de una unidad: el propio o el de la empresa; en un general, el mayor de sus variantes.
     *
     * @param unidad       producto simple o general
     * @param variantes    sus variantes activas (vacío si es simple)
     * @param plazoEmpresa plazo por defecto de la empresa
     * @return días hábiles
     */
    private static int plazoDe(UnidadFila unidad, List<UnidadFila> variantes, int plazoEmpresa) {
        int propio = unidad.plazoPropio() != null ? unidad.plazoPropio() : plazoEmpresa;
        if (!unidad.esAgrupador()) {
            return propio;
        }
        return variantes.stream().mapToInt(v -> v.plazoPropio() != null ? v.plazoPropio() : propio).max()
                .orElse(propio);
    }

    /**
     * @param valores calificación de cada evaluación (por id de evaluación), o {@code null}
     * @return promedio con escala 2, o {@code null} sin evaluaciones
     */
    private static BigDecimal promedio(Map<Long, BigDecimal> valores) {
        if (valores == null || valores.isEmpty()) {
            return null;
        }
        return valores.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(valores.size()), 2, RoundingMode.HALF_UP);
    }

    /**
     * Arma las salidas de cada producto con stock: valor neto y cantidad de cada una de las 52 semanas.
     *
     * @param productos productos simples y variantes
     * @param desde     primer día de la ventana
     * @param hasta     primer día fuera de la ventana
     * @return salidas por producto (los que no tuvieron salidas llevan ceros)
     */
    private List<DatosSalidas> datosSalidas(List<UnidadFila> productos, LocalDate desde, LocalDate hasta) {
        Map<Long, List<BigDecimal>> semanas = new HashMap<>();
        Map<Long, BigDecimal> valor = new HashMap<>();
        for (SalidaDia s : datos.salidasPorDia(desde, hasta)) {
            long semana = ChronoUnit.DAYS.between(desde, s.dia()) / 7;
            if (semana < 0 || semana >= MotorClasificacion.SEMANAS) {
                continue;
            }
            List<BigDecimal> lista = semanas.computeIfAbsent(s.productoId(), k -> ceros());
            lista.set((int) semana, lista.get((int) semana).add(s.cantidad()));
            valor.merge(s.productoId(), s.valor(), BigDecimal::add);
        }
        List<DatosSalidas> resultado = new ArrayList<>();
        for (UnidadFila p : productos) {
            BigDecimal neto = valor.getOrDefault(p.productoId(), BigDecimal.ZERO);
            resultado.add(new DatosSalidas(p.productoId(),
                    p.agrupadorId() != null ? TipoUnidad.VARIANTE : TipoUnidad.SIMPLE,
                    neto.signum() < 0 ? BigDecimal.ZERO : neto,
                    semanas.getOrDefault(p.productoId(), ceros())));
        }
        return resultado;
    }

    /** @return una lista modificable con una semana en cero por cada semana de la ventana */
    private static List<BigDecimal> ceros() {
        List<BigDecimal> lista = new ArrayList<>(MotorClasificacion.SEMANAS);
        for (int i = 0; i < MotorClasificacion.SEMANAS; i++) {
            lista.add(BigDecimal.ZERO);
        }
        return lista;
    }

    /**
     * @param productoId producto
     * @param tipo       tipo de unidad
     * @param usuarioId  quien pidió el recálculo, o {@code null}
     * @param ahora      fecha del cálculo
     * @return fila vigente sin datos
     */
    private static ClasificacionProducto filaNueva(Long productoId, TipoUnidad tipo, Long usuarioId,
            LocalDateTime ahora) {
        ClasificacionProducto c = new ClasificacionProducto();
        c.setProductoId(productoId);
        c.setTipoUnidad(tipo);
        c.setUsuarioId(usuarioId);
        c.setCalculadoEn(ahora);
        c.setVigente(true);
        return c;
    }

    /**
     * Guarda las filas por lotes para no llenar la sesión de JPA.
     *
     * @param filas filas nuevas
     */
    private void guardar(List<ClasificacionProducto> filas) {
        for (int i = 0; i < filas.size(); i += LOTE) {
            repository.saveAll(filas.subList(i, Math.min(i + LOTE, filas.size())));
            entityManager.flush();
            entityManager.clear();
        }
    }

    /**
     * Un solo aviso por recálculo, con una línea por producto que pasó a fuente única.
     *
     * @param productoIds productos que pasaron a fuente única
     */
    private void avisarFuentesUnicas(List<Long> productoIds) {
        if (productoIds.isEmpty()) {
            return;
        }
        Map<Long, Producto> productos = productoRepository.findAllById(productoIds).stream()
                .collect(Collectors.toMap(Producto::getId, p -> p));
        StringBuilder texto = new StringBuilder(productoIds.size() == 1
                ? "Un producto crítico quedó con un solo proveedor activo:"
                : productoIds.size() + " productos críticos quedaron con un solo proveedor activo:");
        int mostradas = 0;
        for (Long id : new TreeSet<>(productoIds)) {
            if (mostradas == LINEAS_EN_AVISO) {
                texto.append("\n... y ").append(productoIds.size() - mostradas).append(" más");
                break;
            }
            Producto p = productos.get(id);
            texto.append("\n- ").append(p == null ? "#" + id : p.getCodigo() + " " + p.getNombre());
            mostradas++;
        }
        notificacionService.notificarRoles(List.of(Roles.ADMIN_SISTEMA, "ADMINISTRADOR", Roles.ADMIN_COMPRAS),
                EventoNotificacion.FUENTE_UNICA, texto.toString());
    }

    // ------------------------------------------------------------------------------------------ corrección

    /**
     * Corrige a mano el cuadrante de un producto simple o general. La corrección manda sobre el cálculo y se arrastra
     * en cada recálculo hasta que se quite.
     *
     * @param productoId    producto
     * @param cuadrante     cuadrante elegido
     * @param justificacion motivo (10 a 500 caracteres)
     * @return clasificación vigente después de la corrección
     * @throws ParametroInvalidoException si falta el cuadrante o la justificación no tiene de 10 a 500 caracteres
     * @throws NoEncontradoException      si el producto no es de la empresa
     * @throws NegocioException           ({@code CLASIFICAR_AGRUPADOR}) si el producto es una variante
     */
    @Transactional
    public ClasificacionFila corregir(Long productoId, Cuadrante cuadrante, String justificacion) {
        datos.bloquearEmpresa(EmpresaContexto.requerida());
        String texto = justificacion == null ? "" : justificacion.trim();
        if (cuadrante == null) {
            throw new ParametroInvalidoException("CUADRANTE_REQUERIDO", "Elija el cuadrante");
        }
        if (texto.length() < 10 || texto.length() > 500) {
            throw new ParametroInvalidoException("JUSTIFICACION_INVALIDA",
                    "La justificación debe tener de 10 a 500 caracteres");
        }
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new NoEncontradoException("Producto", productoId));
        TipoUnidad tipo = tipoDe(producto);
        if (tipo == TipoUnidad.VARIANTE) {
            throw new NegocioException("CLASIFICAR_AGRUPADOR",
                    "Una variante toma el cuadrante de su producto general: corrija el producto general");
        }
        Optional<ClasificacionProducto> actual = repository.vigenteDe(productoId);
        Cuadrante antes = actual.map(ClasificacionProducto::cuadranteEfectivo).orElse(null);
        Long usuarioId = SesionActual.usuario().id();
        LocalDateTime ahora = LocalDateTime.now(reloj);
        ClasificacionProducto nueva = copia(actual.orElse(null), producto, tipo, usuarioId, ahora);
        if (actual.isEmpty()) {
            nueva.setProvisional(true);
        }
        nueva.setCuadranteManual(cuadrante);
        nueva.setJustificacionManual(texto);
        nueva.setManualUsuarioId(usuarioId);
        nueva.setManualEn(ahora);
        ClasificacionProducto guardada = reemplazarVigente(productoId, nueva);
        auditoriaService.exito(AccionAuditoria.CLASIFICACION_CORREGIR, EntidadAuditada.CLASIFICACION_PRODUCTO,
                guardada.getId(), "producto=" + producto.getCodigo() + ", antes=" + antes + ", ahora=" + cuadrante
                        + ", justificacion=" + texto);
        return fila(guardada, cuadrante, umbralesActuales());
    }

    /**
     * Quita la corrección manual de un producto: vuelve a valer el cuadrante calculado.
     *
     * @param productoId producto
     * @return clasificación vigente después de quitar la corrección
     * @throws NoEncontradoException si el producto no es de la empresa
     * @throws NegocioException      ({@code SIN_CORRECCION}) si el producto no tiene corrección manual
     */
    @Transactional
    public ClasificacionFila quitarCorreccion(Long productoId) {
        datos.bloquearEmpresa(EmpresaContexto.requerida());
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new NoEncontradoException("Producto", productoId));
        ClasificacionProducto actual = repository.vigenteDe(productoId)
                .filter(c -> c.getCuadranteManual() != null)
                .orElseThrow(() -> new NegocioException("SIN_CORRECCION", "El producto no tiene corrección manual"));
        Cuadrante antes = actual.getCuadranteManual();
        Long usuarioId = SesionActual.usuario().id();
        ClasificacionProducto nueva = copia(actual, producto, actual.getTipoUnidad(), usuarioId,
                LocalDateTime.now(reloj));
        nueva.setCuadranteManual(null);
        nueva.setJustificacionManual(null);
        nueva.setManualUsuarioId(null);
        nueva.setManualEn(null);
        if (nueva.getCuadranteCalculado() == null) {
            // la corrección era la única clasificación del producto: queda rutinario hasta el próximo recálculo
            nueva.setCuadranteCalculado(Cuadrante.RUTINARIO);
            nueva.setProvisional(true);
        }
        ClasificacionProducto guardada = reemplazarVigente(productoId, nueva);
        auditoriaService.exito(AccionAuditoria.CLASIFICACION_QUITAR_CORRECCION,
                EntidadAuditada.CLASIFICACION_PRODUCTO, guardada.getId(), "producto=" + producto.getCodigo()
                        + ", antes=" + antes + ", ahora=" + guardada.cuadranteEfectivo());
        return fila(guardada, guardada.cuadranteEfectivo(), umbralesActuales());
    }

    /**
     * Cierra la versión vigente del producto y guarda la nueva.
     *
     * @param productoId producto
     * @param nueva      versión nueva (aún sin guardar)
     * @return versión guardada
     */
    private ClasificacionProducto reemplazarVigente(Long productoId, ClasificacionProducto nueva) {
        repository.cerrarVigenteDe(productoId);
        return repository.save(nueva);
    }

    /**
     * Copia de una clasificación como versión nueva (sin manual: quien llama lo pone).
     *
     * @param origen    versión de la que se copia, o {@code null} si el producto no tenía
     * @param producto  producto
     * @param tipo      tipo de unidad
     * @param usuarioId quien hace el cambio
     * @param ahora     fecha de la versión
     * @return versión nueva sin guardar
     */
    private static ClasificacionProducto copia(ClasificacionProducto origen, Producto producto, TipoUnidad tipo,
            Long usuarioId, LocalDateTime ahora) {
        ClasificacionProducto c = filaNueva(producto.getId(), tipo, usuarioId, ahora);
        c.setProducto(producto);
        if (origen == null) {
            return c;
        }
        c.setCuadranteCalculado(origen.getCuadranteCalculado());
        c.setCuadranteManual(origen.getCuadranteManual());
        c.setJustificacionManual(origen.getJustificacionManual());
        c.setManualUsuarioId(origen.getManualUsuarioId());
        c.setManualEn(origen.getManualEn());
        c.setProvisional(origen.isProvisional());
        c.setGasto12m(origen.getGasto12m());
        c.setParticipacionGasto(origen.getParticipacionGasto());
        c.setCompras12m(origen.getCompras12m());
        c.setProveedoresActivos(origen.getProveedoresActivos());
        c.setPlazoDias(origen.getPlazoDias());
        c.setCumplimiento(origen.getCumplimiento());
        c.setPuntajeRiesgo(origen.getPuntajeRiesgo());
        c.setClaseAbc(origen.getClaseAbc());
        c.setClaseXyz(origen.getClaseXyz());
        c.setValorSalidas12m(origen.getValorSalidas12m());
        c.setCoefVariacion(origen.getCoefVariacion());
        return c;
    }

    /**
     * @param p producto
     * @return simple, general o variante
     */
    private static TipoUnidad tipoDe(Producto p) {
        if (p.isEsAgrupador()) {
            return TipoUnidad.AGRUPADOR;
        }
        return p.getAgrupador() != null ? TipoUnidad.VARIANTE : TipoUnidad.SIMPLE;
    }

    // ------------------------------------------------------------------------------------------ consultas

    /**
     * La matriz de Kraljic: cuatro cuadrantes con sus productos, su gasto y la estrategia de cada uno.
     *
     * @return matriz de la empresa
     */
    @Transactional(readOnly = true)
    public MatrizResponse matriz() {
        Umbrales umbrales = umbralesActuales();
        Map<Cuadrante, int[]> conteo = new EnumMap<>(Cuadrante.class);
        Map<Cuadrante, BigDecimal> gasto = new EnumMap<>(Cuadrante.class);
        for (Cuadrante q : Cuadrante.values()) {
            conteo.put(q, new int[3]);
            gasto.put(q, BigDecimal.ZERO);
        }
        int unidades = 0;
        int provisionales = 0;
        for (ClasificacionProducto c : repository.vigentes()) {
            if (c.getTipoUnidad() == TipoUnidad.VARIANTE) {
                continue;
            }
            Cuadrante q = c.cuadranteEfectivo();
            unidades++;
            provisionales += c.isProvisional() ? 1 : 0;
            conteo.get(q)[0]++;
            conteo.get(q)[1] += c.esFuenteUnica() ? 1 : 0;
            conteo.get(q)[2] += c.getProveedoresActivos() != null && c.getProveedoresActivos() < umbrales.minimoDe(q)
                    ? 1 : 0;
            if (c.getGasto12m() != null) {
                gasto.merge(q, c.getGasto12m(), BigDecimal::add);
            }
        }
        List<CuadranteResumen> cuadrantes = new ArrayList<>();
        for (Cuadrante q : Cuadrante.values()) {
            cuadrantes.add(new CuadranteResumen(q, q.nombre(), q.objetivo(), q.estrategia(), q.accion(),
                    conteo.get(q)[0], gasto.get(q), conteo.get(q)[1], conteo.get(q)[2], umbrales.minimoDe(q)));
        }
        return new MatrizResponse(repository.ultimoCalculo().orElse(null), unidades, provisionales,
                unidades == 0 || provisionales == unidades, cuadrantes);
    }

    /**
     * Lista paginada de las clasificaciones vigentes, de más a menos gasto.
     *
     * @param filtro   filtros opcionales
     * @param pageable página (el orden lo fija la consulta)
     * @return página de clasificaciones
     * @throws ParametroInvalidoException si una clase ABC o XYZ no es válida
     */
    @Transactional(readOnly = true)
    public PageResponse<ClasificacionFila> lista(Filtro filtro, Pageable pageable) {
        String abc = clase(filtro.abc(), "ABC", "ABC");
        String xyz = clase(filtro.xyz(), "XYZ", "XYZ");
        String q = filtro.q() == null || filtro.q().isBlank() ? "%" : "%" + filtro.q().trim().toLowerCase() + "%";
        Page<ClasificacionProducto> pagina = repository.buscar(filtro.cuadrante(), abc, xyz, filtro.fuenteUnica(), q,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        Map<Long, ClasificacionProducto> generales = generalesDe(pagina.getContent());
        Umbrales umbrales = umbralesActuales();
        return PageResponse.of(pagina, c -> fila(c, efectivoDe(c, generales), umbrales));
    }

    /**
     * @param valor  texto recibido, opcional
     * @param letras letras válidas
     * @param nombre nombre de la clase, para el error
     * @return la letra en mayúscula, o {@code null} si no se pidió
     */
    private static String clase(String valor, String letras, String nombre) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim().toUpperCase();
        if (v.length() != 1 || !letras.contains(v)) {
            throw new ParametroInvalidoException("CLASE_INVALIDA", "La clase " + nombre + " debe ser " + letras);
        }
        return v;
    }

    /**
     * Detalle de un producto: factores con sus puntos, historia y proveedores activos de su categoría.
     *
     * @param productoId producto
     * @return detalle
     * @throws NoEncontradoException si el producto no es de la empresa o aún no está clasificado
     */
    @Transactional(readOnly = true)
    public ClasificacionDetalle detalle(Long productoId) {
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new NoEncontradoException("Producto", productoId));
        ClasificacionProducto c = repository.vigenteDe(productoId)
                .orElseThrow(() -> new NoEncontradoException("Clasificación del producto", productoId));
        Umbrales umbrales = umbralesActuales();
        Map<Long, ClasificacionProducto> generales = generalesDe(List.of(c));
        Cuadrante efectivo = efectivoDe(c, generales);
        boolean variante = c.getTipoUnidad() == TipoUnidad.VARIANTE;
        List<FactorRiesgo> factores = variante ? List.of() : factores(c, producto);
        List<VersionClasificacion> historia = repository.historia(productoId, PageRequest.of(0, VERSIONES_EN_HISTORIA))
                .stream().map(v -> new VersionClasificacion(v.getCalculadoEn(), v.getCuadranteCalculado(),
                        v.getCuadranteManual(), v.cuadranteEfectivo(), v.getClaseAbc(), v.getClaseXyz(),
                        v.getPuntajeRiesgo(), v.isVigente(), v.getUsuarioId())).toList();
        Long categoriaId = (variante && producto.getAgrupador() != null ? producto.getAgrupador() : producto)
                .getCategoria().getId();
        List<ProveedorCategoria> proveedores = datos.proveedoresActivosDeCategoria(categoriaId).stream()
                .map(p -> new ProveedorCategoria(p.proveedorId(), p.razonSocial())).toList();
        ClasificacionProducto base = variante ? generales.get(agrupadorIdDe(c)) : c;
        return new ClasificacionDetalle(fila(c, efectivo, umbrales),
                producto.getAgrupador() == null ? null : producto.getAgrupador().getId(), producto.isSinSustituto(),
                base == null ? null : base.getJustificacionManual(), base == null ? null : base.getManualEn(),
                base == null ? null : base.getManualUsuarioId(), efectivo == null ? null : efectivo.objetivo(),
                efectivo == null ? null : efectivo.estrategia(), efectivo == null ? null : efectivo.accion(),
                factores, historia, proveedores);
    }

    /**
     * Los cuatro factores del riesgo con el dato evaluado y sus puntos, como los calculó el motor.
     *
     * @param c        clasificación vigente
     * @param producto producto
     * @return factores en orden fijo
     */
    private static List<FactorRiesgo> factores(ClasificacionProducto c, Producto producto) {
        int proveedores = c.getProveedoresActivos() == null ? 0 : c.getProveedoresActivos();
        int plazo = c.getPlazoDias() == null ? 0 : c.getPlazoDias();
        return List.of(
                new FactorRiesgo("PROVEEDORES", "Proveedores activos", String.valueOf(proveedores),
                        BigDecimal.valueOf(MotorClasificacion.puntosProveedores(proveedores)).setScale(2)),
                new FactorRiesgo("PLAZO", "Plazo de entrega", plazo + " días hábiles",
                        BigDecimal.valueOf(MotorClasificacion.puntosPlazo(plazo)).setScale(2)),
                new FactorRiesgo("CUMPLIMIENTO", "Cumplimiento de los proveedores",
                        c.getCumplimiento() == null ? "Sin evaluaciones" : c.getCumplimiento().toPlainString() + " %",
                        MotorClasificacion.puntosCumplimiento(c.getCumplimiento())),
                new FactorRiesgo("SIN_SUSTITUTO", "Sin sustituto o importado", producto.isSinSustituto() ? "Sí" : "No",
                        BigDecimal.valueOf(producto.isSinSustituto() ? 10 : 0).setScale(2)));
    }

    /**
     * Etiquetas de cuadrante de varios productos (solicitud, aprobación y adjudicación). Los productos que no son de
     * la empresa o aún no están clasificados no aparecen.
     *
     * @param productoIds productos (hasta {@value #MAXIMO_ETIQUETAS})
     * @return una etiqueta por producto clasificado
     * @throws ParametroInvalidoException si se piden más de {@value #MAXIMO_ETIQUETAS}
     */
    @Transactional(readOnly = true)
    public List<EtiquetaResponse> etiquetas(Collection<Long> productoIds) {
        if (productoIds.size() > MAXIMO_ETIQUETAS) {
            throw new ParametroInvalidoException("DEMASIADOS_PRODUCTOS",
                    "Se pueden pedir hasta " + MAXIMO_ETIQUETAS + " productos a la vez");
        }
        if (productoIds.isEmpty()) {
            return List.of();
        }
        List<ClasificacionProducto> filas = repository.vigentesDe(productoIds);
        Map<Long, ClasificacionProducto> generales = generalesDe(filas);
        List<EtiquetaResponse> etiquetas = new ArrayList<>();
        for (ClasificacionProducto c : filas) {
            ClasificacionProducto base = c.getTipoUnidad() == TipoUnidad.VARIANTE ? generales.get(agrupadorIdDe(c)) : c;
            if (base == null || base.cuadranteEfectivo() == null) {
                continue;
            }
            Cuadrante q = base.cuadranteEfectivo();
            etiquetas.add(new EtiquetaResponse(c.getProductoId(), q, q.nombre(), base.getCuadranteManual() != null,
                    base.isProvisional(), base.esFuenteUnica(), c.getClaseAbc(), c.getClaseXyz()));
        }
        etiquetas.sort(java.util.Comparator.comparing(EtiquetaResponse::productoId));
        return etiquetas;
    }

    /**
     * Cuadrante efectivo de varios productos: el manual o el calculado; en una variante, el de su producto general.
     * Es el único lugar donde se decide, para que todas las pantallas coincidan.
     *
     * @param productoIds productos (los ajenos o sin clasificar no aparecen)
     * @return cuadrante efectivo por producto
     */
    @Transactional(readOnly = true)
    public Map<Long, Cuadrante> cuadrantesDe(Collection<Long> productoIds) {
        Map<Long, Cuadrante> mapa = new HashMap<>();
        if (productoIds.isEmpty()) {
            return mapa;
        }
        List<ClasificacionProducto> filas = repository.vigentesDe(productoIds);
        Map<Long, ClasificacionProducto> generales = generalesDe(filas);
        for (ClasificacionProducto c : filas) {
            Cuadrante q = efectivoDe(c, generales);
            if (q != null) {
                mapa.put(c.getProductoId(), q);
            }
        }
        return mapa;
    }

    /**
     * Clases ABC y XYZ vigentes de varios productos (las usa el reabastecimiento).
     *
     * @param productoIds productos
     * @return clases por producto (sin entrada si no está clasificado o es un producto general)
     */
    @Transactional(readOnly = true)
    public Map<Long, ClaseAbcXyz> clasesDe(Collection<Long> productoIds) {
        Map<Long, ClaseAbcXyz> mapa = new HashMap<>();
        if (productoIds.isEmpty()) {
            return mapa;
        }
        for (ClasificacionProducto c : repository.vigentesDe(productoIds)) {
            if (c.getClaseAbc() != null) {
                mapa.put(c.getProductoId(), new ClaseAbcXyz(c.getClaseAbc(), c.getClaseXyz()));
            }
        }
        return mapa;
    }

    /**
     * Riesgo de los proveedores habilitados con compras en los últimos 12 meses: probabilidad de falla (por sus
     * evaluaciones) por impacto de perderlos (por el cuadrante de lo que se les compra). Se calcula al pedirlo.
     *
     * @return proveedores de mayor a menor riesgo y, a igualdad, por razón social
     */
    @Transactional(readOnly = true)
    public List<ProveedorRiesgoResponse> proveedoresEnRiesgo() {
        LocalDate desde = LocalDate.now(reloj).minusDays(VENTANA_DIAS - 1L);
        List<ProveedorFila> proveedores = datos.riesgoProveedores(desde);
        Set<Long> productoIds = new HashSet<>();
        proveedores.forEach(p -> productoIds.addAll(p.productoIds()));
        Map<Long, Cuadrante> cuadrantes = cuadrantesDe(productoIds);
        List<ProveedorRiesgoResponse> respuesta = new ArrayList<>();
        for (ProveedorFila p : proveedores) {
            int probabilidad = MotorClasificacion.probabilidad(p.promedioEvaluacion());
            int impacto = MotorClasificacion.impactoProveedor(p.productoIds().stream().map(cuadrantes::get)
                    .filter(q -> q != null).toList());
            int riesgo = probabilidad * impacto;
            respuesta.add(new ProveedorRiesgoResponse(p.proveedorId(), p.razonSocial(), p.ordenes(),
                    p.promedioEvaluacion() == null ? null : p.promedioEvaluacion().setScale(2, RoundingMode.HALF_UP),
                    probabilidad, impacto, riesgo, MotorClasificacion.nivelRiesgo(riesgo)));
        }
        respuesta.sort(java.util.Comparator.comparingInt(ProveedorRiesgoResponse::riesgo).reversed()
                .thenComparing(ProveedorRiesgoResponse::razonSocial));
        return respuesta;
    }

    // ------------------------------------------------------------------------------------------ umbrales

    /** @return los umbrales de la empresa */
    @Transactional(readOnly = true)
    public UmbralesResponse umbrales() {
        return respuesta(empresaActual());
    }

    /**
     * Cambia los umbrales de la empresa. No recalcula: se aplican en el próximo recálculo.
     *
     * @param r umbrales nuevos
     * @return umbrales guardados
     * @throws ParametroInvalidoException ({@code UMBRAL_INVALIDO}) si algún valor sale de su rango
     */
    @Transactional
    public UmbralesResponse cambiarUmbrales(UmbralesRequest r) {
        BigDecimal impacto = r.impacto().setScale(2, RoundingMode.HALF_UP);
        BigDecimal riesgo = r.riesgo().setScale(2, RoundingMode.HALF_UP);
        BigDecimal x = r.xyzX().setScale(2, RoundingMode.HALF_UP);
        BigDecimal z = r.xyzZ().setScale(2, RoundingMode.HALF_UP);
        if (impacto.compareTo(BigDecimal.valueOf(50)) < 0 || impacto.compareTo(BigDecimal.valueOf(95)) > 0) {
            throw invalido("El umbral de impacto debe estar entre 50 y 95");
        }
        if (riesgo.compareTo(BigDecimal.ONE) < 0 || riesgo.compareTo(BigDecimal.valueOf(99)) > 0) {
            throw invalido("El umbral de riesgo debe estar entre 1 y 99");
        }
        if (x.signum() <= 0 || x.compareTo(z) >= 0 || z.compareTo(BigDecimal.valueOf(5)) > 0) {
            throw invalido("El límite X debe ser mayor que 0 y menor que el límite Z, y Z no puede pasar de 5");
        }
        for (int minimo : new int[] { r.minEstrategico(), r.minApalancado(), r.minCuelloBotella(),
            r.minRutinario() }) {
            if (minimo < 1 || minimo > 10) {
                throw invalido("Los proveedores mínimos deben estar entre 1 y 10");
            }
        }
        Empresa e = empresaActual();
        String antes = descripcion(e);
        e.setKraljicUmbralImpacto(impacto);
        e.setKraljicUmbralRiesgo(riesgo);
        e.setXyzUmbralX(x);
        e.setXyzUmbralZ(z);
        e.setMinProvEstrategico(r.minEstrategico());
        e.setMinProvApalancado(r.minApalancado());
        e.setMinProvCuelloBotella(r.minCuelloBotella());
        e.setMinProvRutinario(r.minRutinario());
        empresaRepository.save(e);
        auditoriaService.exito(AccionAuditoria.CLASIFICACION_UMBRALES, EntidadAuditada.EMPRESA, e.getId(),
                "antes=[" + antes + "], ahora=[" + descripcion(e) + "]");
        return respuesta(e);
    }

    /**
     * @param mensaje motivo
     * @return error 400 de umbral
     */
    private static ParametroInvalidoException invalido(String mensaje) {
        return new ParametroInvalidoException("UMBRAL_INVALIDO", mensaje);
    }

    /**
     * @param e empresa
     * @return los umbrales en una línea, para la auditoría
     */
    private static String descripcion(Empresa e) {
        return "impacto=" + e.getKraljicUmbralImpacto().toPlainString() + ", riesgo="
                + e.getKraljicUmbralRiesgo().toPlainString() + ", x=" + e.getXyzUmbralX().toPlainString() + ", z="
                + e.getXyzUmbralZ().toPlainString() + ", minimos=" + e.getMinProvEstrategico() + "/"
                + e.getMinProvApalancado() + "/" + e.getMinProvCuelloBotella() + "/" + e.getMinProvRutinario();
    }

    /**
     * @param e empresa
     * @return umbrales para la pantalla
     */
    private static UmbralesResponse respuesta(Empresa e) {
        return new UmbralesResponse(e.getKraljicUmbralImpacto(), e.getKraljicUmbralRiesgo(), e.getXyzUmbralX(),
                e.getXyzUmbralZ(), e.getMinProvEstrategico(), e.getMinProvApalancado(), e.getMinProvCuelloBotella(),
                e.getMinProvRutinario(), NOTA_UMBRALES);
    }

    /** @return la empresa de la sesión */
    private Empresa empresaActual() {
        Long id = EmpresaContexto.requerida();
        return empresaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Empresa", id));
    }

    /** @return los umbrales de la empresa de la sesión para el motor */
    private Umbrales umbralesActuales() {
        return umbralesDe(empresaActual());
    }

    /**
     * @param e empresa
     * @return umbrales para el motor
     */
    private static Umbrales umbralesDe(Empresa e) {
        return new Umbrales(e.getKraljicUmbralImpacto(), e.getKraljicUmbralRiesgo(), e.getXyzUmbralX(),
                e.getXyzUmbralZ(), e.getMinProvEstrategico(), e.getMinProvApalancado(), e.getMinProvCuelloBotella(),
                e.getMinProvRutinario());
    }

    // ------------------------------------------------------------------------------------------ ayudas

    /**
     * Las clasificaciones vigentes de los productos generales de las variantes dadas.
     *
     * @param filas clasificaciones (solo las variantes necesitan su general)
     * @return clasificación vigente del general por id del general
     */
    private Map<Long, ClasificacionProducto> generalesDe(Collection<ClasificacionProducto> filas) {
        Set<Long> ids = new HashSet<>();
        for (ClasificacionProducto c : filas) {
            if (c.getTipoUnidad() == TipoUnidad.VARIANTE && agrupadorIdDe(c) != null) {
                ids.add(agrupadorIdDe(c));
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.vigentesDe(ids).stream()
                .collect(Collectors.toMap(ClasificacionProducto::getProductoId, c -> c));
    }

    /**
     * @param c clasificación de una variante
     * @return id de su producto general, o {@code null}
     */
    private static Long agrupadorIdDe(ClasificacionProducto c) {
        Producto p = c.getProducto();
        return p == null || p.getAgrupador() == null ? null : p.getAgrupador().getId();
    }

    /**
     * @param c         clasificación
     * @param generales clasificaciones de los productos generales
     * @return el cuadrante efectivo; en una variante, el de su general
     */
    private static Cuadrante efectivoDe(ClasificacionProducto c, Map<Long, ClasificacionProducto> generales) {
        if (c.getTipoUnidad() != TipoUnidad.VARIANTE) {
            return c.cuadranteEfectivo();
        }
        ClasificacionProducto general = generales.get(agrupadorIdDe(c));
        return general == null ? null : general.cuadranteEfectivo();
    }

    /**
     * @param c         clasificación
     * @param cuadrante cuadrante efectivo
     * @param umbrales  umbrales de la empresa
     * @return fila para la pantalla
     */
    private static ClasificacionFila fila(ClasificacionProducto c, Cuadrante cuadrante, Umbrales umbrales) {
        boolean variante = c.getTipoUnidad() == TipoUnidad.VARIANTE;
        boolean bajoMeta = !variante && cuadrante != null && c.getProveedoresActivos() != null
                && c.getProveedoresActivos() < umbrales.minimoDe(cuadrante);
        Producto p = c.getProducto();
        return new ClasificacionFila(c.getProductoId(), p == null ? null : p.getCodigo(),
                p == null ? null : p.getNombre(), c.getTipoUnidad(), c.getCuadranteCalculado(),
                c.getCuadranteManual(), cuadrante, c.isProvisional(), c.getGasto12m(), c.getParticipacionGasto(),
                c.getCompras12m(), c.getProveedoresActivos(), c.getPlazoDias(), c.getCumplimiento(),
                c.getPuntajeRiesgo(), c.getClaseAbc(), c.getClaseXyz(), c.getValorSalidas12m(),
                c.getCoefVariacion(), !variante && c.esFuenteUnica(), bajoMeta, c.getCalculadoEn());
    }
}
