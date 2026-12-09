import {
  createUserWithEmailAndPassword
} from 'firebase/auth'
import {
  collection, deleteDoc, doc, getDoc, getDocs, limit, onSnapshot, orderBy, query, runTransaction, setDoc,
  Timestamp, updateDoc, where, writeBatch, type DocumentData, type DocumentSnapshot, type Transaction
} from 'firebase/firestore'
import type {
  Cambio, Cliente, Empresa, ItemVendido, LineaVenta, Local, MetodoPago, Movimiento, Producto, TipoComprobante, Usuario, Venta
} from '../dominio/modelos'
import { stockEn } from '../dominio/modelos'
import { ReglaNegocio, ReglasCambio, ReglasStock, ReglasVenta } from '../dominio/reglas'
import { conAuthSecundaria, db } from './firebase'

/*
 * Acceso a Firebase. Todas las tiendas, almacenes y vendedores comparten la misma base de datos.
 *
 * Colecciones de Firestore:
 *  empresa/config   datos del RUC para los comprobantes
 *  locales/{id}     tienda1, tienda2, almacen1, almacen2 (con series y correlativos)
 *  usuarios/{uid}   nombre, rol y local de cada persona
 *  productos/{id}   precios y stock por local (mapa stock.{localId})
 *  movimientos      entradas, salidas, traslados, ventas y cambios
 *  ventas           comprobantes emitidos (nunca se anulan ni se borran)
 *  cambios          cambios de producto con su sustento
 */

export const ESTADO_NO_ENVIADO = 'NO_ENVIADO'
export const LOCALES_ID = { tienda1: 'tienda1', tienda2: 'tienda2', almacen1: 'almacen1', almacen2: 'almacen2' }

const empresaRef = () => doc(db, 'empresa', 'config')
const col = (nombre: string) => collection(db, nombre)

type Cancelar = () => void
type AlError = (e: Error) => void

// ---------------- Conversión de documentos ----------------

const n = (v: unknown) => (typeof v === 'number' ? v : 0)
const s = (v: unknown) => (typeof v === 'string' ? v : '')
const fecha = (v: unknown) => (v instanceof Timestamp ? v.toDate() : new Date())
const mapaNumeros = (v: unknown): Record<string, number> =>
  Object.fromEntries(Object.entries((v ?? {}) as Record<string, unknown>).map(([k, x]) => [k, n(x)]))

const aLocal = (d: DocumentSnapshot): Local => {
  const x = d.data() ?? {}
  return {
    id: d.id, nombre: s(x.nombre), tipo: x.tipo === 'ALMACEN' ? 'ALMACEN' : 'TIENDA', direccion: s(x.direccion),
    serieBoleta: s(x.serieBoleta), serieFactura: s(x.serieFactura), ultimoBoleta: n(x.ultimoBoleta), ultimoFactura: n(x.ultimoFactura)
  }
}

const aUsuario = (d: DocumentSnapshot): Usuario | null => {
  if (!d.exists()) return null
  const x = d.data()
  return {
    uid: d.id, nombre: s(x.nombre), email: s(x.email),
    rol: x.rol === 'ADMIN' || x.rol === 'ENCARGADO' ? x.rol : 'VENDEDOR', localId: s(x.localId), activo: x.activo === true
  }
}

const aProducto = (d: DocumentSnapshot): Producto => {
  const x = d.data() ?? {}
  return {
    id: d.id, nombre: s(x.nombre), codigo: s(x.codigo), modelo: s(x.modelo), tamano: s(x.tamano),
    origen: x.origen === 'NACIONAL' ? 'NACIONAL' : 'IMPORTADO', precioUnidad: n(x.precioUnidad), precioMayor: n(x.precioMayor),
    stockMinimo: n(x.stockMinimo), stock: mapaNumeros(x.stock)
  }
}

const aMovimiento = (d: DocumentSnapshot): Movimiento => {
  const x = d.data() ?? {}
  return {
    id: d.id, productoId: s(x.productoId), codigo: s(x.codigo), nombre: s(x.nombre), localId: s(x.localId),
    localNombre: s(x.localNombre), direccion: x.direccion === 'ENTRADA' ? 'ENTRADA' : 'SALIDA', cantidad: n(x.cantidad),
    tipo: s(x.tipo), detalle: x.detalle ?? null, usuario: s(x.usuario), fecha: fecha(x.fecha)
  }
}

