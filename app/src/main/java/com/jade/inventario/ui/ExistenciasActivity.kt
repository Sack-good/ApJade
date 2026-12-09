package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.R
import com.jade.inventario.databinding.ActivityExistenciasBinding
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Consulta de existencias y alertas de stock bajo (Figura 4 del informe):
 * búsqueda por nombre o código y filtro Todos / Stock bajo.
 */
class ExistenciasActivity : AppCompatActivity() {

    private lateinit var binding: ActivityExistenciasBinding
    private val textoBusqueda = MutableStateFlow("")
    private val soloStockBajo = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityExistenciasBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurarToolbar(binding.toolbar)

        val adapter = ProductoAdapter { producto ->
            startActivity(ProductoFormActivity.intent(this, producto.id))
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

        val resultados = combine(textoBusqueda, soloStockBajo) { t, s -> t to s }
            .flatMapLatest { (texto, bajo) -> dao.buscarProductos(texto, bajo) }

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
