package com.jade.inventario.sunat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.jade.inventario.data.Venta
import com.jade.inventario.dominio.Empresa
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.TipoComprobante
import com.jade.inventario.dominio.TipoDocumento
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Genera la representación impresa del comprobante en PDF, en formato ticket de 80 mm,
 * con los datos que exige SUNAT: emisor y RUC, tipo y número, fecha, cliente, detalle,
 * op. gravada, IGV, total, monto en letras y código QR.
 */
object ComprobantePdf {

    private const val ANCHO = 226f      // 80 mm en puntos
    private const val MARGEN = 12f

    fun generar(context: Context, empresa: Empresa, venta: Venta): File {
        // Primera pasada solo para medir la altura del ticket; la segunda dibuja.
        val alto = Dibujo(null).apply { contenido(empresa, venta) }.y + MARGEN
        val doc = PdfDocument()
        val pagina = doc.startPage(PdfDocument.PageInfo.Builder(ANCHO.toInt(), alto.toInt(), 1).create())
        pagina.canvas.drawColor(Color.WHITE)
        Dibujo(pagina.canvas).contenido(empresa, venta)
        doc.finishPage(pagina)

        val carpeta = File(context.cacheDir, "comprobantes").apply { mkdirs() }
        val archivo = File(carpeta, "${venta.numero}.pdf")
        FileOutputStream(archivo).use { doc.writeTo(it) }
        doc.close()
        return archivo
    }

    /** Texto del QR según SUNAT: RUC|tipo|serie|número|IGV|total|fecha|tipo doc.|número doc.| */
    fun textoQr(empresa: Empresa, venta: Venta): String {
        val fecha = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(venta.fecha)
        fun m(c: Long) = Montos.numero(c).replace(",", "")
        return listOf(
            empresa.ruc, venta.tipo.codigoSunat, venta.serie, venta.correlativo.toString(),
            m(venta.igv), m(venta.total), fecha, venta.cliente.tipoDocumento.codigoSunat,
            venta.cliente.numeroDocumento.ifEmpty { "-" }
        ).joinToString("|") + "|"
    }