const aVenta = (d: DocumentSnapshot): Venta => {
  const x = d.data() ?? {}
  const c = (x.cliente ?? {}) as DocumentData
  return {
    id: d.id, tipo: x.tipo === 'FACTURA' ? 'FACTURA' : 'BOLETA', serie: s(x.serie), correlativo: n(x.correlativo),
    numero: s(x.numero), fecha: fecha(x.fecha), localId: s(x.localId), localNombre: s(x.localNombre),
    localDireccion: s(x.localDireccion), vendedor: s(x.vendedor),
    cliente: { tipoDocumento: c.tipoDocumento ?? 'SIN_DOCUMENTO', numeroDocumento: s(c.numeroDocumento), nombre: s(c.nombre), direccion: s(c.direccion) },
    items: ((x.items ?? []) as DocumentData[]).map(i => ({
      productoId: s(i.productoId), codigo: s(i.codigo), nombre: s(i.nombre), origen: i.origen === 'NACIONAL' ? 'NACIONAL' : 'IMPORTADO',
      cantidad: n(i.cantidad), precioUnitario: n(i.precioUnitario), porMayor: i.porMayor === true, importe: n(i.importe)
    })),
    porMayor: x.porMayor === true, opGravada: n(x.opGravada), igv: n(x.igv), opExonerada: n(x.opExonerada),
    ahorro: n(x.ahorro), total: n(x.total), metodoPago: x.metodoPago ?? 'EFECTIVO', montoRecibido: n(x.montoRecibido),
    vuelto: n(x.vuelto), numeroOperacion: x.numeroOperacion ?? null, estadoSunat: s(x.estadoSunat), cambiados: mapaNumeros(x.cambiados)
  }
}

const aCambio = (d: DocumentSnapshot): Cambio => {
  const x = d.data() ?? {}
  return {
    id: d.id, ventaId: s(x.ventaId), comprobante: s(x.comprobante), devueltoNombre: s(x.devueltoNombre),
    entregadoNombre: s(x.entregadoNombre), cantidad: n(x.cantidad), diferencia: n(x.diferencia),
    metodoDiferencia: x.metodoDiferencia ?? null, sustento: s(x.sustento), usuario: s(x.usuario),
    localNombre: s(x.localNombre), fecha: fecha(x.fecha)
  }
}

const ordenLocales = (a: Local, b: Local) =>
  (a.tipo === b.tipo ? 0 : a.tipo === 'TIENDA' ? -1 : 1) || a.id.localeCompare(b.id)

// ---------------- Empresa, locales y usuarios ----------------

export async function obtenerEmpresa(): Promise<Empresa | null> {
  const d = await getDoc(empresaRef())
  return d.exists() ? (d.data() as Empresa) : null
}

export async function obtenerLocales(): Promise<Local[]> {
  return (await getDocs(col('locales'))).docs.map(aLocal).sort(ordenLocales)
}

export async function obtenerUsuario(uid: string): Promise<Usuario | null> {
  return aUsuario(await getDoc(doc(db, 'usuarios', uid)))
}

/** Primer arranque: datos de la empresa, 2 tiendas, 2 almacenes y el administrador. */
export async function configurarEmpresa(empresa: Empresa, locales: Local[], admin: Usuario) {
  const b = writeBatch(db)
  b.set(empresaRef(), empresa)
  locales.forEach(({ id, ...resto }) => b.set(doc(db, 'locales', id), resto))
  const { uid, ...perfil } = admin
  b.set(doc(db, 'usuarios', uid), perfil)
  await b.commit()
}

/** Actualiza la empresa y los nombres/direcciones de los locales (sin tocar series ni correlativos). */
export async function actualizarEmpresa(empresa: Empresa, locales: Pick<Local, 'id' | 'nombre' | 'direccion'>[]) {
  const b = writeBatch(db)
  b.set(empresaRef(), empresa)
  locales.forEach(l => b.update(doc(db, 'locales', l.id), { nombre: l.nombre, direccion: l.direccion }))
  await b.commit()
}

export function observarUsuarios(cb: (u: Usuario[]) => void, err: AlError): Cancelar {
  return onSnapshot(col('usuarios'), snap =>
    cb(snap.docs.map(aUsuario).filter((u): u is Usuario => u !== null).sort((a, b) => a.nombre.localeCompare(b.nombre))), err)
}

/** Crea la cuenta de un vendedor o encargado sin cerrar la sesión del administrador. */
export async function crearUsuario(datos: Omit<Usuario, 'uid' | 'activo'>, clave: string) {
  const uid = await conAuthSecundaria(async a => (await createUserWithEmailAndPassword(a, datos.email, clave)).user.uid)
  await setDoc(doc(db, 'usuarios', uid), { ...datos, activo: true })
}

