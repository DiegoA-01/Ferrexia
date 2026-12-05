"""Siembra una empresa de demostración en el stack de Docker, usando solo la API pública (como un navegador).

Uso (con el stack arriba y un .env en la raíz):
    py scripts/sembrar_demo.py
    py scripts/sembrar_demo.py --historia

Con --historia (spec 058, D52 a y D53 a) las salidas de los productos se crean en varios movimientos por la API; se
crean además 3 proveedores por categoría, 4 contratos y 26 órdenes directas recibidas y cerradas (todo por la API,
una orden a la vez); y al final unos UPDATE a la base de Docker solo mueven fechas hacia atrás (solicitudes,
aprobaciones, órdenes, recepciones, evaluaciones y movimientos de la empresa de la demo) para repartirlas en las 52
semanas anteriores con un patrón fijo por producto: parejo (una salida por semana, da X) o con picos (cuatro
semanas, da Z). No inserta filas ni toca cantidades ni dinero. Sirve para ver la clasificación ABC-XYZ y la matriz
de Kraljic con "Recalcular ahora". Para la spec 057 también registra la factura de cada orden y paga cuatro de cada
cinco (fechas de pago entre 20 y 45 días), deja una de cada cuatro recepciones tarde y una orden aceptada sin llegar,
atrasada 4 días: así los indicadores de compras, el calendario de pagos y las entregas atrasadas tienen datos. SOLO para la base de Docker de la demostración: mueve fechas reales de la empresa.

Crea, con contraseñas aleatorias fuertes: la empresa, su administrador, un jefe de compras, un jefe de bodega,
un bodeguero, un solicitante, un aprobador, un comprador, tesorería, un auditor y un proveedor sin cuenta, más
sede, centro de costo, bodega, productos con existencias y políticas de aprobación.

Las claves y los secretos de la app autenticadora se guardan en `credenciales-docker.local.txt` (ignorado por git).
Solo usa la biblioteca estándar de Python 3.
"""
import base64, hashlib, hmac, json, secrets, string, struct, subprocess, sys, time, urllib.error, urllib.request
from datetime import date, timedelta
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
SALIDA = RAIZ / 'credenciales-docker.local.txt'
SALIDA_JSON = RAIZ / 'credenciales-docker.local.json'
ENV = dict(l.split('=', 1) for l in (RAIZ / '.env').read_text(encoding='utf-8').splitlines() if '=' in l and not l.startswith('#'))
BASE = ENV.get('PUBLIC_URL', 'http://localhost:' + ENV.get('WEB_PORT', '8088')).rstrip('/')
HISTORIA = '--historia' in sys.argv
NIT_DEMO = '901234567'

# Patrón de salidas de cada producto con --historia (spec 058): parejo = una salida por semana (X); picos = cuatro
# semanas (Z). Los demás productos quedan con sus salidas sueltas.
PAREJOS = ('CEM-50', 'GUA-01')
PICOS = ('TOR-01', 'CAB-12', 'BRK-20', 'LAM-09')
# Con --historia (D53 a): productos de un solo proveedor y sin sustituto, con plazo de 20 días (riesgo de proveedor alto)
SIN_SUSTITUTO = ('BRK-20', 'CAB-12')
# Contratos de la demo: número, días de vigencia hacia adelante, productos (precio = costo del producto, en los cuatro)
CONTRATOS = (('CT-DEMO-ELE', 40, ('CAB-12', 'BRK-20', 'LAM-09')),
             ('CT-DEMO-1', 75, ('CEM-50', 'TOR-01', 'GUA-01', 'PIN-20', 'BRO-03')),
             ('CT-DEMO-2', 130, ('CEM-50', 'TOR-01', 'GUA-01', 'PIN-20', 'BRO-03')),
             ('CT-DEMO-3', 170, ('CEM-50', 'TOR-01', 'GUA-01', 'PIN-20', 'BRO-03')))
