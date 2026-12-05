package com.jade.inventario.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.jade.inventario.R
import com.jade.inventario.data.DatosEjemplo
import com.jade.inventario.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

/** Pantalla de inicio (Figura 1 del informe): cuatro accesos y contador de alertas. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.inflateMenu(R.menu.menu_inicio)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.accion_historial -> startActivity(Intent(this, HistorialActivity::class.java))
                R.id.accion_ejemplo -> cargarEjemplo()
            }
            true
        }

        binding.cardProductos.setOnClickListener {
            startActivity(Intent(this, ProductosActivity::class.java))
        }
        binding.cardMovimientos.setOnClickListener {
            startActivity(Intent(this, MovimientosActivity::class.java))
        }
        binding.cardExistencias.setOnClickListener {
            startActivity(ExistenciasActivity.intent(this, soloStockBajo = false))
        }
        binding.cardAlertas.setOnClickListener {
            startActivity(ExistenciasActivity.intent(this, soloStockBajo = true))
        }

        // El número rojo se actualiza solo cada vez que cambia el stock.
        observar(dao.contarStockBajo()) { cantidad ->
            binding.txtContadorAlertas.text = cantidad.toString()
            binding.txtContadorAlertas.visibility = if (cantidad > 0) android.view.View.VISIBLE else android.view.View.GONE
            binding.cardAlertas.contentDescription =
                getString(R.string.alertas_stock_bajo) + ": " + cantidad
        }
        observar(dao.observarProductos()) { productos ->
            val unidades = productos.sumOf { it.stock }
            binding.txtResumen.text = "${productos.size} productos registrados · $unidades unidades en total"
        }
    }

    private fun cargarEjemplo() {
        lifecycleScope.launch {
            if (dao.contarProductos() > 0) {
                Toast.makeText(this@MainActivity, R.string.ejemplo_no_vacio, Toast.LENGTH_LONG).show()
                return@launch
            }
            DatosEjemplo.productos.forEach { dao.registrarProducto(it) }
            Toast.makeText(this@MainActivity, R.string.ejemplo_cargado, Toast.LENGTH_SHORT).show()
        }
    }
}
