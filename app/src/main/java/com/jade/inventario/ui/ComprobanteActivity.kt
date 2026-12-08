package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.data.Venta
import com.jade.inventario.databinding.ActivityComprobanteBinding
import com.jade.inventario.sunat.ComprobantePdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Muestra el comprobante emitido (boleta o factura) tal como sale en PDF y permite
 * compartirlo por WhatsApp, correo, etc. Desde aquí también se registra un cambio de producto.
 */
class ComprobanteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityComprobanteBinding
    private var archivo: File? = null
    private var venta: Venta? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityComprobanteBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)

        val recien = intent.getBooleanExtra(EXTRA_RECIEN, false)
        binding.btnNuevaVenta.visibility = if (recien && localActual.vende) View.VISIBLE else View.GONE
        binding.btnNuevaVenta.setOnClickListener {
            startActivity(Intent(this, NuevaVentaActivity::class.java)); finish()
        }
        binding.btnCompartir.setOnClickListener { compartir() }
        binding.btnCambio.setOnClickListener {
            venta?.let { startActivity(CambioActivity.intent(this, it.id)) }
        }

        val id = intent.getStringExtra(EXTRA_ID) ?: return finish()
        lifecycleScope.launch {
            try {
                val v = Repositorio.observarVenta(id).filterNotNull().first()
                venta = v
                binding.toolbar.title = v.numero
                binding.toolbar.subtitle = v.tipo.etiqueta
                val empresa = Sesion.empresa ?: return@launch
                val (pdf, imagen) = withContext(Dispatchers.Default) {
                    val f = ComprobantePdf.generar(this@ComprobanteActivity, empresa, v)
                    f to renderizar(f)
                }
                archivo = pdf
                binding.imgComprobante.setImageBitmap(imagen)
            } catch (e: Exception) {
                aviso(mensajeError(e))
            } finally {
                binding.progreso.visibility = View.GONE
            }
        }
    }

    /** Convierte la página del PDF en imagen para verla dentro de la app. */
    private fun renderizar(pdf: File): Bitmap =
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(0).use { pagina ->
                    val escala = 3
                    val bmp = Bitmap.createBitmap(pagina.width * escala, pagina.height * escala, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    pagina.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }

    private fun compartir() {
        val f = archivo ?: return
        val uri = FileProvider.getUriForFile(this, "$packageName.archivos", f)
        val enviar = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, f.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(enviar, getString(R.string.compartir_pdf)))
    }

    companion object {
        private const val EXTRA_ID = "venta_id"
        private const val EXTRA_RECIEN = "recien"

        fun intent(context: Context, ventaId: String, recienEmitido: Boolean = false) =
            Intent(context, ComprobanteActivity::class.java)
                .putExtra(EXTRA_ID, ventaId)
                .putExtra(EXTRA_RECIEN, recienEmitido)
    }
}
