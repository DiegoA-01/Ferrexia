import { components } from './esquema';

/**
 * Nombres cortos para los tipos que genera `npm run api:tipos` desde el Swagger del backend.
 * Si el backend cambia un DTO, `esquema.ts` cambia y el compilador marca aquí y en cada pantalla qué ajustar.
 */
type S = components['schemas'];

/** Página que devuelve el backend en los listados ({@code PageResponse}). */
export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

/** Error que devuelve el backend ({@code ErrorResponse}). */
export interface ErrorApi {
  codigo: string;
  mensaje: string;
  detalles?: string[];
}

// Sesión y empresa
export type LoginResponse = S['LoginResponse'];
export type UsuarioSesion = S['UsuarioSesionResponse'];
export type Usuario = S['UsuarioResponse'];
export type UsuarioNuevo = S['UsuarioRequest'];
export type UsuarioCambios = S['UsuarioUpdateRequest'];
export type Rol = S['RolResponse'];
export type RolNuevo = S['RolRequest'];
export type Permiso = S['PermisoResponse'];
export type PermisoUsuario = S['PermisoUsuarioResponse'];
export type Empresa = S['EmpresaResponse'];
export type EmpresaCambios = S['EmpresaRequest'];
export type ModulosEmpresa = S['ModulosEmpresaResponse'];
export type Notificacion = S['NotificacionResponse'];
export type CentroCosto = S['CentroCostoResponse'];
export type Categoria = S['CategoriaResponse'];
export type UnidadMedida = S['UnidadMedidaResponse'];
export type Bodega = S['BodegaResponse'];

// Compras
export type SolicitudResumen = S['SolicitudResumenResponse'];
export type Solicitud = S['SolicitudResponse'];
export type Presupuesto = S['PresupuestoResponse'];
export type Politica = S['PoliticaAprobacionResponse'];
export type SolicitudNueva = S['SolicitudRequest'];
export type ProveedorElegido = S['ProveedorElegidoResponse'];
export type PasoRecorrido = S['PasoRecorridoResponse'];
export type RfqDatos = S['RfqDatosRequest'];
export type DecisionSolicitud = NonNullable<S['DecisionRequest']['decision']>;
export type RfqResumen = S['RfqResumenResponse'];
export type Rfq = S['RfqResponse'];
export type Analisis = S['AnalisisResponse'];
export type ResultadoAnalisis = S['Resultado'];
export type Cotizacion = S['CotizacionResponse'];
/** Spec 031: enlace para cotizar sin cuenta, visto por compras. */
export type EnlaceCotizacion = S['EnlaceResponse'];
/** Spec 051: aviso enviado (o por enviar a mano) a un proveedor. */
export type AvisoProveedor = S['AvisoProveedorResponse'];
/** Spec 031: lo que ve el proveedor al abrir su enlace. */
export type CotizacionPublica = S['CotizacionPublicaResponse'];
export type Adjudicacion = S['AdjudicacionResponse'];
export type Pesos = S['PesosResponse'];
export type Procesamiento = S['ProcesamientoResponse'];
export type CampoLeido = S['Campo'];
export type LineaDigitada = S['LineaCotizacionRequest'];
export type LineaCotizacion = S['CotizacionLinea'];
export type CorreoExportacion = S['CorreoExportacionResponse'];
export type ConfiguracionMfa = S['ConfiguracionMfaResponse'];
export type MensajeApi = S['MensajeResponse'];
export type ConfigNotificacion = S['ConfigNotificacionResponse'];
export type StockBodega = S['StockResponse'];
export type Rotacion = S['RotacionResponse'];
export type ItemRotacion = S['RotacionItem'];
export type ClaseRotacion = NonNullable<ItemRotacion['clase']>;
export type Despacho = S['DespachoResponse'];
export type DespachoLinea = S['DespachoLinea'];
export type DespachoResumen = S['DespachoResumenResponse'];
export type DespachoNuevo = S['DespachoRequest'];
export type LineaDespachoNueva = S['LineaDespachoRequest'];
export type PoliticaAplicable = S['PoliticaAplicableResponse'];
export type OfertaContrato = S['OfertaContratoResponse'];
export type OfertaContratoLinea = S['OfertaContratoLinea'];
export type EmitirDirecta = S['EmitirDirectaRequest'];
export type NuevaVersionOrden = S['NuevaVersionRequest'];
export type Delegacion = S['DelegacionResponse'];
export type DelegacionNueva = S['DelegacionRequest'];
export type DelegadoCandidato = S['DelegadoCandidato'];
export type PoliticaNueva = S['PoliticaAprobacionRequest'];
export type PresupuestoNuevo = S['PresupuestoRequest'];
export type Contrato = S['ContratoResponse'];
export type ContratoResumen = S['ContratoResumenResponse'];
export type ContratoNuevo = S['ContratoRequest'];
export type PrecioContrato = S['Precio'];
export type PrecioContratoNuevo = S['PrecioRequest'];
export type Evaluacion = S['EvaluacionResponse'];
export type ProveedorCambios = S['ActualizarProveedorRequest'];
export type PesoCriterio = S['Peso'];
export type RegistroAuditoria = S['AuditoriaResponse'];
export type RegistroProveedor = S['RegistroProveedorRequest'];
export type RegistroProveedorRespuesta = S['RegistroProveedorResponse'];
export type Movimiento = S['MovimientoResponse'];
export type MovimientoNuevo = S['MovimientoRequest'];
export type RegistroMovimiento = S['RegistroMovimientoResponse'];
export type TipoMovimiento = MovimientoNuevo['tipo'];
export type MovimientoLoteNuevo = S['MovimientoLoteRequest'];
export type RespuestaLote = S['MovimientoLoteResponse'];

