package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.databinding.ActivityExistenciasBinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Consulta de existencias y alertas de stock bajo (Figura 4 del informe):
 * búsqueda por nombre o código y filtro Todos / Stock bajo.
 */
class ExistenciasActivity : AppCompatActivity() {

    private lateinit var binding: ActivityExistenciasBinding
    private val textoBusqueda = MutableStateFlow("")
    private val soloStockBajo = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityExistenciasBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.subtitle = localActual.nombre
        val localId = localActual.id

        // Al tocar un producto se ve cuánto hay en cada tienda y almacén.
        val adapter = ProductoAdapter(localId) { producto ->
            val detalle = Sesion.locales.joinToString("\n") { "${it.nombre}: ${producto.stockEn(it.id)} u." }
            MaterialAlertDialogBuilder(this)
                .setTitle(producto.nombre)
                .setMessage(detalle + "\n\n" + getString(R.string.total_unidades, producto.stockTotal))
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        if (intent.getBooleanExtra(EXTRA_SOLO_STOCK_BAJO, false)) {
            binding.toolbar.title = getString(R.string.alertas_stock_bajo)
            if (savedInstanceState == null) binding.chipStockBajo.isChecked = true
        }
        soloStockBajo.value = binding.chipStockBajo.isChecked

        binding.chipsFiltro.setOnCheckedStateChangeListener { _, ids ->
            soloStockBajo.value = ids.contains(R.id.chipStockBajo)
        }
        binding.edtBuscar.doAfterTextChanged { textoBusqueda.value = it?.toString()?.trim().orEmpty() }

        val resultados = combine(Repositorio.observarProductos(), textoBusqueda, soloStockBajo) { lista, texto, bajo ->
            lista.filter { p ->
                (texto.isEmpty() || p.nombre.contains(texto, ignoreCase = true) || p.codigo.contains(texto, ignoreCase = true)) &&
                    (!bajo || p.stockBajoEn(localId))
            }
        }

        observar(resultados) { productos ->
            adapter.submitList(productos)
            binding.txtVacio.visibility = if (productos.isEmpty()) View.VISIBLE else View.GONE
            binding.txtVacio.text = getString(
                when {
                    textoBusqueda.value.isNotEmpty() -> R.string.sin_resultados
                    soloStockBajo.value -> R.string.sin_stock_bajo
                    else -> R.string.sin_productos
                }
            )
        }
    }

    companion object {
        private const val EXTRA_SOLO_STOCK_BAJO = "solo_stock_bajo"

        fun intent(context: Context, soloStockBajo: Boolean) =
            Intent(context, ExistenciasActivity::class.java)
                .putExtra(EXTRA_SOLO_STOCK_BAJO, soloStockBajo)
    }
}
