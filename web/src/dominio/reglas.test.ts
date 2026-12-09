import { describe, expect, it } from 'vitest'
import { Documentos, Montos } from './documentos'
import type { Cliente, LineaVenta, Origen } from './modelos'
import { CLIENTES_VARIOS } from './modelos'
import { ReglasCambio, ReglasStock, ReglasVenta } from './reglas'

let n = 0
const linea = (cant: number, unidad: number, mayor: number, origen: Origen = 'IMPORTADO'): LineaVenta => ({
  productoId: 'id' + ++n, codigo: 'C', nombre: 'Peluche', origen, cantidad: cant, precioUnidad: unidad, precioMayor: mayor
})

describe('Stock', () => {
  it('stock bajo al llegar al mínimo', () => {
    expect(ReglasStock.esStockBajo(5, 5)).toBe(true)
    expect(ReglasStock.esStockBajo(6, 5)).toBe(false)
  })
  it('entradas suman y salidas restan', () => {
    expect(ReglasStock.stockDespues(10, 'ENTRADA', 5)).toBe(15)
    expect(ReglasStock.stockDespues(10, 'SALIDA', 3)).toBe(7)
  })
  it('rechaza salida mayor al stock y cantidad cero', () => {
    expect(() => ReglasStock.stockDespues(2, 'SALIDA', 3)).toThrow(/insuficiente/)
    expect(() => ReglasStock.stockDespues(2, 'ENTRADA', 0)).toThrow()
  })
})

describe('Precios por unidad y por mayor', () => {
  it('2 unidades van a precio por unidad', () => {
    const r = ReglasVenta.calcular([linea(1, 3000, 2500), linea(1, 3000, 2600)])
    expect(r.porMayor).toBe(false)
    expect(r.total).toBe(6000)
    expect(r.items[0].faltanParaMayor).toBe(1)
  })
  it('3 unidades surtidas del mismo precio pasan a precio por mayor', () => {
    const r = ReglasVenta.calcular([linea(2, 3000, 2500), linea(1, 3000, 2600)])
    expect(r.items.every(i => i.porMayor)).toBe(true)
    expect(r.total).toBe(2 * 2500 + 2600)
    expect(r.ahorro).toBe(2 * 500 + 400)
  })
  it('no se surten peluches de precios distintos', () => {
    const r = ReglasVenta.calcular([linea(2, 3000, 2500), linea(1, 4000, 3500)])
    expect(r.porMayor).toBe(false)
    expect(r.total).toBe(2 * 3000 + 4000)
  })
  it('cada grupo de precio se evalúa por separado', () => {
    const r = ReglasVenta.calcular([linea(3, 3000, 2500), linea(1, 4000, 3500)])
    expect(r.items.map(i => i.porMayor)).toEqual([true, false])
    expect(r.total).toBe(3 * 2500 + 4000)
    expect(r.items[1].faltanParaMayor).toBe(2)
  })
  it('separa el IGV de los importados', () => {
    const r = ReglasVenta.calcular([linea(1, 11800, 10000)])
    expect([r.opGravada, r.igv, r.total]).toEqual([10000, 1800, 11800])
  })
  it('nacionales sin IGV y sin factura', () => {
    const r = ReglasVenta.calcular([linea(1, 2000, 1500, 'NACIONAL'), linea(1, 11800, 10000)])
    expect([r.opExonerada, r.opGravada, r.igv, r.total]).toEqual([2000, 10000, 1800, 13800])
    expect(r.puedeFactura).toBe(false)
  })
})

describe('Comprobantes', () => {
  it('factura exige RUC y dirección', () => {
    const conDni: Cliente = { tipoDocumento: 'DNI', numeroDocumento: '12345678', nombre: 'Ana', direccion: 'Lima' }
    expect(ReglasVenta.validarCliente('FACTURA', conDni, 1000)).not.toBeNull()
    const ok: Cliente = { tipoDocumento: 'RUC', numeroDocumento: '20100070970', nombre: 'EMPRESA SAC', direccion: 'Av. Lima 123' }
    expect(ReglasVenta.validarCliente('FACTURA', ok, 1000)).toBeNull()
  })
  it('boleta desde S/ 700 exige documento', () => {
    expect(ReglasVenta.validarCliente('BOLETA', CLIENTES_VARIOS, 69999)).toBeNull()
    expect(ReglasVenta.validarCliente('BOLETA', CLIENTES_VARIOS, 70000)).not.toBeNull()
  })
  it('numeración SUNAT', () => {
    expect(ReglasVenta.numeroComprobante('B001', 123)).toBe('B001-00000123')
    expect(ReglasVenta.serieParaTienda('FACTURA', 2)).toBe('F002')
  })
  it('vuelto', () => {
    expect(ReglasVenta.vuelto(3500, 5000)).toBe(1500)
    expect(ReglasVenta.vuelto(3500, 3000)).toBeNull()
  })
})

describe('Cambios', () => {
  it('solo se cobra la diferencia positiva', () => {
    expect(ReglasCambio.diferencia(2500, 3500, 1)).toBe(1000)
    expect(ReglasCambio.diferencia(3000, 2500, 1)).toBe(-500)
  })
  it('solo los nacionales admiten cambio', () => {
    expect(ReglasCambio.validar(1, 2, 'Costura rota en el brazo', 'IMPORTADO')).toMatch(/importados/)
    expect(ReglasCambio.validar(1, 2, 'Costura rota en el brazo', 'NACIONAL', 'IMPORTADO')).toMatch(/nacional/)
  })
  it('valida cantidad y sustento', () => {
    expect(ReglasCambio.validar(3, 2, 'Costura rota en el brazo')).not.toBeNull()
    expect(ReglasCambio.validar(1, 2, 'corto')).not.toBeNull()
    expect(ReglasCambio.validar(1, 2, 'Costura rota en el brazo')).toBeNull()
  })
})

describe('Documentos y montos', () => {
  it('RUC y DNI', () => {
    expect(Documentos.esRucValido('20100070970')).toBe(true)
    expect(Documentos.esRucValido('20131312955')).toBe(true)
    expect(Documentos.esRucValido('20100070971')).toBe(false)
    expect(Documentos.esDniValido('12345678')).toBe(true)
    expect(Documentos.esDniValido('1234567a')).toBe(false)
  })
  it('formato y lectura de soles', () => {
    expect(Montos.soles(259050)).toBe('S/ 2,590.50')
    expect(Montos.soles(5)).toBe('S/ 0.05')
    expect(Montos.leer('25.9')).toBe(2590)
    expect(Montos.leer('25,90')).toBe(2590)
    expect(Montos.leer('2.999')).toBeNull()
    expect(Montos.leer('abc')).toBeNull()
  })
  it('monto en letras', () => {
    expect(Montos.enLetras(12050)).toBe('CIENTO VEINTE CON 50/100 SOLES')
    expect(Montos.enLetras(10000)).toBe('CIEN CON 00/100 SOLES')
    expect(Montos.enLetras(2153100)).toBe('VEINTIÚN MIL QUINIENTOS TREINTA Y UNO CON 00/100 SOLES')
    expect(Montos.enLetras(120000000)).toBe('UN MILLÓN DOSCIENTOS MIL CON 00/100 SOLES')
    expect(Montos.enLetras(90)).toBe('CERO CON 90/100 SOLES')
  })
})