// Órdenes, facturas, pagos y recepción
export type OrdenResumen = S['OrdenResumenResponse'];
export type Orden = S['OrdenResponse'];
export type OrdenLinea = S['OrdenLinea'];
export type Factura = S['FacturaResponse'];
export type FacturaNueva = S['RegistrarFacturaRequest'];
export type PagosOrden = S['PagosOrdenResponse'];
export type Pago = S['PagoResponse'];
export type RegistrarPago = S['RegistrarPagoRequest'];
export type ResumenRecepcion = S['ResumenRecepcionResponse'];
export type AvanceRecepcion = S['Avance'];
export type Recepcion = S['RecepcionResponse'];
export type LineaRecepcion = S['LineaRecepcionResponse'];
export type RegistrarRecepcion = S['RegistrarRecepcionRequest'];
export type MotivoRechazo = NonNullable<S['LineaRecepcionRequest']['motivoRechazo']>;

// Inventario y reportes
export type Producto = S['ProductoResponse'];
export type ProductoNuevo = S['ProductoRequest'];
/** Spec 029: pagos nuevos de una factura, motivo y autorización. */
export type CambiarPago = S['CambiarPagoRequest'];
/** Spec 049: reporte de ventas anuladas (por fecha de anulación), con sus filas, totales y anulaciones por persona. */
export type AnulacionesReporte = S['AnulacionesReporte'];
export type AnulacionFila = S['AnulacionFila'];
export type AnulacionPorPersona = S['AnulacionPorPersona'];
export type AnulacionOpcion = S['AnulacionOpcion'];
/** Spec 030: una venta sin existencia con su faltante pendiente. */
export type VentaSinExistencia = S['VentaSinExistenciaFila'];
/** Spec 032: domicilios. */
export type Domicilio = S['DomicilioResponse'];
export type EstadoDomicilio = NonNullable<S['DomicilioResponse']['estado']>;
export type EnvioDomicilio = S['EnvioDomicilioResponse'];
export type Domiciliario = S['DomiciliarioResponse'];
/** Spec 028: atributo de un producto con variantes (Medida, Color...) con sus valores. */
export type AtributoVariante = S['AtributoVariante'];
export type VarianteNueva = S['VarianteNuevaRequest'];
export type ProductoConVariantes = S['ProductoConVariantesRequest'];
export type CambioVariantes = S['CambioVariantesRequest'];
export type Variantes = S['VariantesResponse'];
export type InventarioResumen = S['InventarioResumen'];
export type InventarioItem = S['InventarioItem'];
export type SugerenciaReorden = S['SugerenciaReorden'];
export type Reabastecimiento = S['ReabastecimientoResponse'];
export type ItemReabastecimiento = S['ReabastecimientoItem'];
export type Cronograma = S['CronogramaResponse'];
export type MesCronograma = S['MesCronograma'];
export type CompraPrevista = S['CompraPrevista'];
export type ContratoPorVencer = S['ContratoPorVencer'];
export type EstadoReabastecimiento = NonNullable<ItemReabastecimiento['estado']>;
export type Tablero = S['TableroResponse'];
export type ResumenSede = S['ResumenSede'];
export type PedidoInterno = S['PedidoInternoResponse'];
export type LineaPedido = S['LineaPedidoInternoResponse'];
export type EstadoPedidoInterno = NonNullable<PedidoInterno['estado']>;
export type Precios = S['PreciosResponse'];
export type PrecioFila = S['PrecioFila'];
export type ListaPrecio = S['ListaPrecioResponse'];
export type TarifaImpuesto = S['TarifaImpuestoResponse'];
export type HistorialPrecio = S['HistorialPrecio'];
export type PrecioUnidad = S['PrecioUnidad'];
export type CargaPrecios = S['CargaPreciosResponse'];
export type ProductoParaVender = S['ProductoParaVender'];
export type CategoriaParaVender = S['CategoriaParaVender'];
export type Cliente = S['ClienteResponse'];
export type ClienteRequest = S['ClienteRequest'];
export type TipoDocumento = ClienteRequest['tipoDocumento'];
export type Caja = S['CajaResponse'];
export type CajaRequest = S['CajaRequest'];
export type ConfiguracionCaja = S['ConfiguracionCaja'];
export type Turno = S['TurnoResponse'];
/** Caja con turno abierto, para quien opera turnos de otros (spec 048). */
export type TurnoAbierto = S['TurnoAbiertoResponse'];
export type EstadoTurno = NonNullable<Turno['estado']>;
export type MovimientoCaja = S['MovimientoCajaResponse'];
export type MedioPago = NonNullable<MovimientoCaja['medioPago']>;
export type CategoriaMovimientoCaja = S['CategoriaMovimientoCajaResponse'];
export type TipoCategoriaMovimiento = NonNullable<CategoriaMovimientoCaja['tipo']>;
export type EsperadoTurno = S['EsperadoTurnoResponse'];
export type ConteoDenominacion = S['ConteoDenominacion'];
/** Semáforo del prearqueo (spec 066): solo "cuadra" o "no cuadra" por medio, sin ningún monto. */
export type SemaforoArqueo = S['SemaforoArqueoResponse'];
export type MedioSemaforo = S['MedioSemaforo'];
export type ResultadoMedio = NonNullable<MedioSemaforo['resultado']>;
/** Los intentos de conteo, el esperado y los soportes de un turno (spec 066). */
export type ArqueoDetalle = S['ArqueoDetalleResponse'];
export type IntentoArqueo = S['IntentoArqueo'];
export type OrigenArqueo = NonNullable<IntentoArqueo['origen']>;
export type SoporteArqueo = S['SoporteArqueo'];
/** Persona asignada a una caja (spec 025). */
export interface UsuarioCaja { usuarioId?: number; nombre?: string; }
export type TipoDenominacion = ConteoDenominacion['tipo'];
export type AccionAutorizada = 'ANULAR_VENTA' | 'DESCUENTO' | 'PRECIO_BAJO_MINIMO' | 'DEVOLUCION' | 'RETIRO' | 'GASTO' | 'INGRESO' | 'CAMBIAR_PAGO';
export type Autorizacion = S['AutorizacionResponse'];
export type LineaVentaRequest = S['LineaVentaRequest'];
export type PagoVentaRequest = S['PagoVentaRequest'];
export type MedioPagoVenta = PagoVentaRequest['medio'];
export type VentaRequest = S['VentaRequest'];
export type Venta = S['VentaResponse'];
export type EstadoVenta = NonNullable<Venta['estado']>;
export type VentaResumen = S['VentaResumen'];
export type CotizacionVenta = S['CotizacionVenta'];
export type LineaCotizada = S['LineaCotizada'];
export type Tiquete = S['TiqueteResponse'];
export type PedidoVenta = S['PedidoVentaResponse'];
export type PedidoVentaRequest = S['PedidoVentaRequest'];
export type EstadoPedidoVenta = NonNullable<PedidoVenta['estado']>;
export type LimiteDescuento = S['LimiteDescuento'];
export type DevolucionRequest = S['DevolucionRequest'];
export type Devolucion = S['DevolucionResponse'];
export type FormaReembolso = DevolucionRequest['formaReembolso'];
export type EstadoProductoDevuelto = NonNullable<S['DevolucionLineaRequest']['estadoProducto']>;
export type ResumenCartera = S['ResumenCartera'];
export type ClienteCartera = S['ClienteCartera'];
export type VentaReporte = S['VentaReporte'];
export type FilaVentaReporte = S['FilaVentaReporte'];
export type AgrupacionVenta = NonNullable<S['VentaReporte']['agrupar']> | 'TIPO_SERVICIO';
export type CajaReporte = S['CajaReporte'];
export type VentasTurnoReporte = S['VentasTurnoReporte'];
export type VentasTurno = S['VentasTurno'];
export type Cuadre = S['CuadreResponse'];
export type TableroVentas = S['TableroVentas'];
/** Resumen de ventas del tablero por periodo (spec 040). */
export type TableroVentasResumen = S['TableroVentasResumen'];
/** Un punto de la gráfica del tablero (hora o día). */
export type PuntoVentas = S['Punto'];
/** Ventas netas de un medio de pago en el tablero. */
export type MedioVentas = S['Medio'];
export type PeriodoTablero = NonNullable<TableroVentasResumen['periodo']>;
export type DetalleCartera = S['DetalleCartera'];
export type CuentaPorCobrar = S['CuentaResponse'];
export type Abono = S['AbonoResponse'];
export type CatalogoItem = S['CatalogoItemResponse'];
export type EstadoEquivalencia = NonNullable<CatalogoItem['estadoEquivalencia']>;
export type PortalCatalogoItem = S['PortalCatalogoItem'];
export type CargaCatalogo = S['CargaCatalogoResponse'];
export type Oportunidad = S['Oportunidad'];
export type ProductoEnSede = S['ProductoSedeResponse'];
export type CargaMasiva = S['CargaMasivaResponse'];
export type Gasto = S['GastoResponse'];
export type GastoItem = S['GastoItem'];
export type ProveedorRanking = S['ProveedorRanking'];
export type EstadoCuenta = S['EstadoCuentaResponse'];
export type Proveedor = S['ProveedorResponse'];