export async function actualizarUsuario(u: Usuario) {
  const { uid, ...perfil } = u
  await setDoc(doc(db, 'usuarios', uid), perfil)
}

// ---------------- Productos ----------------

export function observarProductos(cb: (p: Producto[]) => void, err: AlError): Cancelar {
  return onSnapshot(col('productos'), snap =>
    cb(snap.docs.map(aProducto).sort((a, b) => a.nombre.localeCompare(b.nombre))), err)
}

export async function obtenerProductos(): Promise<Producto[]> {
  return (await getDocs(col('productos'))).docs.map(aProducto)
}

export async function existeCodigo(codigo: string, excluirId?: string): Promise<boolean> {
  const snap = await getDocs(query(col('productos'), where('codigo', '==', codigo)))
  return snap.docs.some(d => d.id !== excluirId)
}

function datosMovimiento(productoId: string, p: Pick<Producto, 'codigo' | 'nombre'>, local: Local, direccion: 'ENTRADA' | 'SALIDA',
  cantidad: number, tipo: string, detalle: string | null, usuario: Usuario) {
  return {
    productoId, codigo: p.codigo, nombre: p.nombre, localId: local.id, localNombre: local.nombre, direccion,
    cantidad, tipo, detalle, usuario: usuario.nombre, fecha: Timestamp.now()
  }
}

/** Registra un producto nuevo con su inventario inicial en cada local indicado. */
export async function crearProducto(p: Omit<Producto, 'id'>, locales: Local[], usuario: Usuario) {
  const ref = doc(col('productos'))
  const b = writeBatch(db)
  const { stock, ...datos } = p
  b.set(ref, { ...datos, stock })
  locales.forEach(l => {
    const cant = stock[l.id] ?? 0
    if (cant > 0) b.set(doc(col('movimientos')), datosMovimiento(ref.id, p, l, 'ENTRADA', cant, 'Inventario inicial', null, usuario))
  })
  await b.commit()
  return ref.id
}

export async function actualizarProducto(p: Producto) {
  const { id, stock: _stock, ...datos } = p
  await updateDoc(doc(db, 'productos', id), datos)
}

export async function eliminarProducto(id: string) {
  await deleteDoc(doc(db, 'productos', id))
}

// ---------------- Movimientos ----------------

async function leerProducto(tx: Transaction, id: string): Promise<Producto> {
  const d = await tx.get(doc(db, 'productos', id))
  if (!d.exists()) throw new ReglaNegocio('El producto ya no existe')
  return aProducto(d)
}

const ponerStock = (tx: Transaction, productoId: string, localId: string, stock: number) =>
  tx.update(doc(db, 'productos', productoId), { [`stock.${localId}`]: stock })

/** Entrada o salida manual en un local; devuelve el stock que queda. */
export function registrarMovimiento(productoId: string, local: Local, direccion: 'ENTRADA' | 'SALIDA', cantidad: number,
  tipo: string, detalle: string | null, usuario: Usuario) {
  return runTransaction(db, async tx => {
    const p = await leerProducto(tx, productoId)
    const nuevo = ReglasStock.stockDespues(stockEn(p, local.id), direccion, cantidad, p.nombre)
    ponerStock(tx, productoId, local.id, nuevo)
    tx.set(doc(col('movimientos')), datosMovimiento(productoId, p, local, direccion, cantidad, tipo, detalle, usuario))
    return { ...p, stock: { ...p.stock, [local.id]: nuevo } }
  })
}

/** Traslado entre locales (por ejemplo, del almacén a la tienda). */
export function registrarTraslado(productoId: string, origen: Local, destino: Local, cantidad: number, usuario: Usuario) {
  return runTransaction(db, async tx => {
    if (origen.id === destino.id) throw new ReglaNegocio('El origen y el destino deben ser distintos')
    const p = await leerProducto(tx, productoId)
    const enOrigen = ReglasStock.stockDespues(stockEn(p, origen.id), 'SALIDA', cantidad, p.nombre)
    const enDestino = stockEn(p, destino.id) + cantidad
    ponerStock(tx, productoId, origen.id, enOrigen)
    ponerStock(tx, productoId, destino.id, enDestino)
    tx.set(doc(col('movimientos')), datosMovimiento(productoId, p, origen, 'SALIDA', cantidad, 'Traslado', `hacia ${destino.nombre}`, usuario))
    tx.set(doc(col('movimientos')), datosMovimiento(productoId, p, destino, 'ENTRADA', cantidad, 'Traslado', `desde ${origen.nombre}`, usuario))
    return { ...p, stock: { ...p.stock, [origen.id]: enOrigen, [destino.id]: enDestino } }
  })
}

