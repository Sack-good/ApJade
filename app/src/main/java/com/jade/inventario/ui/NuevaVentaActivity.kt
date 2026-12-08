package com.jade.inventario.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jade.inventario.R
import com.jade.inventario.data.Carrito
import com.jade.inventario.data.Repositorio
import com.jade.inventario.databinding.ActivityNuevaVentaBinding
import com.jade.inventario.databinding.DialogDescuentoBinding
import com.jade.inventario.databinding.ItemLineaVentaBinding
import com.jade.inventario.dominio.ItemCalculado
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.ReglasVenta
import com.jade.inventario.dominio.Usuario
import kotlinx.coroutines.launch

/**
 * Punto de venta: se agregan peluches al carrito y la app aplica sola las reglas de precio
 * (3 o más unidades = todo a precio por mayor) y los descuentos autorizados.
 */
class NuevaVentaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNuevaVentaBinding
    private var productos: List<Producto> = emptyList()
    private var productoElegido: Producto? = null
    private var autorizadores: List<Usuario> = emptyList()
    private val adapter = LineasAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNuevaVentaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.subtitle = getString(R.string.atiende_en, usuarioActual.nombre, localActual.nombre)
        binding.toolbar.inflateMenu(R.menu.menu_nueva_venta)
        binding.toolbar.setOnMenuItemClickListener { confirmarVaciar(); true }

        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        binding.edtProducto.alElegir { texto ->
            productoElegido = productos.find { etiqueta(it) == texto }
            binding.tilProducto.error = null
            mostrarStock()
        }
        binding.btnAgregar.setOnClickListener { agregar() }
        binding.btnCobrar.setOnClickListener {
            if (Carrito.lineas.isEmpty()) aviso(getString(R.string.carrito_vacio))
            else startActivity(Intent(this, CobrarActivity::class.java))
        }

        observar(Repositorio.observarProductos()) { lista ->
            productos = lista
            binding.edtProducto.opciones(lista.map { etiqueta(it) })
            productoElegido = productoElegido?.let { e -> lista.find { it.id == e.id } }
            mostrarStock()
        }
        // Lista de encargados que pueden autorizar descuentos.
        observar(Repositorio.observarUsuarios()) { lista ->
            autorizadores = lista.filter { it.activo && it.rol.puedeAutorizar }
        }
    }

    override fun onResume() {
        super.onResume()
        refrescar()   // al volver del cobro el carrito puede haberse vaciado
    }

    private fun etiqueta(p: Producto) = "${p.nombre} (${p.codigo})"

    private fun mostrarStock() {
        val p = productoElegido
        binding.txtStockDisponible.text = if (p == null) "" else getString(
            R.string.stock_y_precios, p.stockEn(localActual.id), Montos.soles(p.precioUnidad), Montos.soles(p.precioMayor)
        )
    }

    private fun enCarrito(productoId: String) = Carrito.lineas.find { it.productoId == productoId }?.cantidad ?: 0

    private fun agregar() {
        binding.tilProducto.error = null
        binding.tilCantidad.error = null
        val p = productoElegido
        val cantidad = binding.edtCantidad.texto().toIntOrNull()
        if (p == null) { binding.tilProducto.error = getString(R.string.error_elegir_producto); return }
        if (cantidad == null || cantidad <= 0) { binding.tilCantidad.error = " "; return }
        val disponible = p.stockEn(localActual.id) - enCarrito(p.id)
        if (cantidad > disponible) {
            aviso(getString(R.string.error_stock_insuficiente, disponible.coerceAtLeast(0)))
            return
        }
        Carrito.agregar(p, cantidad)
        binding.edtProducto.setText("", false)
        binding.edtCantidad.setText("1")
        productoElegido = null
        mostrarStock()
        refrescar()
    }

    private fun refrescar() {
        val r = Carrito.resumen
        adapter.items = r.items
        adapter.notifyDataSetChanged()
        binding.txtVacio.visibility = if (r.items.isEmpty()) View.VISIBLE else View.GONE

        binding.txtUnidades.text = resources.getQuantityString(R.plurals.unidades_en_carrito, r.unidades, r.unidades)
        binding.txtEtiquetaPrecio.visibility = if (r.items.isEmpty()) View.GONE else View.VISIBLE
        if (r.porMayor) {
            binding.txtEtiquetaPrecio.text = getString(R.string.precio_por_mayor)
            binding.txtEtiquetaPrecio.setBackgroundResource(R.drawable.bg_etiqueta_mayor)
        } else {
            binding.txtEtiquetaPrecio.text = resources.getQuantityString(R.plurals.faltan_para_mayor, r.faltanParaMayor, r.faltanParaMayor)
            binding.txtEtiquetaPrecio.setBackgroundResource(R.drawable.bg_etiqueta_stock_bajo)
        }

        val etiquetas = mutableListOf<String>()
        val valores = mutableListOf<String>()
        if (r.descuentos > 0) { etiquetas += getString(R.string.descuentos); valores += "-" + Montos.soles(r.descuentos) }
        etiquetas += getString(R.string.op_gravada); valores += Montos.soles(r.opGravada)
        etiquetas += getString(R.string.igv); valores += Montos.soles(r.igv)
        if (r.opExonerada > 0) { etiquetas += getString(R.string.op_exonerada); valores += Montos.soles(r.opExonerada) }
        binding.txtEtiquetasResumen.text = etiquetas.joinToString("\n")
        binding.txtValoresResumen.text = valores.joinToString("\n")
        binding.txtTotal.text = Montos.soles(r.total)
        binding.btnCobrar.isEnabled = r.items.isNotEmpty()
        binding.btnCobrar.alpha = if (r.items.isNotEmpty()) 1f else 0.5f
    }

    private fun confirmarVaciar() {
        if (Carrito.lineas.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirmar_vaciar)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.vaciar) { _, _ -> Carrito.vaciar(); refrescar() }
            .show()
    }

    // ---------------- Descuento con autorización ----------------

    private fun pedirDescuento(item: ItemCalculado) {
        val d = DialogDescuentoBinding.inflate(layoutInflater)
        val linea = item.linea
        val esEncargado = usuarioActual.rol.puedeAutorizar
        d.txtInfo.text = getString(R.string.info_descuento, linea.nombre, Montos.soles(linea.precioUnidad), Montos.soles(linea.precioMayor))
        if (linea.descuentoUnitario > 0) d.edtMonto.setText(Montos.numero(linea.descuentoUnitario).replace(",", ""))
        d.seccionAutorizacion.visibility = if (esEncargado) View.GONE else View.VISIBLE
        d.edtAutorizador.opciones(autorizadores.map { it.nombre })

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.aplicar_descuento)
            .setView(d.root)
            .setNegativeButton(R.string.cancelar, null)
            .setNeutralButton(R.string.quitar_descuento, null)
            .setPositiveButton(R.string.aplicar, null)
            .create()
        dialogo.setOnShowListener {
            dialogo.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                Carrito.aplicarDescuento(linea.productoId, 0, null)
                refrescar()
                dialogo.dismiss()
            }
            dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                d.tilMonto.error = null
                d.tilAutorizador.error = null
                d.tilClaveAutorizador.error = null
                val monto = Montos.leer(d.edtMonto.texto())
                val error = if (monto == null) getString(R.string.error_precio) else ReglasVenta.validarDescuento(monto, linea)
                if (error != null) { d.tilMonto.error = error; return@setOnClickListener }

                if (esEncargado) {
                    Carrito.aplicarDescuento(linea.productoId, monto!!, usuarioActual.nombre)
                    refrescar()
                    dialogo.dismiss()
                    return@setOnClickListener
                }
                val autorizador = autorizadores.find { it.nombre == d.edtAutorizador.texto() }
                val clave = d.edtClaveAutorizador.text?.toString().orEmpty()
                if (autorizador == null) { d.tilAutorizador.error = getString(R.string.error_elegir_encargado); return@setOnClickListener }
                if (clave.isEmpty()) { d.tilClaveAutorizador.error = getString(R.string.error_obligatorio); return@setOnClickListener }

                it.isEnabled = false
                lifecycleScope.launch {
                    try {
                        val u = Repositorio.verificarAutorizador(this@NuevaVentaActivity, autorizador.email, clave)
                        Carrito.aplicarDescuento(linea.productoId, monto!!, u.nombre)
                        refrescar()
                        dialogo.dismiss()
                        aviso(getString(R.string.descuento_autorizado, u.nombre))
                    } catch (e: Exception) {
                        d.tilClaveAutorizador.error = mensajeError(e)
                        it.isEnabled = true
                    }
                }
            }
        }
        dialogo.show()
    }

    // ---------------- Lista del carrito ----------------

    private inner class LineasAdapter : RecyclerView.Adapter<LineasAdapter.VH>() {
        var items: List<ItemCalculado> = emptyList()

        inner class VH(val b: ItemLineaVentaBinding) : RecyclerView.ViewHolder(b.root)

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemLineaVentaBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val l = item.linea
            val b = holder.b
            b.txtNombre.text = l.nombre
            val tipoPrecio = getString(if (item.precioAplicado == l.precioMayor && l.precioMayor != l.precioUnidad)
                R.string.por_mayor else R.string.por_unidad)
            val origen = getString(if (l.origen == Origen.NACIONAL) R.string.nacional_sin_igv else R.string.importado)
            b.txtDetalle.text = "${l.codigo} · $origen\n${l.cantidad} × ${Montos.soles(item.precioAplicado)} ($tipoPrecio)"
            b.txtDescuento.visibility = if (item.descuento > 0) View.VISIBLE else View.GONE
            b.txtDescuento.text = getString(R.string.detalle_descuento,
                Montos.soles(item.descuentoUnitario), Montos.soles(item.descuento), l.autorizadoPor.orEmpty())
            b.txtImporte.text = Montos.soles(item.importe)
            b.txtCantidad.text = l.cantidad.toString()

            b.btnMas.setOnClickListener {
                val p = productos.find { it.id == l.productoId }
                if (p != null && l.cantidad + 1 > p.stockEn(localActual.id)) {
                    aviso(getString(R.string.error_stock_insuficiente, p.stockEn(localActual.id)))
                } else {
                    Carrito.cambiarCantidad(l.productoId, l.cantidad + 1); refrescar()
                }
            }
            b.btnMenos.setOnClickListener { Carrito.cambiarCantidad(l.productoId, l.cantidad - 1); refrescar() }
            b.btnQuitar.setOnClickListener { Carrito.quitar(l.productoId); refrescar() }
            b.btnDescuento.setOnClickListener { pedirDescuento(item) }
        }
    }
}