// Plataforma
export type EmpresaPlataforma = S['EmpresaPlataformaResponse'];
export type EmpresaDetalle = S['EmpresaDetalleResponse'];
export type EmpresaCrear = S['EmpresaCrearRequest'];
// Spec 060: datos de la empresa, prueba, clave del administrador y sedes del cliente
export type EmpresaEditar = S['EditarEmpresa'];
export type PruebaAjuste = S['AjustarPrueba'];
export type AdminRestablecer = S['RestablecerAdmin'];
export type AdminEmpresa = S['Administrador'];
export type GrupoDeEmpresa = S['GrupoDeEmpresa'];
export type SedeDelGrupo = S['SedeDelGrupo'];
export type SedeNueva = S['SedeNueva'];
export type DuenoResumen = S['DuenoResumen'];
export type RestablecerDueno = S['RestablecerDueno'];
export type SedeAgregada = S['SedeAgregadaResponse'];
export type DesafioMfa = S['DesafioMfaResponse'];
export type SesionPlataforma = S['SesionPlataformaResponse'];
export type Plan = S['Respuesta'];
export type PlanNuevo = S['Crear'];
export type PlanCambios = S['Editar'];
export type ModuloPlataforma = S['ModuloRespuesta'];
export type AuditoriaPlataforma = S['AuditoriaPlataformaResponse'];
export type EstadoSuscripcion = NonNullable<S['ModulosEmpresaResponse']['estado']>;
// Spec 061: pagos de la suscripción, vencimiento y situación (todo lo calcula el servidor)
export type PagoSuscripcion = S['PagoSuscripcionResponse'];
export type PagoSuscripcionNuevo = S['PagoNuevo'];
export type EstadoPagoSuscripcion = NonNullable<PagoSuscripcion['estado']>;
export type MetodoPagoSuscripcion = NonNullable<PagoSuscripcion['metodo']>;
export type VistaPreviaPago = S['VistaPrevia'];
export type ResumenPagosSuscripcion = S['ResumenPagos'];
export type SuscripcionEmpresa = S['SuscripcionResponse'];
export type SituacionSuscripcion = NonNullable<SuscripcionEmpresa['situacion']>;
export type VencimientoFijar = S['FijarVencimiento'];