export function observarMovimientos(cb: (m: Movimiento[]) => void, err: AlError, max = 300): Cancelar {
  return onSnapshot(query(col('movimientos'), orderBy('fecha', 'desc'), limit(max)), snap => cb(snap.docs.map(aMovimiento)), err)
}

// ---------------- Ventas ----------------

export interface Pago { metodo: MetodoPago; recibido: number; numeroOperacion: string | null }

/**
 * Registra la venta en una sola transacción: toma el siguiente número de la serie de la tienda,
 * descuenta el stock y guarda el comprobante. Si algo falla (por ejemplo, falta stock) no se guarda nada.
 * Necesita internet: así dos vendedores nunca reciben el mismo número.
 */
export async function registrarVenta(tipo: TipoComprobante, cliente: Cliente, lineas: LineaVenta[], pago: Pago,
  local: Local, usuario: Usuario): Promise<string> {
  if (lineas.length === 0) throw new ReglaNegocio('El carrito está vacío')
  if (local.tipo !== 'TIENDA') throw new ReglaNegocio('Solo se puede vender desde una tienda')
  const r = ReglasVenta.calcular(lineas)
  if (tipo === 'FACTURA' && !r.puedeFactura) throw new ReglaNegocio('Los peluches nacionales solo se venden con boleta')
  const errorCliente = ReglasVenta.validarCliente(tipo, cliente, r.total)
  if (errorCliente) throw new ReglaNegocio(errorCliente)
  let vuelto = 0
  if (pago.metodo === 'EFECTIVO') {
    const v = ReglasVenta.vuelto(r.total, pago.recibido)
    if (v === null) throw new ReglaNegocio('El monto recibido no alcanza para el total')
    vuelto = v
  }

  const ventaRef = doc(col('ventas'))
  const localRef = doc(db, 'locales', local.id)
  await runTransaction(db, async tx => {
    // 1) Lecturas (Firestore exige leer todo antes de escribir)
    const localSnap = await tx.get(localRef)
    const porProducto = new Map<string, number>()
    lineas.forEach(l => porProducto.set(l.productoId, (porProducto.get(l.productoId) ?? 0) + l.cantidad))
    const actuales = new Map<string, Producto>()
    for (const id of porProducto.keys()) actuales.set(id, await leerProducto(tx, id))

    // 2) Validar stock y numeración
    const nuevos = [...porProducto].map(([id, cant]) => {
      const p = actuales.get(id)!
      return [id, ReglasStock.stockDespues(stockEn(p, local.id), 'SALIDA', cant, p.nombre)] as const
    })
    const campo = tipo === 'BOLETA' ? 'ultimoBoleta' : 'ultimoFactura'
    const correlativo = n(localSnap.get(campo)) + 1
    const serie = s(localSnap.get(tipo === 'BOLETA' ? 'serieBoleta' : 'serieFactura')) ||
      (tipo === 'BOLETA' ? local.serieBoleta : local.serieFactura)
    const numero = ReglasVenta.numeroComprobante(serie, correlativo)
    const items: ItemVendido[] = r.items.map(i => ({
      productoId: i.linea.productoId, codigo: i.linea.codigo, nombre: i.linea.nombre, origen: i.linea.origen,
      cantidad: i.linea.cantidad, precioUnitario: i.precioAplicado, porMayor: i.porMayor, importe: i.importe
    }))

    // 3) Escrituras
    tx.update(localRef, { [campo]: correlativo })
    nuevos.forEach(([id, stock]) => ponerStock(tx, id, local.id, stock))
    tx.set(ventaRef, {
      tipo, serie, correlativo, numero, fecha: Timestamp.now(), localId: local.id, localNombre: local.nombre,
      localDireccion: local.direccion, vendedor: usuario.nombre, vendedorUid: usuario.uid, cliente, items,
      porMayor: r.porMayor, opGravada: r.opGravada, igv: r.igv, opExonerada: r.opExonerada, ahorro: r.ahorro,
      total: r.total, metodoPago: pago.metodo, montoRecibido: pago.metodo === 'EFECTIVO' ? pago.recibido : r.total,
      vuelto, numeroOperacion: pago.numeroOperacion, estadoSunat: ESTADO_NO_ENVIADO, cambiados: {}
    })
    r.items.forEach(i => tx.set(doc(col('movimientos')), datosMovimiento(i.linea.productoId, actuales.get(i.linea.productoId)!,
      local, 'SALIDA', i.linea.cantidad, i.porMayor ? 'Venta al por mayor' : 'Venta al por menor', numero, usuario)))
  })
  return ventaRef.id
}