# 26 órdenes directas: producto, cantidad y contrato de cada una, en el orden en que se hacen
ORDENES = ([('CEM-50', 100, c) for c in ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3', 'CT-DEMO-1')]
           + [('BRK-20', 150, 'CT-DEMO-ELE')] * 4
           + [('PIN-20', 2, c) for c in ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3')]
           + [('CAB-12', 100, 'CT-DEMO-ELE')] * 3
           + [('TOR-01', 50, c) for c in ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3')]
           + [('GUA-01', 20, c) for c in ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3')]
           + [('LAM-09', 20, 'CT-DEMO-ELE')] * 3
           + [('BRO-03', 10, c) for c in ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3')])
# Proveedores nuevos (cada uno con Construcción, Herramientas y Pintura): razón social, NIT, correo
PROVEEDORES_NUEVOS = (('Distribuciones Andina S.A.S.', '900111222-1', 'ventas@andina.local'),
                      ('Suministros del Valle Ltda.', '900333444-2', 'ventas@delvalle.local'),
                      ('Comercial Montecarlo S.A.S.', '900555666-3', 'ventas@montecarlo.local'))


def clave():
    """Contraseña aleatoria de 16 caracteres con letras y números."""
    alfabeto = string.ascii_letters + string.digits
    while True:
        c = ''.join(secrets.choice(alfabeto) for _ in range(16))
        if any(x.isalpha() for x in c) and any(x.isdigit() for x in c):
            return c


def totp(secreto):
    k = base64.b32decode(secreto.upper() + '=' * (-len(secreto) % 8))
    h = hmac.new(k, struct.pack('>Q', int(time.time()) // 30), hashlib.sha1).digest()
    o = h[-1] & 15
    return f'{(struct.unpack(">I", h[o:o + 4])[0] & 0x7fffffff) % 1000000:06d}'


def llamar(metodo, ruta, cuerpo=None, token=None):
    cab = {'Content-Type': 'application/json'}
    if token:
        cab['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(BASE + ruta, data=json.dumps(cuerpo).encode() if cuerpo is not None else None, headers=cab, method=metodo)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            b = r.read()
            return r.status, json.loads(b) if b else None
    except urllib.error.HTTPError as e:
        b = e.read()
        try:
            return e.code, json.loads(b)
        except Exception:
            return e.code, b


def exigir(paso, respuesta, validos=(200, 201, 204)):
    s, d = respuesta
    if s not in validos:
        sys.exit(f'FALLA en "{paso}": HTTP {s} {str(d)[:300]}')
    print('OK  ', paso)
    return d


def entrar_con_mfa(ruta_login, ruta_mfa, cuerpo, campo_desafio, secreto_conocido=None):
    """Login + segundo factor. Devuelve (token, secreto vinculado o None)."""
    d = exigir('login ' + ruta_login, llamar('POST', ruta_login, cuerpo))
    secreto = d.get('secretoMfa') or secreto_conocido
    d = exigir('segundo factor ' + ruta_mfa, llamar('POST', ruta_mfa, {'desafio' if campo_desafio == 'desafio' else 'desafio': d[campo_desafio], 'codigo': totp(secreto)}))
    return d['token'], secreto


def main():
    if SALIDA.exists():
        sys.exit(f'Ya existe {SALIDA.name}: la demo ya se sembró. Para repetir, haz "docker compose down -v", levanta de nuevo y borra ese archivo.')
    # Spec 054: sin las claves de Turnstile el perfil prod rechaza las cotizaciones por enlace (ANTIBOT_NO_CONFIGURADO)
    if not ENV.get('TURNSTILE_SITE_KEY', '').strip() or not ENV.get('TURNSTILE_SECRET', '').strip():
        sys.exit('Faltan las claves de Turnstile en .env: sin ellas los proveedores no pueden enviar cotizaciones por enlace.\n'
                 'Para pruebas agrega estas dos líneas (claves de prueba de Cloudflare, siempre pasan) y reinicia la API\n'
                 'con "docker compose up -d api":\n'
                 '  TURNSTILE_SITE_KEY=1x00000000000000000000AA\n'
                 '  TURNSTILE_SECRET=1x0000000000000000000000000000000AA\n'
                 'En producción usa las claves reales de dash.cloudflare.com > Turnstile.')

    # 1. Dueño del software
    correo_dueno, clave_dueno = ENV['PLATAFORMA_ADMIN_CORREO'], ENV['PLATAFORMA_ADMIN_PASSWORD']
    tok_dueno, secreto_dueno = entrar_con_mfa('/api/plataforma/auth/login', '/api/plataforma/auth/mfa',
                                              {'correo': correo_dueno, 'password': clave_dueno}, 'desafio')

    # 2. Empresa cliente con su administrador
    admin_correo, admin_clave = 'admin@ferreteriademo.local', clave()
    exigir('crear empresa', llamar('POST', '/api/plataforma/empresas', {
        'razonSocial': 'Ferretería Demo S.A.S.', 'nit': '901234567',
        'planCodigo': 'EMPRESARIAL', 'estadoInicial': 'ACTIVA',
        'adminNombre': 'Dueño Ferretería', 'adminCorreo': admin_correo, 'adminPassword': admin_clave}, tok_dueno))
    tok_admin, secreto_admin = entrar_con_mfa('/api/auth/login', '/api/auth/mfa',
                                              {'correo': admin_correo, 'password': admin_clave}, 'desafioMfa')

    # El dueño de la ferretería solo administra (ADMIN_SISTEMA): no recibe avisos de RFQ, cotizaciones ni proveedores.
    # Pide y lee el informe de compras, y aprueba solo las solicitudes que hace el propio jefe de compras.

    # 3. Estructura de la empresa
    sede = exigir('sede', llamar('POST', '/api/sedes', {'nombre': 'Sede principal', 'direccion': 'Calle 10 # 20-30'}, tok_admin))
    cc = exigir('centro de costo', llamar('POST', '/api/centros-costo', {'codigo': 'OBRAS', 'nombre': 'Obras y mantenimiento'}, tok_admin))
    bodega = exigir('bodega', llamar('POST', '/api/bodegas', {'nombre': 'Bodega principal', 'direccion': 'Sede principal', 'sedeId': sede['id']}, tok_admin))
    # Spec 053: el dueño se crea con la empresa, antes que el centro de costo; sin él no puede hacer solicitudes
    yo = exigir('sesión del dueño', llamar('GET', '/api/auth/me', None, tok_admin))
    exigir('centro de costo del dueño', llamar('PUT', f"/api/usuarios/{yo['id']}", {
        'nombreCompleto': yo['nombre'], 'correo': yo['correo'], 'roles': sorted(yo['roles']), 'centroCostoId': cc['id']}, tok_admin))

    # 4. Usuarios por rol
    cuentas = [
        # Flujo de la ferretería: el bodeguero pide lo que falta, el jefe de compras lo aprueba y lanza la RFQ.
        # El jefe de compras también pide; como aprueba con ese rol, lo suyo lo aprueba el dueño, nunca él mismo.
        ('Jefe de compras', 'jefe.compras@ferreteriademo.local', ['ADMIN_COMPRAS', 'COMPRADOR', 'SOLICITANTE']),
        ('Jefe de bodega', 'jefe.bodega@ferreteriademo.local', ['ALMACENISTA', 'AUDITOR']),
        ('Bodeguero', 'bodeguero@ferreteriademo.local', ['ALMACENISTA', 'SOLICITANTE']),
        ('Solicitante', 'solicitante@ferreteriademo.local', ['SOLICITANTE']),
        ('Aprobador', 'aprobador@ferreteriademo.local', ['APROBADOR']),
        ('Comprador', 'comprador@ferreteriademo.local', ['COMPRADOR']),
        ('Tesorería', 'tesoreria@ferreteriademo.local', ['ADMINISTRATIVO']),
        ('Auditor', 'auditor@ferreteriademo.local', ['AUDITOR']),
        # Ventas (spec 001): el cajero cobra, el vendedor atiende y el supervisor autoriza con su PIN
        ('Cajero', 'cajero@ferreteriademo.local', ['CAJERO']),
        ('Vendedor', 'vendedor@ferreteriademo.local', ['VENDEDOR']),
        ('Supervisor ventas', 'supervisor.ventas@ferreteriademo.local', ['SUPERVISOR_VENTAS']),
    ]
    claves = {}
    for nombre, correo, roles in cuentas:
        claves[correo] = clave()
        exigir('usuario ' + correo, llamar('POST', '/api/usuarios', {
            'nombreCompleto': nombre, 'correo': correo, 'password': claves[correo], 'roles': roles, 'centroCostoId': cc['id']}, tok_admin))

    def sesion(correo):
        d = exigir('login ' + correo, llamar('POST', '/api/auth/login', {'correo': correo, 'password': claves[correo]}))
        return d['token']

    # 5. Catálogo y existencias: el jefe de compras crea productos, el bodeguero mete el stock inicial
    tok_compras = sesion('jefe.compras@ferreteriademo.local')
    tok_bodega = sesion('bodeguero@ferreteriademo.local')
    categorias = {n: exigir('categoría ' + n, llamar('POST', '/api/categorias', {'nombre': n}, tok_compras))['id']
                  for n in ('Construcción', 'Eléctrico', 'Pintura', 'Herramientas')}
    # los productos se cuentan por unidad (UND); no la primera de la lista, que puede ser una caja
    unidad = next(u['id'] for u in exigir('unidades', llamar('GET', '/api/unidades-medida', token=tok_compras))
                  if u['codigo'] == 'UND')
    # código, nombre, categoría, costo, entra, sale
    productos = [
        ('CEM-50', 'Cemento gris 50 kg', 'Construcción', 32000, 300, 280),
        ('TOR-01', 'Tornillo 1 pulgada (caja)', 'Herramientas', 4500, 1000, 500),
        ('CAB-12', 'Cable 12 AWG (metro)', 'Eléctrico', 2800, 200, 40),
        ('PIN-20', 'Pintura blanca 20 L', 'Pintura', 185000, 50, 0),
        ('BRO-03', 'Brocha 3 pulgadas', 'Pintura', 9000, 30, 0),
        ('BRK-20', 'Breaker 20 A', 'Eléctrico', 21000, 10, 10),
        ('GUA-01', 'Guantes de carnaza', 'Herramientas', 7500, 120, 100),
        ('LAM-09', 'Lámpara LED 9 W', 'Eléctrico', 6800, 60, 6),
    ]
    ids_producto = {}
    for codigo, nombre, cat, costo, entra, sale in productos:
        p = exigir('producto ' + codigo, llamar('POST', '/api/productos', {
            'codigo': codigo, 'nombre': nombre, 'categoriaId': categorias[cat], 'unidadMedidaId': unidad,
            'stockMinimo': 5, 'costoReferencia': costo,
            **({'sinSustituto': True} if HISTORIA and codigo in SIN_SUSTITUTO else {})}, tok_compras))
        ids_producto[codigo] = p['id']
        if HISTORIA and codigo in SIN_SUSTITUTO:
            exigir('plazo de entrega ' + codigo, llamar('PATCH', f"/api/productos/{p['id']}/plazo", {
                'plazoEntregaDias': 20, 'diasSeguridad': None}, tok_compras))
        exigir('existencia inicial ' + codigo, llamar('POST', '/api/inventario/movimientos', {
            'productoId': p['id'], 'tipo': 'AJUSTE_POSITIVO', 'bodegaDestinoId': bodega['id'],
            'cantidad': entra, 'motivo': 'Inventario inicial de la demostración'}, tok_bodega))
        # con --historia la salida se parte en 52 movimientos (parejo) o 4 (picos) para poder repartirla en el tiempo
        partes = (52 if codigo in PAREJOS else 4 if codigo in PICOS else 1) if HISTORIA else 1
        partes = min(partes, sale) if sale else 0  # sin partes de 0 unidades
        base, resto = divmod(sale, partes) if partes else (0, 0)
        for n in range(partes):
            cada = base + (1 if n < resto else 0)  # el residuo se reparte: la suma da exactamente `sale`
            exigir(f'salida de {codigo}' + (f' ({n + 1}/{partes})' if partes > 1 else ''),
                   llamar('POST', '/api/inventario/movimientos', {
                       'productoId': p['id'], 'tipo': 'SALIDA_CONSUMO', 'bodegaOrigenId': bodega['id'], 'cantidad': cada}, tok_bodega))

    # 5b. Precios de venta en la lista General (los fija el dueño). Son datos de ejemplo: el margen lo calcula el
    #     backend. Los guantes también se venden por docena (DOC), con precio propio (decisión D9).
    general = exigir('listas de precios', llamar('GET', '/api/ventas/listas', token=tok_admin))[0]['id']
    precios = {'CEM-50': 49500, 'TOR-01': 6900, 'CAB-12': 4300, 'PIN-20': 285000, 'BRO-03': 13900,
               'BRK-20': 32500, 'GUA-01': 11500, 'LAM-09': 10500}
    for codigo, precio in precios.items():
        exigir('precio ' + codigo, llamar('PUT', '/api/ventas/precios', {
            'listaId': general, 'productoId': ids_producto[codigo], 'precio': precio,
            'motivo': 'Precio inicial de la demostración'}, tok_admin))
    docena = next((u['id'] for u in exigir('unidades', llamar('GET', '/api/unidades-medida', token=tok_compras))
                   if u['codigo'] == 'DOC'), None)
    if docena:
        exigir('precio por docena GUA-01', llamar('PUT', '/api/ventas/precios', {
            'listaId': general, 'productoId': ids_producto['GUA-01'], 'precio': 126000, 'precioMinimo': 120000,
            'unidadMedidaId': docena, 'motivo': 'Precio por docena'}, tok_admin))

    # 5c. Clientes (spec 002): el cajero crea uno con autorización de datos y el dueño le da cupo a un taller.
    #     El consumidor final ya existe en cada empresa.
    tok_cajero = sesion('cajero@ferreteriademo.local')
    exigir('cliente Ana', llamar('POST', '/api/clientes', {
        'tipoDocumento': 'CC', 'numeroDocumento': '1020304050', 'nombre': 'Ana Pérez', 'telefono': '3001234567',
        'aceptaDatos': True}, tok_cajero))
    exigir('cliente Taller', llamar('POST', '/api/clientes', {
        'tipoDocumento': 'NIT', 'numeroDocumento': '900123456-8', 'nombre': 'Taller El Pistón S.A.S.',
        'correo': 'compras@tallerelpiston.local', 'aceptaDatos': True, 'cupoCredito': 2000000, 'plazoDias': 30},
        tok_admin))

    # 5d. Caja (spec 003): una caja en la bodega principal y el PIN del supervisor de ventas para autorizar
    exigir('caja', llamar('POST', '/api/cajas', {
        'nombre': 'Caja 1 mostrador', 'sedeId': sede['id'], 'bodegaId': bodega['id'], 'prefijoConsecutivo': 'C1',
        'topeEfectivo': 500000}, tok_admin))
    pin_supervisor = ''.join(secrets.choice(string.digits) for _ in range(6))
    tok_supervisor = sesion('supervisor.ventas@ferreteriademo.local')
    exigir('PIN del supervisor', llamar('PUT', '/api/autorizaciones/mi-pin', {
        'passwordActual': claves['supervisor.ventas@ferreteriademo.local'], 'pin': pin_supervisor}, tok_supervisor))

    # 6. Políticas de aprobación: las solicitudes las aprueba el jefe de compras; las adjudicaciones, el aprobador
    #    (nadie aprueba lo suyo: el backend lo impide por segregación de funciones)
    for tipo, rol in (('SOLICITUD', 'ADMIN_COMPRAS'), ('ADJUDICACION', 'APROBADOR')):
        exigir('política ' + tipo, llamar('POST', '/api/politicas-aprobacion', {
            'tipo': tipo, 'rolAprobador': rol, 'montoDesde': 0}, tok_compras))

    # 7. Un proveedor sin cuenta (spec 031): compras lo crea habilitado y le asigna sus categorías. Cotiza desde el
    #    enlace que recibe por correo al abrir cada RFQ.
    prov_correo = 'proveedor@electrosur.local'
    proveedor = exigir('proveedor', llamar('POST', '/api/proveedores', {
        'razonSocial': 'Electro Sur Ltda.', 'nit': '800123456-1', 'correo': prov_correo, 'telefono': '3001234567'},
        tok_compras))
    exigir('categorías del proveedor', llamar('PUT', f'/api/proveedores/{proveedor["id"]}', {
        'correoContacto': prov_correo, 'telefono': '3001234567', 'direccion': 'Carrera 5 # 6-7',
        'categoriaIds': [categorias['Eléctrico'], categorias['Herramientas']]}, tok_compras))

    # 7b. Compras reales por la API (spec 058, D53 a): proveedores por categoría, contratos y 26 órdenes directas
    if HISTORIA:
        sembrar_compras(sesion, categorias, productos, ids_producto, unidad, bodega['id'], proveedor['id'])

    # 8. Archivo local de credenciales (nunca se sube a git)
    filas = ''.join(f'{n:<18}{c:<40}{claves[c]}\n' for n, c, _ in cuentas)
    SALIDA.write_text(f"""CUENTAS DE LA DEMO EN DOCKER - archivo local, NO se sube a git (credenciales-docker.local.txt)
Aplicación: {BASE}

== DUEÑO DEL SOFTWARE (zona /plataforma) ==
Entrada: {BASE}/plataforma
Correo:  {correo_dueno}
Clave:   la de PLATAFORMA_ADMIN_PASSWORD en el archivo .env
Segundo factor (obligatorio): agrega esta llave en tu app autenticadora (tipo "clave de configuración", basada en tiempo):
  {secreto_dueno}

== EMPRESA: Ferretería Demo (se entra a /app solo con correo y clave) ==
Dueño de la ferretería (administrador de la empresa, ADMIN_SISTEMA)
Correo:  {admin_correo}
Clave:   {admin_clave}
Segundo factor (obligatorio para este rol): llave para la app autenticadora:
  {secreto_admin}

Usuarios con rol (sin segundo factor; entran con su correo y su clave)
{'Rol':<18}{'Correo':<40}Clave
{filas}
PIN del supervisor de ventas (autoriza retiros, gastos y anulaciones en la caja): {pin_supervisor}

== PROVEEDOR (sin cuenta, spec 031) ==
Electro Sur Ltda. ({prov_correo}): cotiza desde el enlace que se crea al abrir cada RFQ. Compras lo copia en la RFQ
(sección "Enlaces para cotizar") y lo abre en una ventana privada.
""", encoding='utf-8')
    # Copia en JSON para las pruebas de punta a punta y de carga (spec 010); tampoco se sube a git
    SALIDA_JSON.write_text(json.dumps({
        'base': BASE, 'admin': {'correo': admin_correo, 'clave': admin_clave, 'secretoMfa': secreto_admin},
        'cuentas': claves, 'pinSupervisor': pin_supervisor, 'caja': 'Caja 1 mostrador', 'producto': 'CEM-50',
    }, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'\nListo. Credenciales guardadas en {SALIDA}')
    if HISTORIA:
        repartir_historia()


def sembrar_compras(sesion, categorias, productos, ids_producto, unidad, bodega_id, electro_sur_id):
    """Compras reales por la API (D53 a): 3 proveedores por categoría, 4 contratos y 26 órdenes directas recibidas.

    Quién hace qué (segregación de funciones): el bodeguero pide y recibe; el jefe de compras crea proveedores y
    contratos y aprueba; el comprador emite la orden y registra lo del proveedor. Cada orden va sola de principio a
    fin (si quedara otra solicitud abierta del mismo producto, `enviar` fallaría con SOLICITUD_DUPLICADA).
    """
    print('\nSembrando compras de la demo (proveedores, contratos y 26 órdenes directas)...')
    costos = {codigo: costo for codigo, _, _, costo, _, _ in productos}
    hoy = date.today()
    sesiones = {}

    def token(correo):
        """Sesión de ese correo, renovada cada 10 minutos (el JWT dura 15)."""
        vigente = sesiones.get(correo)
        if not vigente or time.time() - vigente[1] > 600:
            sesiones[correo] = (sesion(correo), time.time())
        return sesiones[correo][0]

    jefe, bodeguero, comprador = ('jefe.compras@ferreteriademo.local', 'bodeguero@ferreteriademo.local',
                                  'comprador@ferreteriademo.local')
    tesoreria = 'tesoreria@ferreteriademo.local'

    # Proveedores: cada uno nuevo con Construcción, Herramientas y Pintura (Electro Sur ya tiene Eléctrico y Herramientas)
    categorias_nuevos = [categorias['Construcción'], categorias['Herramientas'], categorias['Pintura']]
    ids_proveedor = {'CT-DEMO-ELE': electro_sur_id}
    for (razon, nit, correo), numero in zip(PROVEEDORES_NUEVOS, ('CT-DEMO-1', 'CT-DEMO-2', 'CT-DEMO-3')):
        ids_proveedor[numero] = exigir('proveedor ' + razon, llamar('POST', '/api/proveedores', {
            'razonSocial': razon, 'nit': nit, 'correo': correo, 'telefono': '3001234567',
            'categoriaIds': categorias_nuevos}, token(jefe)))['id']

    # Contratos: uno por proveedor, vigentes desde hace 380 días; el precio es el costo del producto en los cuatro
    ids_contrato = {}
    for numero, dias, codigos in CONTRATOS:
        ids_contrato[numero] = exigir('contrato ' + numero, llamar('POST', '/api/contratos', {
            'proveedorId': ids_proveedor[numero], 'numero': numero, 'descripcion': 'Contrato de la demostración',
            'vigenteDesde': (hoy - timedelta(days=380)).isoformat(),
            'vigenteHasta': (hoy + timedelta(days=dias)).isoformat(),
            'precios': [{'productoId': ids_producto[c], 'precioUnitario': costos[c], 'impuestoPct': 19,
                         'cantidadMaxima': None} for c in codigos]}, token(jefe)))['id']

    # Órdenes directas, una a la vez: solicitud -> enviar -> decisión -> orden -> proveedor -> recepción -> cierre
    primera_cab = True
    for n, (codigo, cantidad, contrato) in enumerate(ORDENES, 1):
        etiqueta = f'orden {n}/{len(ORDENES)} {codigo}'
        entrega = 20 if codigo in SIN_SUSTITUTO else 5
        sol = exigir(f'{etiqueta}: solicitud', llamar('POST', '/api/solicitudes', {
            'motivo': 'Reposición de la demostración', 'fechaRequerida': (hoy + timedelta(days=7)).isoformat(),
            'lineas': [{'productoId': ids_producto[codigo], 'unidadMedidaId': unidad, 'cantidad': cantidad}]},
            token(bodeguero)))
        exigir(f'{etiqueta}: enviar', llamar('POST', f"/api/solicitudes/{sol['id']}/enviar", None, token(bodeguero)))
        exigir(f'{etiqueta}: aprobar', llamar('POST', f"/api/solicitudes/{sol['id']}/decision",
                                              {'decision': 'APROBADA'}, token(jefe)))
        orden = exigir(f'{etiqueta}: orden directa', llamar('POST', '/api/ordenes/directa', {
            'solicitudId': sol['id'], 'contratoId': ids_contrato[contrato], 'bodegaDestinoId': bodega_id,
            'lugarEntrega': 'Bodega principal', 'fechaEntregaEsperada': (hoy + timedelta(days=entrega)).isoformat()},
            token(comprador)))
        for accion in ('aceptar', 'preparar', 'despachar'):
            exigir(f'{etiqueta}: {accion}', llamar('POST', f"/api/ordenes/{orden['id']}/proveedor/{accion}", None,
                                                   token(comprador)))
        # la primera de CAB-12 llega al 80 % y se cierra con motivo (con faltante es obligatorio)
        faltante = codigo == 'CAB-12' and primera_cab
        primera_cab = primera_cab and codigo != 'CAB-12'
        recibida = cantidad * 80 // 100 if faltante else cantidad
        exigir(f'{etiqueta}: recepción', llamar('POST', f"/api/ordenes/{orden['id']}/recepciones", {
            'bodegaId': bodega_id,
            'lineas': [{'ordenLineaId': orden['lineas'][0]['id'], 'cantidadRecibida': recibida}]}, token(bodeguero)))
        exigir(f'{etiqueta}: cierre', llamar('POST', f"/api/ordenes/{orden['id']}/recepciones/cerrar",
                                             {'motivo': 'Faltante de la demostración'} if faltante else {},
                                             token(bodeguero)))
        # Spec 057: tesorería registra la factura y paga casi todas; cada quinta queda sin pagar (calendario de pagos).
        # La orden con faltante no se factura (la factura no cuadraría con lo pedido).
        if not faltante:
            exigir(f'{etiqueta}: factura', llamar('POST', f"/api/ordenes/{orden['id']}/facturas", {
                'numero': f'FE-DEMO-{n:03d}', 'fechaFactura': hoy.isoformat(), 'subtotal': orden['subtotal'],
                'impuestos': orden['impuestos'], 'total': orden['total']}, token(tesoreria)))
            if n % 5:
                exigir(f'{etiqueta}: pago', llamar('POST', f"/api/ordenes/{orden['id']}/pagos", {
                    'metodo': 'TRANSFERENCIA', 'valor': orden['total'], 'fechaPago': hoy.isoformat(),
                    'referencia': f'TR-DEMO-{n:03d}', 'tipo': 'PAGO_FINAL'}, token(tesoreria)))

    # Spec 057: una orden más que el proveedor aceptó y nunca llegó (la historia la deja atrasada unos días)
    sol = exigir('orden atrasada: solicitud', llamar('POST', '/api/solicitudes', {
        'motivo': 'Reposición de la demostración (entrega atrasada)',
        'fechaRequerida': (hoy + timedelta(days=7)).isoformat(),
        'lineas': [{'productoId': ids_producto['GUA-01'], 'unidadMedidaId': unidad, 'cantidad': 10}]},
        token(bodeguero)))
    exigir('orden atrasada: enviar', llamar('POST', f"/api/solicitudes/{sol['id']}/enviar", None, token(bodeguero)))
    exigir('orden atrasada: aprobar', llamar('POST', f"/api/solicitudes/{sol['id']}/decision",
                                             {'decision': 'APROBADA'}, token(jefe)))
    orden = exigir('orden atrasada: orden directa', llamar('POST', '/api/ordenes/directa', {
        'solicitudId': sol['id'], 'contratoId': ids_contrato['CT-DEMO-1'], 'bodegaDestinoId': bodega_id,
        'lugarEntrega': 'Bodega principal', 'fechaEntregaEsperada': (hoy + timedelta(days=5)).isoformat()},
        token(comprador)))
    exigir('orden atrasada: aceptar', llamar('POST', f"/api/ordenes/{orden['id']}/proveedor/aceptar", None,
                                             token(comprador)))


def sql_historia():
    """UPDATE que solo mueven fechas de la empresa de la demo (cada sentencia filtra por su empresa_id)."""
    parejos = ', '.join(f"'{c}'" for c in PAREJOS)
    picos = ', '.join(f"'{c}'" for c in PICOS)
    return f"""
SET @e = (SELECT id FROM empresa WHERE nit = '{NIT_DEMO}' LIMIT 1);
SELECT IF(@e IS NULL, 'ERROR: no hay empresa de la demo', CONCAT('Empresa de la demo: ', @e)) AS paso;

-- Órdenes: cada orden (todas sus versiones) cae en una semana distinta de las últimas 52 (7 y 52 no tienen divisores
-- comunes); la fecha de entrega esperada se corre lo mismo. La fecha de la orden es la de su versión 1.
UPDATE orden_compra o
JOIN (SELECT consecutivo, MIN(id) AS min_id, DENSE_RANK() OVER (ORDER BY MIN(id)) AS rn
      FROM orden_compra WHERE empresa_id = @e GROUP BY consecutivo) g ON g.consecutivo = o.consecutivo
JOIN (SELECT DISTINCT id, DATE(creado_en) AS dia_anterior FROM orden_compra WHERE empresa_id = @e) v ON v.id = o.id
SET o.fecha_entrega_esperada = DATE_ADD(o.fecha_entrega_esperada, INTERVAL
        DATEDIFF(DATE_SUB(CURDATE(), INTERVAL (360 - 7 * ((g.rn * 7) % 52)) DAY), v.dia_anterior) DAY),
    o.creado_en = TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL (360 - 7 * ((g.rn * 7) % 52)) DAY), '09:00:00')
                  + INTERVAL (o.id - g.min_id) MINUTE
WHERE o.empresa_id = @e;

-- Solicitudes de las órdenes: creada 3 días antes, enviada 2 antes y requerida 7 días después de la orden.
UPDATE solicitud_compra s JOIN orden_compra o ON o.solicitud_id = s.id
SET s.creado_en = o.creado_en - INTERVAL 3 DAY,
    s.enviado_en = o.creado_en - INTERVAL 2 DAY,
    s.fecha_requerida = DATE(o.creado_en) + INTERVAL 7 DAY
WHERE s.empresa_id = @e AND o.empresa_id = @e;

-- Aprobación de esas solicitudes: un día antes de la orden.
UPDATE aprobacion_solicitud a
JOIN solicitud_compra s ON s.id = a.solicitud_compra_id
JOIN orden_compra o ON o.solicitud_id = s.id
SET a.decidido_en = o.creado_en - INTERVAL 1 DAY
WHERE s.empresa_id = @e AND o.empresa_id = @e;

-- Historial de estados de la orden: cada estado unos días después de emitida (sin pasar de ahora).
UPDATE orden_compra_estado_historial h JOIN orden_compra o ON o.id = h.orden_compra_id
SET h.creado_en = LEAST(NOW(), o.creado_en + INTERVAL (CASE h.estado
        WHEN 'EMITIDA' THEN 0 WHEN 'ACEPTADA_PROVEEDOR' THEN 1 WHEN 'EN_PREPARACION' THEN 2
        WHEN 'DESPACHADA' THEN 3 WHEN 'RECIBIDA_PARCIAL' THEN 5 WHEN 'RECIBIDA_TOTAL' THEN 5
        WHEN 'CERRADA' THEN 7 ELSE 0 END) DAY)
WHERE o.empresa_id = @e;

-- Recepciones y evaluaciones: unos días después de su orden (sin pasar de ahora). Spec 057: una de cada cuatro
-- llega a los 8 días (tarde frente a los 5 de plazo) para que "Entregas a tiempo y completas" no salga en 100 %.
UPDATE recepcion r JOIN orden_compra o ON o.id = r.orden_compra_id
SET r.recibido_en = LEAST(NOW(), o.creado_en + INTERVAL (CASE WHEN o.id % 4 = 0 THEN 8 ELSE 5 END) DAY)
WHERE r.empresa_id = @e AND o.empresa_id = @e;
UPDATE evaluacion_proveedor e JOIN orden_compra o ON o.id = e.orden_compra_id
SET e.creado_en = LEAST(NOW(), o.creado_en + INTERVAL 7 DAY)
WHERE e.empresa_id = @e AND o.empresa_id = @e;

-- Entradas por compra: la fecha de su recepción (si no, el kardex las muestra hoy).
UPDATE movimiento_inventario m JOIN recepcion r ON r.id = m.referencia_id AND m.referencia_tipo = 'RECEPCION'
SET m.creado_en = r.recibido_en
WHERE m.empresa_id = @e AND r.empresa_id = @e AND m.tipo = 'ENTRADA_COMPRA';

-- Existencia inicial: antes de la ventana, para que el kardex quede en orden.
UPDATE movimiento_inventario m
SET m.creado_en = TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 370 DAY), '08:00:00')
WHERE m.empresa_id = @e AND m.tipo = 'AJUSTE_POSITIVO';

-- Salidas: parejo (una por semana: la fila n cae en la semana n) o con picos (cuatro semanas fijas). La semana 0 es
-- la más lejana de la ventana de 52 semanas y la 51 la de hoy.
UPDATE movimiento_inventario m
JOIN (SELECT id, ROW_NUMBER() OVER (PARTITION BY producto_id ORDER BY id) AS rn
      FROM movimiento_inventario
      WHERE empresa_id = @e AND tipo IN ('SALIDA_CONSUMO', 'SALIDA_VENTA')) r ON r.id = m.id
JOIN producto p ON p.id = m.producto_id AND p.empresa_id = m.empresa_id
SET m.creado_en = TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL (360 - 7 * (CASE
        WHEN p.codigo IN ({parejos}) THEN (r.rn - 1) % 52
        WHEN p.codigo IN ({picos}) THEN ELT(((r.rn - 1) % 4) + 1, 3, 4, 30, 44)
        ELSE 5 + (m.id % 40) END)) DAY), '10:00:00')
WHERE m.empresa_id = @e AND p.empresa_id = @e AND m.tipo IN ('SALIDA_CONSUMO', 'SALIDA_VENTA');

-- Spec 057: la factura llega un día después de la recepción; el pago final, entre 20 y 45 días después de la
-- factura (sin pasar de hoy). Las que no se pagaron quedan en el calendario de pagos, varias ya vencidas.
UPDATE factura_proveedor f
JOIN (SELECT orden_compra_id, MAX(recibido_en) AS ultima FROM recepcion WHERE empresa_id = @e
      GROUP BY orden_compra_id) r ON r.orden_compra_id = f.orden_compra_id
SET f.fecha_factura = LEAST(CURDATE(), DATE(r.ultima) + INTERVAL 1 DAY),
    f.creado_en = LEAST(NOW(), r.ultima + INTERVAL 1 DAY)
WHERE f.empresa_id = @e;
UPDATE pago p JOIN factura_proveedor f ON f.orden_compra_id = p.orden_compra_id AND f.empresa_id = p.empresa_id
SET p.fecha_pago = LEAST(CURDATE(), f.fecha_factura + INTERVAL (CASE WHEN p.orden_compra_id % 3 = 0 THEN 45
        ELSE 20 END) DAY),
    p.creado_en = LEAST(NOW(), TIMESTAMP(f.fecha_factura + INTERVAL (CASE WHEN p.orden_compra_id % 3 = 0 THEN 45
        ELSE 20 END) DAY, '11:00:00'))
WHERE p.empresa_id = @e AND f.estado <> 'ANULADA';

-- Spec 057: la orden que el proveedor aceptó y no ha llegado se emitió hace 12 días y debía llegar hace 4.
UPDATE orden_compra o
SET o.creado_en = NOW() - INTERVAL 12 DAY, o.fecha_entrega_esperada = CURDATE() - INTERVAL 4 DAY
WHERE o.empresa_id = @e AND o.estado = 'ACEPTADA_PROVEEDOR';
UPDATE solicitud_compra s JOIN orden_compra o ON o.solicitud_id = s.id
SET s.creado_en = o.creado_en - INTERVAL 3 DAY, s.enviado_en = o.creado_en - INTERVAL 2 DAY,
    s.fecha_requerida = DATE(o.creado_en) + INTERVAL 7 DAY
WHERE s.empresa_id = @e AND o.empresa_id = @e AND o.estado = 'ACEPTADA_PROVEEDOR';
UPDATE aprobacion_solicitud a JOIN orden_compra o ON o.solicitud_id = a.solicitud_compra_id
SET a.decidido_en = o.creado_en - INTERVAL 1 DAY
WHERE o.empresa_id = @e AND o.estado = 'ACEPTADA_PROVEEDOR';
UPDATE orden_compra_estado_historial h JOIN orden_compra o ON o.id = h.orden_compra_id
SET h.creado_en = o.creado_en + INTERVAL (CASE h.estado WHEN 'ACEPTADA_PROVEEDOR' THEN 1 ELSE 0 END) DAY
WHERE o.empresa_id = @e AND o.estado = 'ACEPTADA_PROVEEDOR';

SELECT CONCAT('Órdenes de la demo: ', COUNT(DISTINCT consecutivo)) AS resultado FROM orden_compra WHERE empresa_id = @e;
SELECT CONCAT('Facturas: ', COUNT(*), ', pagadas: ', SUM(EXISTS (SELECT 1 FROM pago p WHERE p.orden_compra_id = f.orden_compra_id
       AND p.tipo = 'PAGO_FINAL'))) AS resultado FROM factura_proveedor f WHERE f.empresa_id = @e;
"""


def repartir_historia():
    """Corre los UPDATE de fechas dentro del contenedor de MySQL (con la clave de root que ya tiene el contenedor)."""
    print('\nRepartiendo la historia en 52 semanas (solo mueve fechas de la empresa de la demo)...')
    r = subprocess.run(['docker', 'compose', 'exec', '-T', 'db', 'sh', '-c',
                        'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 -t supply_core'],
                       input=sql_historia(), text=True, encoding='utf-8', cwd=RAIZ)
    if r.returncode != 0:
        sys.exit('FALLA al repartir la historia (¿el servicio de base de datos se llama "db" y está arriba?).')
    print('Listo. Ahora entra como administrador y usa "Recalcular ahora" en Compras > Clasificación de productos;'
          ' los indicadores de compras de los meses pasados ya tienen datos (Reportes > Indicadores de compras).')


if __name__ == '__main__':
    main()
