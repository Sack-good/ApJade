/*
 * Modelos del negocio de Importaciones Jade.
 * Todos los montos se guardan en CÉNTIMOS (enteros) para no perder centavos:
 * S/ 25.90 se guarda como 2590.
 */

export type Rol = 'ADMIN' | 'ENCARGADO' | 'VENDEDOR'
export const ROLES: Record<Rol, string> = { ADMIN: 'Administrador', ENCARGADO: 'Encargado', VENDEDOR: 'Vendedor' }
/** Encargados y administrador gestionan productos y ven todos los locales. */
export const puedeAutorizar = (rol: Rol) => rol !== 'VENDEDOR'

export type TipoLocal = 'TIENDA' | 'ALMACEN'

/** Importados: precio con IGV, boleta o factura. Nacionales (fabricación propia): sin IGV, solo boleta. */
export type Origen = 'IMPORTADO' | 'NACIONAL'
export const ORIGENES: Record<Origen, string> = {
  IMPORTADO: 'Importado (precio con IGV)',
  NACIONAL: 'Nacional (sin IGV, solo boleta)'
}

export type TipoComprobante = 'BOLETA' | 'FACTURA'
export const COMPROBANTES: Record<TipoComprobante, { etiqueta: string; codigoSunat: string; inicial: string }> = {
  BOLETA: { etiqueta: 'Boleta de venta electrónica', codigoSunat: '03', inicial: 'B' },
  FACTURA: { etiqueta: 'Factura electrónica', codigoSunat: '01', inicial: 'F' }
}

/** Documento del cliente con el código del catálogo 06 de SUNAT. */
export type TipoDocumento = 'SIN_DOCUMENTO' | 'DNI' | 'RUC'
export const DOCUMENTOS: Record<TipoDocumento, { etiqueta: string; codigoSunat: string }> = {
  SIN_DOCUMENTO: { etiqueta: 'Sin documento', codigoSunat: '0' },
  DNI: { etiqueta: 'DNI', codigoSunat: '1' },
  RUC: { etiqueta: 'RUC', codigoSunat: '6' }
}

export type MetodoPago = 'EFECTIVO' | 'YAPE' | 'TRANSFERENCIA' | 'TARJETA'
export const METODOS_PAGO: Record<MetodoPago, string> = {
  EFECTIVO: 'Efectivo', YAPE: 'Yape', TRANSFERENCIA: 'Transferencia', TARJETA: 'Tarjeta'
}
/** Yape, transferencia y tarjeta piden el número de operación como sustento. */
export const pideOperacion = (m: MetodoPago) => m !== 'EFECTIVO'

export interface Empresa {
  ruc: string
  razonSocial: string
  nombreComercial: string
  direccion: string
  telefono: string
}

/** Tienda o almacén. Solo las tiendas venden y tienen series de comprobantes. */
export interface Local {
  id: string
  nombre: string
  tipo: TipoLocal
  direccion: string
  serieBoleta: string
  serieFactura: string
  ultimoBoleta: number
  ultimoFactura: number
}

export interface Usuario {
  uid: string
  nombre: string
  email: string
  rol: Rol
  localId: string
  activo: boolean
}

export interface Producto {
  id: string
  nombre: string
  codigo: string
  modelo: string
  tamano: string
  origen: Origen
  precioUnidad: number
  precioMayor: number
  stockMinimo: number
  /** Unidades por local: id del local -> cantidad. */
  stock: Record<string, number>
}

/** Un producto dentro del carrito de venta. */
export interface LineaVenta {
  productoId: string
  codigo: string
  nombre: string
  origen: Origen
  cantidad: number
  precioUnidad: number
  precioMayor: number
}

export interface Cliente {
  tipoDocumento: TipoDocumento
  numeroDocumento: string
  nombre: string
  direccion: string
}
export const CLIENTES_VARIOS: Cliente = { tipoDocumento: 'SIN_DOCUMENTO', numeroDocumento: '', nombre: 'CLIENTES VARIOS', direccion: '' }

/** Un producto vendido, tal como quedó en el comprobante. */
export interface ItemVendido {
  productoId: string
  codigo: string
  nombre: string
  origen: Origen
  cantidad: number
  precioUnitario: number
  /** true si se cobró a precio por mayor (3 o más unidades del mismo precio). */
  porMayor: boolean
  importe: number
}

/** Venta registrada con su comprobante. Las ventas nunca se anulan ni se borran. */
export interface Venta {
  id: string
  tipo: TipoComprobante
  serie: string
  correlativo: number
  numero: string
  fecha: Date
  localId: string
  localNombre: string
  localDireccion: string
  vendedor: string
  cliente: Cliente
  items: ItemVendido[]
  porMayor: boolean
  opGravada: number
  igv: number
  opExonerada: number
  /** Lo que ahorró el cliente por el precio por mayor. */
  ahorro: number
  total: number
  metodoPago: MetodoPago
  montoRecibido: number
  vuelto: number
  numeroOperacion: string | null
  /** Estado frente a SUNAT. En la demo siempre "NO_ENVIADO". */
  estadoSunat: string
  /** Unidades ya cambiadas por producto (para no cambiar más de lo vendido). */
  cambiados: Record<string, number>
}

export interface Movimiento {
  id: string
  productoId: string
  codigo: string
  nombre: string
  localId: string
  localNombre: string
  direccion: 'ENTRADA' | 'SALIDA'
  cantidad: number
  tipo: string
  detalle: string | null
  usuario: string
  fecha: Date
}

export interface Cambio {
  id: string
  ventaId: string
  comprobante: string
  devueltoNombre: string
  entregadoNombre: string
  cantidad: number
  diferencia: number
  metodoDiferencia: MetodoPago | null
  sustento: string
  usuario: string
  localNombre: string
  fecha: Date
}

/** Solo los peluches nacionales admiten cambio; los importados no. */
export const admiteCambio = (o: Origen) => o === 'NACIONAL'

export const stockEn = (p: Producto, localId: string) => p.stock[localId] ?? 0
export const stockTotal = (p: Producto) => Object.values(p.stock).reduce((a, b) => a + b, 0)
