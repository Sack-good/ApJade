package com.jade.inventario.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jade.inventario.R
import com.jade.inventario.data.Carrito
import com.jade.inventario.data.DatosEjemplo
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.databinding.ActivityMainBinding
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.Rol
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Pantalla de inicio: quién atiende, en qué local, lo vendido hoy y accesos a cada módulo.
 * Los números se actualizan solos cuando otro vendedor registra algo (Firestore en tiempo real).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var observadores: List<Job> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return

        val paddingCabecera = binding.cabecera.paddingTop
        val paddingScroll = binding.scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.cabecera.updatePadding(top = paddingCabecera + barras.top)
            binding.scroll.updatePadding(bottom = paddingScroll + barras.bottom)
            insets
        }

        configurarMenu()
        binding.txtLocal.setOnClickListener { elegirLocal() }

        binding.cardVenta.setOnClickListener {
            if (localActual.vende) startActivity(Intent(this, NuevaVentaActivity::class.java))
            else aviso(getString(R.string.error_venta_en_almacen))
        }
        binding.cardVentas.setOnClickListener { startActivity(Intent(this, VentasActivity::class.java)) }
        binding.cardProductos.setOnClickListener { startActivity(Intent(this, ProductosActivity::class.java)) }
        binding.cardMovimientos.setOnClickListener { startActivity(Intent(this, MovimientosActivity::class.java)) }
        binding.cardExistencias.setOnClickListener {
            startActivity(ExistenciasActivity.intent(this, soloStockBajo = false))
        }
        binding.cardAlertas.setOnClickListener {
            startActivity(ExistenciasActivity.intent(this, soloStockBajo = true))
        }
        mostrarLocal()
    }

    override fun onResume() {
        super.onResume()
        if (Sesion.activa) refrescarCabecera()
    }

    private fun refrescarCabecera() {
        binding.txtNumCarrito.text = Carrito.unidades.toString()
        binding.toolbar.title = Sesion.empresa?.nombreComercial?.ifBlank { null } ?: getString(R.string.app_name)
    }

    private fun configurarMenu() {
        binding.toolbar.inflateMenu(R.menu.menu_inicio)
        val esAdmin = usuarioActual.rol == Rol.ADMIN
        binding.toolbar.menu.findItem(R.id.accion_usuarios).isVisible = esAdmin
        binding.toolbar.menu.findItem(R.id.accion_empresa).isVisible = esAdmin
        binding.toolbar.menu.findItem(R.id.accion_ejemplo).isVisible = esAdmin
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.accion_historial -> startActivity(Intent(this, HistorialActivity::class.java))
                R.id.accion_cambios -> startActivity(Intent(this, CambiosActivity::class.java))
                R.id.accion_usuarios -> startActivity(Intent(this, UsuariosActivity::class.java))
                R.id.accion_empresa -> startActivity(EmpresaActivity.intent(this))
                R.id.accion_ejemplo -> cargarEjemplo()
                R.id.accion_salir -> salir()
            }
            true
        }
    }

    private fun mostrarLocal() {
        val u = usuarioActual
        val local = localActual
        binding.txtUsuario.text = getString(R.string.usuario_rol, u.nombre, u.rol.etiqueta)
        binding.txtLocal.text = if (u.rol.puedeAutorizar) getString(R.string.local_cambiable, local.nombre) else local.nombre
        binding.cardVenta.alpha = if (local.vende) 1f else 0.5f

        // Vuelve a observar los datos del local elegido.
        observadores.forEach { it.cancel() }
        val hoy = inicioDelDia()
        observadores = listOf(
            lifecycleScope.launch {
                Repositorio.observarProductos().collectSeguro { productos ->
                    binding.txtNumProductos.text = productos.size.toString()
                    binding.txtNumExistencias.text = productos.sumOf { it.stockEn(local.id) }.toString()
                    binding.txtContadorAlertas.text = productos.count { it.stockBajoEn(local.id) }.toString()
                }
            },
            lifecycleScope.launch {
                Repositorio.observarMovimientos(limite = 1000).collectSeguro { movs ->
                    binding.txtNumMovimientos.text = movs.count { it.localId == local.id && it.fecha >= hoy }.toString()
                }
            },
            lifecycleScope.launch {
                Repositorio.observarVentasDesde(hoy).collectSeguro { ventas ->
                    val delLocal = ventas.filter { it.localId == local.id }
                    binding.txtStatVentas.text = Montos.soles(delLocal.sumOf { it.total })
                    binding.txtStatComprobantes.text = delLocal.size.toString()
                    binding.txtNumVentas.text = delLocal.size.toString()
                }
            }
        )
        binding.txtNumMovimientosSub.text = getString(R.string.movimientos_hoy)
    }

    private suspend fun <T> kotlinx.coroutines.flow.Flow<T>.collectSeguro(accion: (T) -> Unit) {
        try {
            collect { accion(it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            aviso(mensajeError(e))
        }
    }

    /** Encargados y administrador pueden cambiar de local; el vendedor trabaja en su tienda. */
    private fun elegirLocal() {
        if (!usuarioActual.rol.puedeAutorizar) return
        val locales = Sesion.locales
        val nombres = locales.map { "${it.nombre} (${it.tipo.etiqueta})" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.elegir_local)
            .setSingleChoiceItems(nombres, locales.indexOfFirst { it.id == Sesion.localActualId }) { d, i ->
                if (locales[i].id != Sesion.localActualId) {
                    Sesion.cambiarLocal(this, locales[i].id)
                    Carrito.vaciar()
                    mostrarLocal()
                    refrescarCabecera()
                }
                d.dismiss()
            }
            .show()
    }

    private fun inicioDelDia() = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time

    private fun cargarEjemplo() {
        lifecycleScope.launch {
            try {
                if (Repositorio.contarProductos() > 0) {
                    aviso(getString(R.string.ejemplo_no_vacio))
                    return@launch
                }
                DatosEjemplo.cargar(usuarioActual)
                aviso(getString(R.string.ejemplo_cargado))
            } catch (e: Exception) {
                aviso(mensajeError(e))
            }
        }
    }

    private fun salir() {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirmar_salir)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.cerrar_sesion) { _, _ ->
                Carrito.vaciar()
                Sesion.cerrar()
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
            .show()
    }
}
