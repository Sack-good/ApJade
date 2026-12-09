import { Documentos } from './documentos'
import type { Cliente, LineaVenta, Origen, TipoComprobante } from './modelos'

/** Error de una regla del negocio, con un mensaje listo para mostrar. */
export class ReglaNegocio extends Error {
  constructor(mensaje: string) {
    super(mensaje)
    this.name = 'ReglaNegocio'
  }
}

// ---------------- Stock ----------------

export const ReglasStock = {
  /** Stock bajo cuando la cantidad llega al mínimo o queda por debajo. */
  esStockBajo: (stock: number, minimo: number) => stock <= minimo,

  /** Stock después de un movimiento; una salida mayor al stock se rechaza. */
  stockDespues(actual: number, direccion: 'ENTRADA' | 'SALIDA', cantidad: number, nombre = ''): number {
    if (!Number.isInteger(cantidad) || cantidad <= 0) throw new ReglaNegocio('La cantidad debe ser un entero mayor que cero')
    if (direccion === 'ENTRADA') return actual + cantidad
    if (cantidad > actual) {
      throw new ReglaNegocio(`${nombre ? nombre + ': ' : ''}stock insuficiente, hay ${actual} y se pidieron ${cantidad}`)
    }
    return actual - cantidad
  }
}

// ---------------- Ventas ----------------

export interface ItemCalculado {
  linea: LineaVenta
  /** Precio por unidad que se cobra: unidad o por mayor. */
  precioAplicado: number
  porMayor: boolean
  /** Unidades del carrito con el mismo precio (las que se pueden surtir). */
  unidadesGrupo: number
  /** Cuántas unidades del mismo precio faltan para el precio por mayor (0 si ya aplica). */
  faltanParaMayor: number
  /** Lo que paga el cliente por esta línea. */
  importe: number
}

export interface ResumenVenta {
  items: ItemCalculado[]
  unidades: number
  /** true si al menos un producto va a precio por mayor. */
  porMayor: boolean
  /** Lo que ahorra el cliente por el precio por mayor. */
  ahorro: number
  /** Valor de venta de los importados, sin IGV. */
  opGravada: number
  igv: number
  /** Peluches nacionales, que no llevan IGV. */
  opExonerada: number
  total: number
  puedeFactura: boolean
}

/**
 * Reglas de venta (confirmadas por la tienda):
 * - Cada peluche tiene precio por unidad y precio por mayor.
 * - El precio por mayor se aplica desde 3 unidades. Se puede surtir (mezclar modelos) solo entre
 *   peluches que tienen el mismo precio: se cuentan juntas las unidades de igual precio por unidad.
 * - Lo aplica el vendedor directamente; no hay descuentos manuales ni autorización.
 * - Importados: el precio incluye IGV (18 %). Nacionales: sin IGV y solo con boleta.
 */
