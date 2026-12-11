package com.proyecto.supply_core.security;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee de las migraciones V43, V44, V47, V48, V51, V52, V53, V55, V56, V57, V59, V61, V64, V65, V70 y V74 qué permisos recibe cada plantilla del sistema (spec 022). Lo usan las pruebas que no
 * tienen base de datos ({@code @WebMvcTest} y las de servicios con Mockito) para que el acceso sea el mismo que en
 * producción.
 */
public final class PermisosDeMigraciones {

    private static final String[] MIGRACIONES = { "/db/migration/V43__permisos_y_plantillas.sql",
        "/db/migration/V44__roles_propios_y_clave_corta.sql", "/db/migration/V47__caja_con_permisos.sql", "/db/migration/V48__dueno_cotiza.sql",
        "/db/migration/V51__cambio_pago_venta.sql", "/db/migration/V52__venta_sin_existencia.sql",
        "/db/migration/V53__domicilios.sql", "/db/migration/V55__solicitud_proveedor.sql",
        "/db/migration/V56__permiso_reporte_margen.sql", "/db/migration/V57__grupo_empresas.sql",
        "/db/migration/V59__pedido_interno_gestionar_dueno.sql",
        "/db/migration/V61__solicitudes_compras_dueno.sql",
        "/db/migration/V64__dueno_todos_los_permisos.sql",
        "/db/migration/V65__turno_operar_ajeno.sql", "/db/migration/V70__indicadores_compras.sql",
        "/db/migration/V74__clasificacion_productos.sql", "/db/migration/V78__proveedores_por_cuadrante.sql" };
    private static final Pattern PAR = Pattern.compile("\\('([A-Z_]+)', '([A-Z_]+)'\\)");
    private static final Pattern CODIGO_PERMISO = Pattern.compile("\\('([A-Z_]+)', '");
    private static Map<String, Set<String>> porRol;

    /** Clase de utilidades: no se instancia. */
    private PermisosDeMigraciones() {
    }

    /**
     * @return permisos por código de rol, tal como los siembran las migraciones
     */
    public static synchronized Map<String, Set<String>> porRol() {
        if (porRol == null) {
            Map<String, Set<String>> mapa = new HashMap<>();
            for (String migracion : MIGRACIONES) {
                String sql = leer(migracion);
                int desde = sql.indexOf("INSERT INTO rol_permiso");
                String pares = sql.substring(desde, sql.indexOf(");", desde));
                Matcher m = PAR.matcher(pares);
                while (m.find()) {
                    mapa.computeIfAbsent(m.group(1), k -> new HashSet<>()).add(m.group(2));
                }
            }
            // V44: Administrador = Dueño (antes de V64) sin editar los datos de la empresa
            Set<String> administrador = new HashSet<>(mapa.get("ADMIN_SISTEMA"));
            administrador.remove("EMPRESA_GESTIONAR");
            administrador.add("PRODUCTO_GESTIONAR"); // V64
            administrador.remove("TURNO_OPERAR_AJENO"); // V65: solo el Dueño (D29)
            mapa.put("ADMINISTRADOR", administrador);
            // V64 (D25): el Dueño tiene todos los permisos del catálogo, menos PORTAL_PROVEEDOR
            Set<String> catalogo = new HashSet<>();
            Matcher c = CODIGO_PERMISO.matcher(sqlDePermisos());
            while (c.find()) {
                catalogo.add(c.group(1));
            }
            catalogo.remove("PORTAL_PROVEEDOR");
            mapa.get("ADMIN_SISTEMA").addAll(catalogo);
            porRol = Map.copyOf(mapa);
        }
        return porRol;
    }

    /**
     * @return las sentencias {@code INSERT INTO permiso} de las migraciones (el catálogo de permisos)
     */
    private static String sqlDePermisos() {
        StringBuilder todo = new StringBuilder();
        for (String migracion : MIGRACIONES) {
            String sql = leer(migracion);
            int desde = sql.indexOf("INSERT INTO permiso ");
            while (desde >= 0) {
                int hasta = sql.indexOf(";", desde);
                todo.append(sql, desde, hasta).append('\n');
                desde = sql.indexOf("INSERT INTO permiso ", hasta);
            }
        }
        return todo.toString();
    }

    /**
     * @param roles   roles de la persona
     * @param permiso permiso pedido
     * @return {@code true} si alguno de sus roles lo da
     */
    public static boolean tiene(Set<String> roles, String permiso) {
        return roles.stream().anyMatch(r -> porRol().getOrDefault(r, Set.of()).contains(permiso));
    }

    /**
     * @param ruta recurso
     * @return contenido
     */
    private static String leer(String ruta) {
        try (InputStream in = PermisosDeMigraciones.class.getResourceAsStream(ruta)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + ruta, e);
        }
    }
}
