import { jsPDF } from 'jspdf'
import QRCode from 'qrcode'
import { Montos } from '../dominio/documentos'
import { COMPROBANTES, DOCUMENTOS, METODOS_PAGO, type Empresa, type Venta } from '../dominio/modelos'

/*
 * Representación impresa del comprobante en formato ticket de 80 mm, con el mismo orden que el
 * modelo de Nubefact que envió la empresa: emisor, tipo y número, adquirente, fechas, detalle,
 * totales, importe en letras, leyenda, resumen y código QR.
 */

const ANCHO = 80
const M = 5
const fmtFecha = (d: Date) => d.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit', year: 'numeric' })
const fmtHora = (d: Date) => d.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })
const sinComas = (c: number) => Montos.numero(c).replace(/,/g, '')

/** Texto del QR según SUNAT: RUC|tipo|serie|número|IGV|total|fecha|tipo doc.|número doc.| */
export function textoQr(e: Empresa, v: Venta): string {
  const f = v.fecha
  const iso = `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, '0')}-${String(f.getDate()).padStart(2, '0')}`
  return [e.ruc, COMPROBANTES[v.tipo].codigoSunat, v.serie, String(v.correlativo), sinComas(v.igv), sinComas(v.total), iso,
    DOCUMENTOS[v.cliente.tipoDocumento].codigoSunat, v.cliente.numeroDocumento || '-'].join('|') + '|'
}

class Ticket {
  y = M
  constructor(readonly pdf: jsPDF | null, readonly medidor: jsPDF) {}

  private fuente(tam: number, negrita: boolean) {
    for (const p of [this.pdf, this.medidor]) { p?.setFont('helvetica', negrita ? 'bold' : 'normal'); p?.setFontSize(tam) }
  }
  private alto = (tam: number) => tam * 0.42

  centrado(texto: string, tam = 7.5, negrita = false) {
    this.fuente(tam, negrita)
    for (const l of this.medidor.splitTextToSize(texto, ANCHO - 2 * M) as string[]) {
      this.y += this.alto(tam)
      this.pdf?.text(l, ANCHO / 2, this.y, { align: 'center' })
    }
  }

  /** Etiqueta en negrita seguida de su valor, como "FECHA EMISIÓN: 29/04/2021". */
  campo(etiqueta: string, valor: string, tam = 7.5) {
    this.fuente(tam, true)
    const ancho = this.medidor.getTextWidth(etiqueta + ' ')
    this.fuente(tam, false)
    const lineas = this.medidor.splitTextToSize(valor, ANCHO - 2 * M - ancho) as string[]
    lineas.forEach((l, i) => {
      this.y += this.alto(tam)
      if (i === 0) { this.fuente(tam, true); this.pdf?.text(etiqueta, M, this.y); this.fuente(tam, false) }
      this.pdf?.text(l, M + ancho, this.y)
    })
  }

  parrafo(texto: string, tam = 7.5, negrita = false, sangria = 0) {
    this.fuente(tam, negrita)
    for (const l of this.medidor.splitTextToSize(texto, ANCHO - 2 * M - sangria) as string[]) {
      this.y += this.alto(tam)
      this.pdf?.text(l, M + sangria, this.y)
    }
  }

  /** Fila de totales: etiqueta a la derecha, "S/" y monto alineado. */
  total(etiqueta: string, centimos: number, tam = 7.5, negrita = true) {
    this.fuente(tam, negrita)
    this.y += this.alto(tam) + 0.4
    this.pdf?.text(etiqueta, 50, this.y, { align: 'right' })
    this.pdf?.text('S/', 55, this.y)
    this.fuente(tam, negrita)
    this.pdf?.text(Montos.numero(centimos), ANCHO - M, this.y, { align: 'right' })
  }

  linea() {
    this.y += 1.8
    this.pdf?.setLineWidth(0.15)
    this.pdf?.setDrawColor(150)
    this.pdf?.line(M, this.y, ANCHO - M, this.y)
    this.y += 0.6
  }

  espacio(mm: number) { this.y += mm }

  detalle(v: Venta) {
    this.fuente(7, true)
    this.y += this.alto(7)
    this.pdf?.text('[ CANT. ] DESCRIPCIÓN', M, this.y)
    this.pdf?.text('P/U', 56, this.y, { align: 'right' })
    this.pdf?.text('TOTAL', ANCHO - M, this.y, { align: 'right' })
    this.espacio(1.2)
    for (const it of v.items) {
      this.fuente(7.5, false)
      const desc = `${it.nombre} (${it.codigo})${it.origen === 'NACIONAL' ? ' *' : ''}`
      const lineas = this.medidor.splitTextToSize(`[ ${it.cantidad} ] ${desc}`, 38) as string[]
      lineas.forEach((l, i) => {
        this.y += this.alto(7.5)
        if (i === 0) {
          this.fuente(7.5, true); this.pdf?.text(`[ ${it.cantidad} ]`, M, this.y)
          const w = this.medidor.getTextWidth(`[ ${it.cantidad} ] `)
          this.fuente(7.5, false); this.pdf?.text(l.replace(`[ ${it.cantidad} ] `, ''), M + w, this.y)
          this.pdf?.text(Montos.numero(it.precioUnitario), 56, this.y, { align: 'right' })
          this.pdf?.text(Montos.numero(it.precioUnitario * it.cantidad), ANCHO - M, this.y, { align: 'right' })
        } else {
          this.pdf?.text(l, M, this.y)
        }
      })
      if (it.porMayor) {
        this.fuente(6.8, false)
        this.y += this.alto(6.8)
        this.pdf?.text('Precio por mayor', M + 3, this.y)
      }
      this.espacio(0.8)
    }
  }