    private class Dibujo(val canvas: Canvas?) {
        var y = MARGEN
        private val ancho = ANCHO - 2 * MARGEN
        private val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "PE"))

        private fun pincel(tam: Float, negrita: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = tam
            typeface = Typeface.create(Typeface.SANS_SERIF, if (negrita) Typeface.BOLD else Typeface.NORMAL)
        }

        fun contenido(empresa: Empresa, v: Venta) {
            val esFactura = v.tipo == TipoComprobante.FACTURA
            if (empresa.nombreComercial.isNotBlank()) centrado(empresa.nombreComercial.uppercase(), 11f, true)
            centrado(empresa.razonSocial, 8f, !empresa.nombreComercial.isNotBlank())
            centrado("RUC ${empresa.ruc}", 8f, true)
            centrado(empresa.direccion, 7f)
            if (v.localDireccion.isNotBlank() && v.localDireccion != empresa.direccion) {
                centrado("${v.localNombre}: ${v.localDireccion}", 7f)
            }
            if (empresa.telefono.isNotBlank()) centrado("Tel. ${empresa.telefono}", 7f)
            espacio(4f)
            recuadro(v.tipo.etiqueta.uppercase(), v.numero)
            espacio(4f)

            fila("Fecha de emisión:", fecha.format(v.fecha), 7.5f)
            fila("Moneda:", "SOLES (PEN)", 7.5f)
            val c = v.cliente
            if (c.tipoDocumento == TipoDocumento.SIN_DOCUMENTO) {
                fila("Cliente:", "CLIENTES VARIOS", 7.5f)
            } else {
                parrafo((if (esFactura) "Razón social: " else "Cliente: ") + c.nombre, 7.5f)
                fila("${c.tipoDocumento.etiqueta}:", c.numeroDocumento, 7.5f)
                if (c.direccion.isNotBlank()) parrafo("Dirección: ${c.direccion}", 7.5f)
            }
            linea()

            fila("CANT. / DESCRIPCIÓN", "IMPORTE", 7f, true)
            linea()
            v.items.forEach { item ->
                val marca = if (item.origen == Origen.NACIONAL) " *" else ""
                parrafo("${item.cantidad} x ${item.nombre} (${item.codigo})$marca", 7.5f)
                fila("   P. unit. ${Montos.numero(item.precioUnitario)}", Montos.numero(item.cantidad * item.precioUnitario), 7.5f)
                if (item.descuento > 0) {
                    fila("   Descuento (${Montos.numero(item.descuentoUnitario)} c/u)", "-" + Montos.numero(item.descuento), 7.5f)
                }
            }
            linea()
            if (v.porMayor) parrafo("Precio por mayor aplicado (3 o más unidades)", 7f)
            if (v.descuentos > 0) fila("Descuentos", "-" + Montos.soles(v.descuentos), 7.5f)
            fila("Op. gravada", Montos.soles(v.opGravada), 7.5f)
            fila("Op. exonerada", Montos.soles(v.opExonerada), 7.5f)
            fila("IGV (18 %)", Montos.soles(v.igv), 7.5f)
            fila("TOTAL A PAGAR", Montos.soles(v.total), 10f, true)
            espacio(2f)
            parrafo("SON: ${Montos.enLetras(v.total)}", 7f)
            linea()

            fila("Forma de pago:", "Contado - ${v.metodoPago.etiqueta}", 7.5f)
            v.numeroOperacion?.takeIf { it.isNotBlank() }?.let { fila("N.° de operación:", it, 7.5f) }
            if (v.vuelto > 0) {
                fila("Recibido:", Montos.soles(v.montoRecibido), 7.5f)
                fila("Vuelto:", Montos.soles(v.vuelto), 7.5f)
            }
            fila("Vendedor:", v.vendedor, 7.5f)
            if (v.items.any { it.origen == Origen.NACIONAL }) {
                parrafo("* Producto nacional, no gravado con IGV.", 6.5f)
            }
            espacio(6f)
            qr(textoQr(empresa, v))
            espacio(4f)
            centrado("Representación impresa de la", 7f)
            centrado(v.tipo.etiqueta.uppercase(), 7f, true)
            espacio(2f)
            centrado("VERSIÓN DEMO: no enviado a SUNAT,", 7f, true)
            centrado("sin valor tributario.", 7f, true)
            espacio(2f)
            centrado("No se aceptan devoluciones de dinero.", 6.5f)
            centrado("Cambios solo con comprobante y sustento.", 6.5f)
            centrado("¡Gracias por su compra!", 7.5f, true)
        }

        private fun espacio(alto: Float) { y += alto }

        private fun centrado(texto: String, tam: Float, negrita: Boolean = false) {
            val p = pincel(tam, negrita).apply { textAlign = Paint.Align.CENTER }
            partir(texto, p, ancho).forEach { l ->
                y += tam + 2f
                canvas?.drawText(l, ANCHO / 2, y, p)
            }
        }

        private fun parrafo(texto: String, tam: Float, negrita: Boolean = false) {
            val p = pincel(tam, negrita)
            partir(texto, p, ancho).forEach { l ->
                y += tam + 2f
                canvas?.drawText(l, MARGEN, y, p)
            }
        }

        /** Texto a la izquierda y monto a la derecha en la misma línea. */
        private fun fila(izq: String, der: String, tam: Float, negrita: Boolean = false) {
            val p = pincel(tam, negrita)
            val anchoDer = p.measureText(der)
            val lineas = partir(izq, p, ancho - anchoDer - 6f)
            lineas.forEachIndexed { i, l ->
                y += tam + 2f
                canvas?.drawText(l, MARGEN, y, p)
                if (i == 0) canvas?.drawText(der, ANCHO - MARGEN - anchoDer, y, p)
            }
        }

        private fun linea() {
            y += 4f
            canvas?.drawLine(MARGEN, y, ANCHO - MARGEN, y, Paint().apply {
                color = Color.BLACK; strokeWidth = 0.5f
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f, 2f), 0f)
            })
            y += 2f
        }

        private fun recuadro(titulo: String, numero: String) {
            val inicio = y
            espacio(2f)
            centrado(titulo, 8f, true)
            centrado(numero, 10f, true)
            y += 5f
            canvas?.drawRoundRect(RectF(MARGEN, inicio, ANCHO - MARGEN, y), 4f, 4f, Paint().apply {
                style = Paint.Style.STROKE; color = Color.BLACK; strokeWidth = 0.8f
            })
        }

        private fun qr(texto: String) {
            val tam = 90
            if (canvas != null) {
                val matriz = QRCodeWriter().encode(
                    texto, BarcodeFormat.QR_CODE, tam * 3, tam * 3, mapOf(EncodeHintType.MARGIN to 0)
                )
                val bmp = Bitmap.createBitmap(matriz.width, matriz.height, Bitmap.Config.ARGB_8888)
                for (x in 0 until matriz.width) for (yy in 0 until matriz.height) {
                    bmp.setPixel(x, yy, if (matriz.get(x, yy)) Color.BLACK else Color.WHITE)
                }
                val izq = (ANCHO - tam) / 2
                canvas.drawBitmap(bmp, null, RectF(izq, y, izq + tam, y + tam), null)
            }
            y += tam
        }

        /** Parte un texto en líneas que entren en [max] puntos de ancho. */
        private fun partir(texto: String, p: Paint, max: Float): List<String> {
            val resultado = mutableListOf<String>()
            var actual = ""
            texto.split(" ").forEach { palabra ->
                val prueba = if (actual.isEmpty()) palabra else "$actual $palabra"
                if (p.measureText(prueba) <= max || actual.isEmpty()) actual = prueba
                else { resultado += actual; actual = palabra }
            }
            if (actual.isNotEmpty()) resultado += actual
            return resultado.ifEmpty { listOf("") }
        }
    }
}
