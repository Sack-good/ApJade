package com.jade.inventario.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.databinding.ActivityMovimientosBinding
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.ReglasStock
import kotlinx.coroutines.launch

/**
 * Entradas, salidas y traslados del local actual. Las ventas no se registran aquí sino en
 * "Nueva venta", que además emite el comprobante.
 */
class MovimientosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMovimientosBinding
    private var productos: List<Producto> = emptyList()
    private var productoElegido: Producto? = null
    private var destinos: List<Local> = emptyList()
    private var destinoElegido: Local? = null

    private val modo get() = binding.tabs.selectedTabPosition   // 0 entrada, 1 salida, 2 traslado

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMovimientosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.subtitle = localActual.nombre
        binding.toolbar.inflateMenu(R.menu.menu_movimientos)
        binding.toolbar.setOnMenuItemClickListener {
            startActivity(Intent(this, HistorialActivity::class.java)); true
        }

        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = actualizarModo()
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        binding.edtProducto.alElegir { texto ->
            productoElegido = productos.find { etiqueta(it) == texto }
            binding.tilProducto.error = null
            mostrarStockDisponible()
        }

        destinos = Sesion.locales.filter { it.id != localActual.id }
        binding.edtDestino.opciones(destinos.map { it.nombre })
        binding.edtDestino.alElegir { texto -> destinoElegido = destinos.find { it.nombre == texto } }
        binding.btnRegistrar.setOnClickListener { registrar() }

        observar(Repositorio.observarProductos()) { lista ->
            productos = lista
            binding.edtProducto.opciones(lista.map { etiqueta(it) })
            productoElegido = productoElegido?.let { elegido -> lista.find { it.id == elegido.id } }
            mostrarStockDisponible()
        }
        actualizarModo()
    }

    private fun etiqueta(p: Producto) = "${p.nombre} (${p.codigo})"

    private fun actualizarModo() {
        val traslado = modo == 2
        val entrada = modo == 0
        binding.tilTipo.visibility = if (traslado) View.GONE else View.VISIBLE
        binding.tilProcedencia.visibility = if (traslado) View.GONE else View.VISIBLE
        binding.tilDestino.visibility = if (traslado) View.VISIBLE else View.GONE
        if (!traslado) {
            val tipos = resources.getStringArray(if (entrada) R.array.tipos_entrada else R.array.tipos_salida).toList()
            binding.edtTipo.opciones(tipos)
            binding.edtTipo.setText(tipos.first(), false)
            binding.tilProcedencia.hint = getString(if (entrada) R.string.procedencia_opcional else R.string.destino_opcional)
            binding.tilProcedencia.helperText = getString(if (entrada) R.string.ayuda_procedencia else R.string.ayuda_destino)
        }
        binding.btnRegistrar.text = getString(
            when (modo) { 0 -> R.string.registrar_entrada; 1 -> R.string.registrar_salida; else -> R.string.registrar_traslado }
        )
        binding.btnRegistrar.setBackgroundResource(
            if (entrada) R.drawable.bg_grad_jade_pildora else R.drawable.bg_grad_naranja_pildora
        )
        binding.tilCantidad.error = null
    }

    private fun mostrarStockDisponible() {
        val p = productoElegido
        binding.txtStockDisponible.text =
            if (p == null) "" else getString(R.string.stock_en_local, localActual.nombre, p.stockEn(localActual.id), p.stockMinimo)
    }

    private fun registrar() {
        binding.tilProducto.error = null
        binding.tilCantidad.error = null
        binding.tilDestino.error = null

        if (productos.isEmpty()) {
            Snackbar.make(binding.root, R.string.error_sin_productos, Snackbar.LENGTH_LONG).show()
            return
        }
        val producto = productoElegido
        val cantidad = binding.edtCantidad.texto().toIntOrNull()
        var ok = true
        if (producto == null) { binding.tilProducto.error = getString(R.string.error_elegir_producto); ok = false }
        if (cantidad == null || cantidad <= 0) { binding.tilCantidad.error = getString(R.string.error_cantidad); ok = false }
        if (modo == 2 && destinoElegido == null) { binding.tilDestino.error = getString(R.string.error_elegir_destino); ok = false }
        if (!ok) return

        binding.btnRegistrar.isEnabled = false
        lifecycleScope.launch {
            try {
                val actualizado = when (modo) {
                    2 -> Repositorio.registrarTraslado(producto!!.id, localActual, destinoElegido!!, cantidad!!, usuarioActual)
                    else -> Repositorio.registrarMovimiento(
                        producto!!.id, localActual,
                        if (modo == 0) ReglasStock.ENTRADA else ReglasStock.SALIDA,
                        cantidad!!, binding.edtTipo.texto(), binding.edtProcedencia.texto().ifEmpty { null }, usuarioActual
                    )
                }
                val stock = actualizado.stockEn(localActual.id)
                val mensaje = if (actualizado.stockBajoEn(localActual.id))
                    getString(R.string.aviso_stock_bajo, actualizado.nombre, stock)
                else
                    getString(R.string.movimiento_registrado, actualizado.nombre, stock)
                Snackbar.make(binding.root, mensaje, Snackbar.LENGTH_LONG).show()
                binding.edtCantidad.setText("")
                binding.edtProcedencia.setText("")
            } catch (e: Exception) {
                binding.tilCantidad.error = mensajeError(e)
            } finally {
                binding.btnRegistrar.isEnabled = true
            }
        }
    }
}