  qr(png: string | null, lado = 30) {
    this.espacio(1.5)
    if (png) this.pdf?.addImage(png, 'PNG', (ANCHO - lado) / 2, this.y, lado, lado)
    this.y += lado
  }

  sello() {
    // Marca de agua de la demo, como el "SIN VALOR LEGAL" del modelo.
    if (!this.pdf) return
    this.pdf.saveGraphicsState()
    this.pdf.setTextColor(240, 120, 160)
    this.pdf.setFont('helvetica', 'bold')
    this.pdf.setFontSize(20)
    this.pdf.text('SIN VALOR LEGAL', ANCHO / 2, 95, { align: 'center', angle: 25 })
    this.pdf.restoreGraphicsState()
    this.pdf.setTextColor(0, 0, 0)
  }
}

function dibujar(t: Ticket, e: Empresa, v: Venta, qr: string | null, demo: boolean) {
  const tipo = COMPROBANTES[v.tipo].etiqueta.toUpperCase()
  t.centrado(e.nombreComercial || e.razonSocial, 9.5, true)
  if (e.nombreComercial && e.nombreComercial.toUpperCase() !== e.razonSocial.toUpperCase()) t.centrado(e.razonSocial, 7.5)
  t.centrado(e.direccion, 7.5)
  if (v.localDireccion && v.localDireccion !== e.direccion) t.centrado(`${v.localNombre}: ${v.localDireccion}`, 7)
  if (e.telefono) t.centrado(`Telf. ${e.telefono}`, 7)
  t.centrado(`RUC ${e.ruc}`, 8, true)
  t.centrado(tipo, 8, true)
  t.centrado(v.numero, 8.5, true)
  t.espacio(1.5)

  t.parrafo('ADQUIRENTE', 7.5, true)
  const c = v.cliente
  if (c.tipoDocumento === 'SIN_DOCUMENTO') {
    t.parrafo('PÚBLICO EN GENERAL')
  } else {
    t.parrafo(`${DOCUMENTOS[c.tipoDocumento].etiqueta}: ${c.numeroDocumento}`)
    t.parrafo(c.nombre)
    if (c.direccion) t.parrafo(c.direccion)
  }
  t.espacio(1.2)
  t.campo('FECHA EMISIÓN:', `${fmtFecha(v.fecha)} ${fmtHora(v.fecha)}`)
  t.campo('FECHA DE VENC:', fmtFecha(v.fecha))
  t.campo('MONEDA:', 'SOLES')
  t.campo('IGV:', '18.00 %')
  t.campo('FORMA DE PAGO:', `CONTADO - ${METODOS_PAGO[v.metodoPago].toUpperCase()}`)
  t.linea()

  t.detalle(v)
  t.linea()
  t.total('GRAVADA', v.opGravada)
  t.total('EXONERADA', v.opExonerada)
  t.total('IGV', v.igv)
  t.total('TOTAL', v.total, 8.5)
  t.espacio(1.5)
  t.campo('IMPORTE EN LETRAS:', Montos.enLetras(v.total))
  if (v.metodoPago === 'EFECTIVO' && v.vuelto > 0) {
    t.campo('RECIBIDO:', Montos.soles(v.montoRecibido))
    t.campo('VUELTO:', Montos.soles(v.vuelto))
  }
  if (v.numeroOperacion) t.campo('N.° OPERACIÓN:', v.numeroOperacion)
  t.campo('VENDEDOR:', v.vendedor)
  if (v.ahorro > 0) t.campo('AHORRO POR MAYOR:', Montos.soles(v.ahorro))
  if (v.items.some(i => i.origen === 'NACIONAL')) t.parrafo('* Producto nacional, no gravado con IGV.', 6.8)
  t.linea()

  t.centrado(`Representación impresa de la ${tipo}.`, 7)
  t.centrado('Resumen:', 7, true)
  t.centrado(demo ? 'Se genera al enviar el comprobante a SUNAT' : '-', 7)
  t.qr(qr)
  t.espacio(1)
  t.centrado('Cambios solo de peluches nacionales,', 6.8)
  t.centrado('con comprobante y sustento.', 6.8)
  t.centrado('No hay devolución de dinero.', 6.8)
  t.centrado('¡Gracias por su compra!', 7.5, true)
  if (demo) t.centrado('DEMO: comprobante no enviado a SUNAT', 6.8, true)
}

/** Genera el PDF del comprobante. */
export async function generarComprobante(e: Empresa, v: Venta, demo = true): Promise<jsPDF> {
  const medidor = new jsPDF({ unit: 'mm', format: [ANCHO, 300] })
  const medida = new Ticket(null, medidor)
  dibujar(medida, e, v, null, demo)
  const alto = Math.max(medida.y + M, 120)

  const pdf = new jsPDF({ unit: 'mm', format: [ANCHO, alto] })
  pdf.setProperties({ title: v.numero, subject: COMPROBANTES[v.tipo].etiqueta, creator: 'Importaciones Jade' })
  const qr = await QRCode.toDataURL(textoQr(e, v), { margin: 0, width: 300, errorCorrectionLevel: 'M' })
  const t = new Ticket(pdf, medidor)
  if (demo) t.sello()
  dibujar(t, e, v, qr, demo)
  return pdf
}