// Grupo de empresas (spec 035)
export type GrupoPlataforma = S['GrupoResponse'];
export type SuperAdmin = S['SuperAdminResponse'];
export type SuperAdminNuevo = S['SuperAdminCrearRequest'];
export type GrupoRenombrar = S['GrupoRenombrarRequest'];
// Spec 065: un solo dueño; sedes que ofrece al ingresar o al cambiar
export type SedeDueno = S['SedeDuenoResponse'];
export type EleccionSede = S['EleccionSedeResponse'];
export type TableroGrupo = S['TableroGrupoResponse'];
export type TableroEmpresaGrupo = S['TableroEmpresaResponse'];
export type DestinoTraslado = S['DestinoResponse'];
export type TrasladoResumen = S['TrasladoResumenResponse'];
export type TrasladoDetalle = S['TrasladoDetalleResponse'];
export type TrasladoLinea = S['LineaTrasladoResponse'];
export type TrasladoEnvio = S['EnviarTrasladoRequest'];
export type TrasladoRecepcion = S['RecibirTrasladoRequest'];

// Portal del proveedor
export type RfqPortal = S['RfqPortalResponse'];
export type CotizacionNueva = S['CotizacionRequest'];

// ------------------------------------------------------------ informe de compras (V25)
/** Cifras del periodo del informe de compras (las suma el backend). */
export interface InformeResumen {
  solicitudes: number; montoSolicitado: number; solicitudesPorEstado: Record<string, number>;
  rfqs: number; cotizacionesRecibidas: number; adjudicaciones: number; adjudicacionesFueraDeRecomendacion: number; montoAdjudicado: number;
}
/** Producto pedido y su cuenta: cantidad (en la unidad del producto) x costo de referencia, calculada por el backend. */
export interface InformeLinea { codigo: string; producto: string; cantidad: number; unidad: string; cantidadEnUnidadProducto?: number | null; unidadProducto: string; costoReferencia?: number | null; subtotal?: number | null; }
export interface InformeSolicitud {
  consecutivo: string; solicitante: string; centroCosto: string; estado: string; montoEstimado?: number | null; montoIncompleto: boolean; motivo?: string | null; enviadoEn?: string;
  /** Vienen desde que el informe trae el detalle; los informes enviados antes no los tienen. */
  lineas?: InformeLinea[] | null; montoCalculado?: number | null; cuadra?: boolean | null;
}
export interface InformeRfq { consecutivo: string; solicitud: string; estado: string; invitados: number; cotizaciones: number; fechaLimite?: string; }
export interface InformeCotizacion { rfq: string; proveedor: string; estado: string; total?: number | null; plazoEntregaDias?: number | null; enviadoEn?: string; }
export interface InformeAdjudicacion { rfq: string; proveedor: string; montoTotal: number; sigueRecomendacion: boolean; justificacion?: string | null; estado: string; decididoEn?: string; }
/** Foto fija del periodo que arma el backend. */
export interface InformeContenido {
  desde: string; hasta: string; generadoEn: string; resumen: InformeResumen;
  solicitudes: InformeSolicitud[]; rfqs: InformeRfq[]; cotizaciones: InformeCotizacion[]; adjudicaciones: InformeAdjudicacion[];
  gasto: Gasto; recortado: boolean;
}
/** Informe de compras: lo pide el dueño (PEDIDO) y lo envía compras (ENVIADO). */
export interface InformeCompras {
  id: number; estado: 'PEDIDO' | 'ENVIADO'; desde: string; hasta: string; mensajePedido?: string | null;
  pedidoPor?: string | null; pedidoEn?: string | null; enviadoPor?: string | null; enviadoEn?: string | null; leidoEn?: string | null;
  analisis?: string | null; contenido?: InformeContenido | null;
}

