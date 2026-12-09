package com.jade.inventario.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.jade.inventario.R
import com.jade.inventario.data.DatosEjemplo
import com.jade.inventario.data.TipoMovimiento
import com.jade.inventario.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Pantalla de inicio (Figura 1 del informe): cabecera con las entradas y salidas del día
 * y cuatro tarjetas de acceso, cada una con su número (la de alertas cuenta los productos por reponer).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        // La cabecera azul llega hasta arriba, detrás de la hora y la batería.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val paddingCabecera = binding.cabecera.paddingTop
        val paddingScroll = binding.scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.cabecera.updatePadding(top = paddingCabecera + barras.top)
            binding.scroll.updatePadding(bottom = paddingScroll + barras.bottom)
            insets
        }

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

        // Todos los números se actualizan solos cada vez que cambia la base de datos.
        observar(dao.observarCantidadProductos()) { binding.txtNumProductos.text = it.toString() }
        observar(dao.observarCantidadMovimientos()) { binding.txtNumMovimientos.text = it.toString() }
        observar(dao.observarTotalUnidades()) { binding.txtNumExistencias.text = it.toString() }
        observar(dao.contarStockBajo()) { cantidad ->
            binding.txtContadorAlertas.text = cantidad.toString()
            binding.cardAlertas.contentDescription = getString(R.string.alertas_stock_bajo) + ": " + cantidad
        }

        val hoy = inicioDelDia()
        observar(dao.observarUnidadesDesde(TipoMovimiento.ENTRADA, hoy)) {
            binding.txtStatEntradas.text = it.toString()
        }
        observar(dao.observarUnidadesDesde(TipoMovimiento.SALIDA, hoy)) {
            binding.txtStatSalidas.text = it.toString()
        }
    }

    private fun inicioDelDia(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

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
