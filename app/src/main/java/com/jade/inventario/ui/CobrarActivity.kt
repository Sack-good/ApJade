package com.jade.inventario.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.jade.inventario.R
import com.jade.inventario.data.Carrito
import com.jade.inventario.data.Repositorio
import com.jade.inventario.databinding.ActivityCobrarBinding
import com.jade.inventario.dominio.Cliente
import com.jade.inventario.dominio.MetodoPago
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.ReglasVenta
import com.jade.inventario.dominio.TipoComprobante
import com.jade.inventario.dominio.TipoDocumento
import kotlinx.coroutines.launch

/**
 * Cobro de la venta: tipo de comprobante (boleta o factura), datos del cliente (DNI o RUC)
 * y forma de pago al contado (efectivo con vuelto, Yape, transferencia o tarjeta).
 */
class CobrarActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCobrarBinding
    private val resumen get() = Carrito.resumen
    private var tipoDoc = TipoDocumento.SIN_DOCUMENTO
    private var metodo = MetodoPago.EFECTIVO

    private val tipoComprobante get() =
        if (binding.grupoComprobante.checkedButtonId == R.id.btnFactura) TipoComprobante.FACTURA else TipoComprobante.BOLETA

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCobrarBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        if (Carrito.lineas.isEmpty()) { finish(); return }

        val r = resumen
        binding.txtTotal.text = Montos.soles(r.total)
        binding.txtDetalleTotal.text = buildString {
            append(resources.getQuantityString(R.plurals.unidades_en_carrito, r.unidades, r.unidades))
            if (r.porMayor) append(" · ").append(getString(R.string.precio_por_mayor))
            if (r.descuentos > 0) append("\n").append(getString(R.string.incluye_descuentos, Montos.soles(r.descuentos)))
        }

        // La factura solo es posible si todos los peluches son importados.
        binding.btnFactura.isEnabled = r.puedeFactura
        binding.txtAvisoFactura.visibility = if (r.puedeFactura) View.GONE else View.VISIBLE
        binding.grupoComprobante.addOnButtonCheckedListener { _, _, _ -> actualizarCliente() }

        binding.edtTipoDoc.alElegir { texto ->
            tipoDoc = TipoDocumento.entries.first { it.etiqueta == texto }
            actualizarCamposDocumento()
        }
        binding.edtMetodo.opciones(MetodoPago.entries.map { it.etiqueta })
        binding.edtMetodo.setText(metodo.etiqueta, false)
        binding.edtMetodo.alElegir { texto ->
            metodo = MetodoPago.entries.first { it.etiqueta == texto }
            actualizarPago()
        }
        binding.edtRecibido.doAfterTextChanged { mostrarVuelto() }
        binding.btnEmitir.setOnClickListener { emitir() }

        actualizarCliente()
        actualizarPago()
    }

    /** Boleta: sin documento, DNI o RUC. Factura: solo RUC y con dirección. */
    private fun actualizarCliente() {
        val opciones = if (tipoComprobante == TipoComprobante.FACTURA) listOf(TipoDocumento.RUC)
        else TipoDocumento.entries.toList()
        if (tipoDoc !in opciones) tipoDoc = opciones.first()
        binding.edtTipoDoc.opciones(opciones.map { it.etiqueta })
        binding.edtTipoDoc.setText(tipoDoc.etiqueta, false)
        actualizarCamposDocumento()
    }

    private fun actualizarCamposDocumento() {
        val conDoc = tipoDoc != TipoDocumento.SIN_DOCUMENTO
        val factura = tipoComprobante == TipoComprobante.FACTURA
        binding.tilNumDoc.visibility = if (conDoc) View.VISIBLE else View.GONE
        binding.tilNombre.visibility = if (conDoc) View.VISIBLE else View.GONE
        binding.tilDireccion.visibility = if (conDoc) View.VISIBLE else View.GONE
        binding.tilNumDoc.hint = tipoDoc.etiqueta
        binding.tilNumDoc.counterMaxLength = if (tipoDoc == TipoDocumento.RUC) 11 else 8
        binding.tilNumDoc.isCounterEnabled = conDoc
        binding.tilNombre.hint = getString(if (tipoDoc == TipoDocumento.RUC) R.string.razon_social else R.string.nombre_cliente)
        binding.tilDireccion.hint = getString(if (factura) R.string.direccion_fiscal else R.string.direccion_opcional)
        binding.tilTipoDoc.helperText = if (!conDoc && resumen.total >= ReglasVenta.TOPE_BOLETA_SIN_DOCUMENTO)
            getString(R.string.aviso_tope_boleta) else null
    }

    private fun actualizarPago() {
        val efectivo = metodo == MetodoPago.EFECTIVO
        binding.tilRecibido.visibility = if (efectivo) View.VISIBLE else View.GONE
        binding.txtVuelto.visibility = if (efectivo) View.VISIBLE else View.GONE
        binding.tilOperacion.visibility = if (metodo.pideOperacion) View.VISIBLE else View.GONE
        binding.tilOperacion.helperText = getString(R.string.ayuda_operacion)
        mostrarVuelto()
    }

    private fun mostrarVuelto() {
        val recibido = Montos.leer(binding.edtRecibido.texto())
        val vuelto = recibido?.let { ReglasVenta.vuelto(resumen.total, it) }
        binding.txtVuelto.text = when {
            recibido == null -> ""
            vuelto == null -> getString(R.string.falta_dinero, Montos.soles(resumen.total - recibido))
            else -> getString(R.string.vuelto, Montos.soles(vuelto))
        }
    }

    private fun emitir() {
        listOf(binding.tilNumDoc, binding.tilNombre, binding.tilDireccion, binding.tilRecibido, binding.tilOperacion)
            .forEach { it.error = null }
        val r = resumen
        val cliente = if (tipoDoc == TipoDocumento.SIN_DOCUMENTO) Cliente.VARIOS else Cliente(
            tipoDoc, binding.edtNumDoc.texto(), binding.edtNombre.texto().uppercase(), binding.edtDireccion.texto()
        )
        ReglasVenta.validarCliente(tipoComprobante, cliente, r.total)?.let { error ->
            when {
                error.contains("DNI") || error.contains("RUC") -> binding.tilNumDoc.error = error
                error.contains("dirección") -> binding.tilDireccion.error = error
                error.contains("700") -> binding.tilTipoDoc.error = error
                else -> binding.tilNombre.error = error
            }
            return
        }
        val recibido = if (metodo == MetodoPago.EFECTIVO) Montos.leer(binding.edtRecibido.texto()) ?: r.total else r.total
        if (metodo == MetodoPago.EFECTIVO && ReglasVenta.vuelto(r.total, recibido) == null) {
            binding.tilRecibido.error = getString(R.string.error_monto_recibido); return
        }
        val operacion = binding.edtOperacion.texto()
        if (metodo.pideOperacion && operacion.isEmpty()) {
            binding.tilOperacion.error = getString(R.string.error_obligatorio); return
        }

        cargando(true)
        lifecycleScope.launch {
            try {
                val id = Repositorio.registrarVenta(
                    tipoComprobante, cliente, Carrito.lineas,
                    Repositorio.Pago(metodo, recibido, operacion.ifEmpty { null }),
                    localActual, usuarioActual
                )
                Carrito.vaciar()
                startActivity(ComprobanteActivity.intent(this@CobrarActivity, id, recienEmitido = true))
                finish()
            } catch (e: Exception) {
                cargando(false)
                aviso(mensajeError(e))
            }
        }
    }

    private fun cargando(si: Boolean) {
        binding.btnEmitir.isEnabled = !si
        binding.progreso.visibility = if (si) View.VISIBLE else View.GONE
    }
}