/** Spec 045: presentación de un producto (caja, bolsa, paquete) con su valor por unidad calculado en el servidor. */
export type Presentacion = S['PresentacionResponse'];
export type PresentacionNueva = S['PresentacionRequest'];
export type PresentacionParaVender = S['PresentacionParaVender'];

// ------------------------------------------------------------ indicadores de compras (spec 057, V70)
/** Semáforo de un indicador frente a su meta. */
export type Semaforo = 'VERDE' | 'AMARILLO' | 'ROJO';
/** Un indicador de compras en un mes: valor, mes anterior, meta y semáforo (todo lo calcula el backend). */
export interface IndicadorComprasFila {
  indicador: string; nombre: string; unidad: string; mayorEsMejor: boolean;
  valor?: number | null; secundario?: number | null; casos: number; valorAnterior?: number | null; meta: number;
  semaforo?: Semaforo | null;
}
export interface IndicadoresCompras { mes: string; indicadores: IndicadorComprasFila[]; }
/** Orden, línea o factura que explica un indicador. */
export interface IndicadorDetalleFila { referencia: string; proveedor: string; descripcion: string; valor?: number | null; cumple?: boolean | null; }
/** Meta vigente de un indicador ({@code propia} = la puso la empresa). */
export interface MetaCompras { indicador: string; nombre: string; unidad: string; mayorEsMejor: boolean; valorMeta: number; propia: boolean; vigenteDesde?: string | null; }
/** Orden que pasó su fecha de entrega sin recibirse completa. */
export interface EntregaAtrasada { ordenId: number; consecutivo: string; proveedor: string; estado: string; fechaEsperada: string; diasAtraso: number; }
/** Factura con saldo en el calendario de pagos. */
export interface FacturaPorPagar { numero: string; orden: string; proveedor: string; fechaFactura: string; plazoDias: number; vence: string; total: number; saldo: number; vencida: boolean; }
export interface SemanaPagos { inicio: string; total: number; facturas: FacturaPorPagar[]; }
export interface CalendarioPagos { totalPendiente: number; totalVencido: number; semanas: SemanaPagos[]; }