export function observarVenta(id: string, cb: (v: Venta | null) => void, err: AlError): Cancelar {
  return onSnapshot(doc(db, 'ventas', id), d => cb(d.exists() ? aVenta(d) : null), err)
}

export function observarVentas(cb: (v: Venta[]) => void, err: AlError, max = 300): Cancelar {
  return onSnapshot(query(col('ventas'), orderBy('fecha', 'desc'), limit(max)), snap => cb(snap.docs.map(aVenta)), err)
}

export function observarVentasDesde(desde: Date, cb: (v: Venta[]) => void, err: AlError): Cancelar {
  return onSnapshot(query(col('ventas'), where('fecha', '>=', Timestamp.fromDate(desde))), snap => cb(snap.docs.map(aVenta)), err)
}

// ---------------- Cambios de producto ----------------

/**
 * Cambio con sustento, solo de peluches nacionales: el cliente devuelve unidades de un producto de la
 * venta y se lleva otro peluche nacional. No se devuelve dinero ni se anula la venta. Devuelve la diferencia que paga el cliente (0 si no paga).
 */
export function registrarCambio(venta: Venta, item: ItemVendido, cantidad: number, nuevoId: string, sustento: string,
  metodoDiferencia: MetodoPago | null, local: Local, usuario: Usuario): Promise<number> {
  const ventaRef = doc(db, 'ventas', venta.id)
  return runTransaction(db, async tx => {
    const ventaSnap = await tx.get(ventaRef)
    if (!ventaSnap.exists()) throw new ReglaNegocio('La venta ya no existe')
    const yaCambiado = aVenta(ventaSnap).cambiados[item.productoId] ?? 0
    const devueltoSnap = await tx.get(doc(db, 'productos', item.productoId))
    const nuevo = await leerProducto(tx, nuevoId)
    const error = ReglasCambio.validar(cantidad, item.cantidad - yaCambiado, sustento, item.origen, nuevo.origen)
    if (error) throw new ReglaNegocio(error)
    const precioNuevo = item.porMayor ? nuevo.precioMayor : nuevo.precioUnidad
    const diferencia = ReglasCambio.diferencia(ReglasCambio.pagadoPorUnidad(item.importe, item.cantidad), precioNuevo, cantidad)
    if (diferencia > 0 && !metodoDiferencia) throw new ReglaNegocio('Elige cómo paga el cliente la diferencia')

    if (nuevoId === item.productoId) {
      // Misma pieza por otra unidad (por ejemplo, venía fallada): solo se valida que haya stock.
      ReglasStock.stockDespues(stockEn(nuevo, local.id) + cantidad, 'SALIDA', cantidad, nuevo.nombre)
    } else {
      ponerStock(tx, nuevoId, local.id, ReglasStock.stockDespues(stockEn(nuevo, local.id), 'SALIDA', cantidad, nuevo.nombre))
      if (devueltoSnap.exists()) ponerStock(tx, item.productoId, local.id, stockEn(aProducto(devueltoSnap), local.id) + cantidad)
    }
    tx.update(ventaRef, { [`cambiados.${item.productoId}`]: yaCambiado + cantidad })
    const cobrado = Math.max(diferencia, 0)
    tx.set(doc(col('cambios')), {
      ventaId: venta.id, comprobante: venta.numero, devueltoId: item.productoId, devueltoNombre: item.nombre,
      entregadoId: nuevoId, entregadoNombre: nuevo.nombre, cantidad, diferencia: cobrado,
      metodoDiferencia: cobrado > 0 ? metodoDiferencia : null, sustento: sustento.trim(), usuario: usuario.nombre,
      localId: local.id, localNombre: local.nombre, fecha: Timestamp.now()
    })
    tx.set(doc(col('movimientos')), datosMovimiento(item.productoId, item, local, 'ENTRADA', cantidad, 'Cambio (devuelve cliente)', venta.numero, usuario))
    tx.set(doc(col('movimientos')), datosMovimiento(nuevoId, nuevo, local, 'SALIDA', cantidad, 'Cambio (se entrega)', venta.numero, usuario))
    return cobrado
  })
}

export function observarCambios(cb: (c: Cambio[]) => void, err: AlError, max = 200): Cancelar {
  return onSnapshot(query(col('cambios'), orderBy('fecha', 'desc'), limit(max)), snap => cb(snap.docs.map(aCambio)), err)
}