export const ReglasVenta = {
  MINIMO_POR_MAYOR: 3,
  TASA_IGV: 18,
  /** Desde este total SUNAT exige identificar al cliente en la boleta (S/ 700). */
  TOPE_BOLETA_SIN_DOCUMENTO: 700_00,

  calcular(lineas: LineaVenta[]): ResumenVenta {
    const porPrecio = new Map<number, number>()
    lineas.forEach(l => porPrecio.set(l.precioUnidad, (porPrecio.get(l.precioUnidad) ?? 0) + l.cantidad))
    const items = lineas.map((l): ItemCalculado => {
      const unidadesGrupo = porPrecio.get(l.precioUnidad) ?? 0
      const porMayor = unidadesGrupo >= ReglasVenta.MINIMO_POR_MAYOR
      const precio = porMayor ? l.precioMayor : l.precioUnidad
      return {
        linea: l, precioAplicado: precio, porMayor, unidadesGrupo,
        faltanParaMayor: Math.max(ReglasVenta.MINIMO_POR_MAYOR - unidadesGrupo, 0), importe: precio * l.cantidad
      }
    })
    const suma = (arr: ItemCalculado[]) => arr.reduce((s, i) => s + i.importe, 0)
    const importados = suma(items.filter(i => i.linea.origen === 'IMPORTADO'))
    const nacionales = suma(items.filter(i => i.linea.origen === 'NACIONAL'))
    const opGravada = ReglasVenta.valorSinIgv(importados)
    return {
      items,
      unidades: lineas.reduce((s, l) => s + l.cantidad, 0),
      porMayor: items.some(i => i.porMayor),
      ahorro: items.reduce((s, i) => s + (i.linea.precioUnidad - i.precioAplicado) * i.linea.cantidad, 0),
      opGravada,
      igv: importados - opGravada,
      opExonerada: nacionales,
      total: importados + nacionales,
      puedeFactura: ReglasVenta.puedeEmitirFactura(lineas)
    }
  },

  /** Separa el IGV de un precio que ya lo incluye: valor = precio / 1.18, redondeado al céntimo. */
  valorSinIgv: (conIgv: number) => Math.round((conIgv * 100) / (100 + ReglasVenta.TASA_IGV)),

  /** La factura solo se emite si todos los productos son importados. */
  puedeEmitirFactura: (lineas: LineaVenta[]) => lineas.length > 0 && lineas.every(l => l.origen === 'IMPORTADO'),

  validarCliente(tipo: TipoComprobante, c: Cliente, total: number): string | null {
    const doc = c.numeroDocumento.trim()
    if (tipo === 'FACTURA' && c.tipoDocumento !== 'RUC') return 'La factura necesita el RUC del cliente'
    if (tipo === 'FACTURA' && !c.direccion.trim()) return 'La factura necesita la dirección fiscal del cliente'
    if (c.tipoDocumento === 'DNI' && !Documentos.esDniValido(doc)) return 'El DNI debe tener 8 dígitos'
    if (c.tipoDocumento === 'RUC' && !Documentos.esRucValido(doc)) return 'El RUC no es válido (11 dígitos)'
    if (c.tipoDocumento !== 'SIN_DOCUMENTO' && !c.nombre.trim()) {
      return c.tipoDocumento === 'RUC' ? 'Escribe la razón social' : 'Escribe el nombre del cliente'
    }
    if (c.tipoDocumento === 'SIN_DOCUMENTO' && total >= ReglasVenta.TOPE_BOLETA_SIN_DOCUMENTO) {
      return 'Desde S/ 700 la boleta debe llevar DNI o RUC del cliente'
    }
    return null
  },

  /** Vuelto del pago en efectivo; null si no alcanza. */
  vuelto: (total: number, recibido: number): number | null => (recibido >= total ? recibido - total : null),

  /** Número SUNAT: serie de 4 caracteres y correlativo de 8 dígitos (B001-00000123). */
  numeroComprobante: (serie: string, correlativo: number) => `${serie}-${String(correlativo).padStart(8, '0')}`,

  /** B001/F001 para la tienda 1, B002/F002 para la tienda 2... */
  serieParaTienda: (tipo: TipoComprobante, numeroTienda: number) =>
    (tipo === 'BOLETA' ? 'B' : 'F') + String(numeroTienda).padStart(3, '0')
}

// ---------------- Cambios ----------------

/**
 * Cambio de producto: solo para peluches nacionales (los importados no admiten cambio).
 * No se devuelve dinero ni se anulan ventas. Si el nuevo cuesta más, el cliente paga la
 * diferencia; si cuesta menos, la diferencia no se devuelve.
 */
export const ReglasCambio = {
  pagadoPorUnidad: (importeLinea: number, cantidadLinea: number) =>
    cantidadLinea <= 0 ? 0 : Math.floor(importeLinea / cantidadLinea),

  /** Positivo: lo paga el cliente. Negativo o cero: no se cobra ni se devuelve. */
  diferencia: (pagadoPorUnidad: number, precioNuevo: number, cantidad: number) => (precioNuevo - pagadoPorUnidad) * cantidad,

  validar(cantidad: number, disponible: number, sustento: string, origenDevuelto: Origen = 'NACIONAL',
    origenNuevo: Origen = 'NACIONAL'): string | null {
    if (origenDevuelto !== 'NACIONAL') return 'Los peluches importados no admiten cambio'
    if (origenNuevo !== 'NACIONAL') return 'El cambio solo puede ser por otro peluche nacional'
    if (!Number.isInteger(cantidad) || cantidad <= 0) return 'Ingresa una cantidad mayor que 0'
    if (cantidad > disponible) return `Solo se pueden cambiar ${disponible} unidades de este producto`
    if (sustento.trim().length < 10) return 'Describe el sustento del cambio (mínimo 10 caracteres)'
    return null
  }
}