// ------------------------------------------------------------ clasificación de productos (spec 058, V74)
/** Cuadrante de la matriz de Kraljic. */
export type Cuadrante = 'ESTRATEGICO' | 'APALANCADO' | 'CUELLO_BOTELLA' | 'RUTINARIO';
/** Si la fila es un producto suelto, un agrupador o una variante. */
export type TipoUnidad = 'SIMPLE' | 'AGRUPADOR' | 'VARIANTE';
/** Una unidad clasificada (todo lo calcula el backend). */
export interface ClasificacionFila {
  productoId: number; codigo: string; nombre: string; tipoUnidad: TipoUnidad;
  cuadranteCalculado: Cuadrante; cuadranteManual?: Cuadrante | null; cuadrante: Cuadrante; provisional: boolean;
  gasto12m: number; participacionGasto: number; compras12m: number; proveedoresActivos: number; plazoDias: number;
  cumplimiento?: number | null; puntajeRiesgo: number; claseAbc?: string | null; claseXyz?: string | null;
  valorSalidas12m?: number | null; coefVariacion?: number | null; fuenteUnica: boolean; bajoMeta: boolean; calculadoEn: string;
}
export interface FactorRiesgo { codigo: string; nombre: string; dato: string; puntos: number; }
export interface VersionClasificacion {
  calculadoEn: string; cuadranteCalculado: Cuadrante; cuadranteManual?: Cuadrante | null; cuadrante: Cuadrante;
  claseAbc?: string | null; claseXyz?: string | null; puntajeRiesgo: number; vigente: boolean; usuarioId?: number | null;
}
export interface ProveedorCategoria { proveedorId: number; razonSocial: string; }
/** Detalle de una unidad: factores del riesgo, historial y proveedores activos de su categoría. */
export interface ClasificacionDetalle {
  fila: ClasificacionFila; agrupadorId?: number | null; sinSustituto: boolean; justificacionManual?: string | null;
  manualEn?: string | null; manualUsuarioId?: number | null; objetivo: string; estrategia: string; accion: string;
  factores: FactorRiesgo[]; historia: VersionClasificacion[]; proveedores: ProveedorCategoria[];
}
export interface CuadranteResumen {
  cuadrante: Cuadrante; nombre: string; objetivo: string; estrategia: string; accion: string; productos: number;
  gasto: number; fuentesUnicas: number; bajoMeta: number; minimoProveedores: number;
}
export interface MatrizClasificacion {
  calculadoEn?: string | null; unidades: number; provisionales: number; faltanCompras: boolean; cuadrantes: CuadranteResumen[];
}
export interface EtiquetaCuadrante {
  productoId: number; cuadrante: Cuadrante; nombre: string; manual: boolean; provisional: boolean; fuenteUnica: boolean;
  claseAbc?: string | null; claseXyz?: string | null;
}
export interface RecalculoClasificacion {
  unidades: number; porCuadrante: Record<string, number>; fuentesUnicas: number; nuevasFuentes: number; duracionMs: number;
}
export interface UmbralesClasificacion {
  impacto: number; riesgo: number; xyzX: number; xyzZ: number;
  minEstrategico: number; minApalancado: number; minCuelloBotella: number; minRutinario: number; nota?: string | null;
}
export type UmbralesNuevos = Omit<UmbralesClasificacion, 'nota'>;
export interface ProveedorRiesgo {
  proveedorId: number; razonSocial: string; ordenes: number; promedioEvaluacion?: number | null;
  probabilidad: number; impacto: number; riesgo: number; nivel: string;
}

