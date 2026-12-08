package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.databinding.ActivityProductoFormBinding
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.Producto
import kotlinx.coroutines.launch

/**
 * Registro y edición de productos con sus dos precios (unidad y por mayor) y su origen
 * (importado con IGV o nacional sin IGV). Solo encargados y administrador pueden guardar.
 */
class ProductoFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProductoFormBinding
    private var productoEditado: Producto? = null
    private val origenes = Origen.entries

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProductoFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)

        binding.edtModelo.opciones(resources.getStringArray(R.array.modelos).toList())
        binding.edtTamano.opciones(resources.getStringArray(R.array.tamanos).toList())
        binding.edtOrigen.opciones(origenes.map { it.etiqueta })
        binding.edtOrigen.setText(Origen.IMPORTADO.etiqueta, false)
        binding.tilCantidad.helperText = getString(R.string.ayuda_cantidad_inicial, localActual.nombre)
        binding.btnGuardar.setOnClickListener { guardar() }

        val puedeEditar = usuarioActual.rol.puedeAutorizar
        if (!puedeEditar) {
            binding.btnGuardar.isEnabled = false
            binding.btnGuardar.text = getString(R.string.solo_encargados_editan)
        }

        intent.getStringExtra(EXTRA_ID)?.let { cargarParaEditar(it, puedeEditar) }
    }

    private fun cargarParaEditar(id: String, puedeEditar: Boolean) {
        lifecycleScope.launch {
            val p = try { Repositorio.obtenerProducto(id) } catch (e: Exception) { null }
                ?: return@launch finish()
            productoEditado = p
            binding.toolbar.title = getString(R.string.editar_producto)
            if (puedeEditar) {
                binding.toolbar.inflateMenu(R.menu.menu_producto_form)
                binding.toolbar.setOnMenuItemClickListener { confirmarEliminar(p); true }
            }

            binding.edtNombre.setText(p.nombre)
            binding.edtCodigo.setText(p.codigo)
            binding.edtModelo.setText(p.modelo, false)
            binding.edtTamano.setText(p.tamano, false)
            binding.edtOrigen.setText(p.origen.etiqueta, false)
            binding.edtPrecioUnidad.setText(Montos.numero(p.precioUnidad).replace(",", ""))
            binding.edtPrecioMayor.setText(Montos.numero(p.precioMayor).replace(",", ""))
            binding.edtMinimo.setText(p.stockMinimo.toString())
            // El stock no se edita a mano: cambia con entradas, salidas, traslados y ventas.
            binding.tilCantidad.hint = getString(R.string.stock_actual)
            binding.tilCantidad.helperText = localActual.nombre
            binding.edtCantidad.setText(p.stockEn(localActual.id).toString())
            binding.tilCantidad.isEnabled = false
            binding.txtAyuda.text = getString(R.string.ayuda_stock_edicion)
        }
    }

    private fun guardar() {
        listOf(binding.tilNombre, binding.tilCodigo, binding.tilModelo, binding.tilTamano, binding.tilCantidad,
            binding.tilMinimo, binding.tilPrecioUnidad, binding.tilPrecioMayor).forEach { it.error = null }

        val nombre = binding.edtNombre.texto()
        val codigo = binding.edtCodigo.texto().uppercase()
        val modelo = binding.edtModelo.texto()
        val tamano = binding.edtTamano.texto()
        val origen = origenes.find { it.etiqueta == binding.edtOrigen.texto() } ?: Origen.IMPORTADO
        val unidad = Montos.leer(binding.edtPrecioUnidad.texto())
        val mayor = Montos.leer(binding.edtPrecioMayor.texto())
        val cantidad = binding.edtCantidad.texto().toIntOrNull()
        val minimo = binding.edtMinimo.texto().toIntOrNull()

        var ok = true
        if (nombre.isEmpty()) { binding.tilNombre.error = getString(R.string.error_obligatorio); ok = false }
        if (codigo.isEmpty()) { binding.tilCodigo.error = getString(R.string.error_obligatorio); ok = false }
        if (modelo.isEmpty()) { binding.tilModelo.error = getString(R.string.error_obligatorio); ok = false }
        if (tamano.isEmpty()) { binding.tilTamano.error = getString(R.string.error_obligatorio); ok = false }
        if (unidad == null || unidad <= 0) { binding.tilPrecioUnidad.error = getString(R.string.error_precio); ok = false }
        if (mayor == null || mayor <= 0) { binding.tilPrecioMayor.error = getString(R.string.error_precio); ok = false }
        if (unidad != null && mayor != null && mayor > unidad) {
            binding.tilPrecioMayor.error = getString(R.string.error_precio_mayor); ok = false
        }
        if (cantidad == null || cantidad < 0) { binding.tilCantidad.error = getString(R.string.error_numero); ok = false }
        if (minimo == null || minimo < 0) { binding.tilMinimo.error = getString(R.string.error_numero); ok = false }
        if (!ok) return

        binding.btnGuardar.isEnabled = false
        lifecycleScope.launch {
            try {
                val editado = productoEditado
                if (Repositorio.existeCodigo(codigo, excluirId = editado?.id)) {
                    binding.tilCodigo.error = getString(R.string.error_codigo_repetido)
                    binding.btnGuardar.isEnabled = true
                    return@launch
                }
                if (editado == null) {
                    val nuevo = Producto(nombre = nombre, codigo = codigo, modelo = modelo, tamano = tamano,
                        origen = origen, precioUnidad = unidad!!, precioMayor = mayor!!, stockMinimo = minimo!!)
                    Repositorio.crearProducto(nuevo, cantidad!!, localActual, usuarioActual)
                } else {
                    Repositorio.actualizarProducto(editado.copy(nombre = nombre, codigo = codigo, modelo = modelo,
                        tamano = tamano, origen = origen, precioUnidad = unidad!!, precioMayor = mayor!!,
                        stockMinimo = minimo!!))
                }
                aviso(getString(R.string.producto_guardado))
                finish()
            } catch (e: Exception) {
                binding.btnGuardar.isEnabled = true
                aviso(mensajeError(e))
            }
        }
    }

    private fun confirmarEliminar(p: Producto) {
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.confirmar_eliminar, p.nombre))
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.eliminar) { _, _ ->
                lifecycleScope.launch {
                    try {
                        Repositorio.eliminarProducto(p.id)
                        aviso(getString(R.string.producto_eliminado))
                        finish()
                    } catch (e: Exception) {
                        aviso(mensajeError(e))
                    }
                }
            }
            .show()
    }

    companion object {
        private const val EXTRA_ID = "producto_id"

        fun intent(context: Context, productoId: String? = null) =
            Intent(context, ProductoFormActivity::class.java).apply {
                if (productoId != null) putExtra(EXTRA_ID, productoId)
            }
    }
}
