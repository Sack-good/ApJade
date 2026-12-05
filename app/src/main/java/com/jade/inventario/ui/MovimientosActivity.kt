package com.jade.inventario.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.jade.inventario.R
import com.jade.inventario.data.Movimiento
import com.jade.inventario.data.Producto
import com.jade.inventario.data.StockInsuficienteException
import com.jade.inventario.data.TipoMovimiento
import com.jade.inventario.data.stockBajo
import com.jade.inventario.databinding.ActivityMovimientosBinding
import kotlinx.coroutines.launch

/** Registro de entradas y salidas (Figura 3 del informe). */
class MovimientosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMovimientosBinding
    private var productos: List<Producto> = emptyList()
    private var productoElegido: Producto? = null
    private val esEntrada get() = binding.tabs.selectedTabPosition == 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMovimientosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurarToolbar(binding.toolbar)
        binding.toolbar.inflateMenu(R.menu.menu_movimientos)
        binding.toolbar.setOnMenuItemClickListener {
            startActivity(Intent(this, HistorialActivity::class.java)); true
        }

        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = actualizarModo()
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        binding.edtProducto.setOnItemClickListener { _, _, posicion, _ ->
            productoElegido = productos.getOrNull(posicion)
            binding.tilProducto.error = null
            mostrarStockDisponible()
        }
        binding.btnRegistrar.setOnClickListener { registrar() }

        observar(dao.observarProductos()) { lista ->
            productos = lista
            binding.edtProducto.opciones(lista.map { "${it.nombre} (${it.codigo})" })
            // Mantener actualizado el producto elegido (por ejemplo, su stock).
            productoElegido = productoElegido?.let { elegido -> lista.find { it.id == elegido.id } }
            mostrarStockDisponible()
        }
        actualizarModo()
    }

    /** Cambia textos y tipos según la pestaña ENTRADA / SALIDA. */
    private fun actualizarModo() {
        val tipos = resources.getStringArray(if (esEntrada) R.array.tipos_entrada else R.array.tipos_salida).toList()
        binding.edtTipo.opciones(tipos)
        binding.edtTipo.setText(tipos.first(), false)
        binding.tilProcedencia.hint = getString(if (esEntrada) R.string.procedencia_opcional else R.string.destino_opcional)
        binding.tilProcedencia.helperText = getString(if (esEntrada) R.string.ayuda_procedencia else R.string.ayuda_destino)
        binding.btnRegistrar.text = getString(if (esEntrada) R.string.registrar_entrada else R.string.registrar_salida)
        binding.btnRegistrar.setBackgroundResource(
            if (esEntrada) R.drawable.bg_grad_jade_pildora else R.drawable.bg_grad_naranja_pildora
        )
        binding.tilCantidad.error = null
    }

    private fun mostrarStockDisponible() {
        val p = productoElegido
        binding.txtStockDisponible.text =
            if (p == null) "" else "Stock actual: ${p.stock} · mínimo: ${p.stockMinimo}"
    }

    private fun registrar() {
        binding.tilProducto.error = null
        binding.tilCantidad.error = null

        if (productos.isEmpty()) {
            Snackbar.make(binding.root, R.string.error_sin_productos, Snackbar.LENGTH_LONG).show()
            return
        }
        val producto = productoElegido
        val cantidad = binding.edtCantidad.texto().toIntOrNull()
        var ok = true
        if (producto == null) { binding.tilProducto.error = getString(R.string.error_elegir_producto); ok = false }
        if (cantidad == null || cantidad <= 0) { binding.tilCantidad.error = getString(R.string.error_cantidad); ok = false }
        if (!ok) return

        val movimiento = Movimiento(
            productoId = producto!!.id,
            direccion = if (esEntrada) TipoMovimiento.ENTRADA else TipoMovimiento.SALIDA,
            cantidad = cantidad!!,
            tipo = binding.edtTipo.texto(),
            procedenciaDestino = binding.edtProcedencia.texto().ifEmpty { null }
        )

        lifecycleScope.launch {
            try {
                val actualizado = dao.registrarMovimiento(movimiento)
                val etiqueta = getString(if (esEntrada) R.string.entrada else R.string.salida)
                val mensaje = if (actualizado.stockBajo)
                    getString(R.string.aviso_stock_bajo, actualizado.nombre, actualizado.stock)
                else
                    getString(R.string.movimiento_registrado, etiqueta, actualizado.nombre, actualizado.stock)
                Snackbar.make(binding.root, mensaje, Snackbar.LENGTH_LONG).show()
                binding.edtCantidad.setText("")
                binding.edtProcedencia.setText("")
            } catch (e: StockInsuficienteException) {
                binding.tilCantidad.error = getString(R.string.error_stock_insuficiente, e.disponible)
            } catch (e: IllegalArgumentException) {
                Toast.makeText(this@MovimientosActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
}