// ------------------------------------------------------------ proveedores por cuadrante (spec 059, V78)
/** Percepción del proveedor en la revisión (solo estratégicos y cuellos de botella). */
export type PercepcionProveedor = 'NUCLEO' | 'DESARROLLO' | 'EXPLOTAR' | 'MOLESTIA';
/** Estado de un plan de mejora. */
export type EstadoPlanMejora = 'ABIERTO' | 'EN_CURSO' | 'CUMPLIDO' | 'INCUMPLIDO';
export type PesosIndicadores = S['PesosIndicadores'];
export type PesosCalificacion = S['PesosCalificacionResponse'];
export type PesosVigentes = S['PesosVigentesResponse'];
export type PeriodoProveedor = S['PeriodoProveedorResponse'];
export type PlanMejora = S['PlanMejoraResponse'];
/** Reemplazo total: el responsable en {@code null} lo quita. */
export type PlanMejoraCambios = Omit<S['PlanMejoraActualizarRequest'], 'responsableUsuarioId'> & { responsableUsuarioId?: number | null };
export type RevisionProveedor = S['RevisionResponse'];
export type ProcesoPeriodo = S['ProcesoPeriodoResponse'];
/** Una fila del calendario de evaluaciones (la fecha de la próxima revisión la calcula el servidor). */
export type EvaluacionPendiente = S['CalendarioEvaluacionResponse'];
export type Negociacion = S['NegociacionResponse'];
export type LineaNegociacion = S['LineaNegociacion'];
export type ItemChecklist = S['ItemChecklist'];
export type ItemPlantilla = S['PlantillaItemResponse'];
export type ItemPlantillaNuevo = S['PlantillaItemRequest'];
export type PrecioLineaNuevo = S['PrecioLineaRequest'];
