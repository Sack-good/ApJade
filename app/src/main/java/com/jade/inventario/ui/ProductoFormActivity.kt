package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jade.inventario.R
import com.jade.inventario.data.Producto
import com.jade.inventario.databinding.ActivityProductoFormBinding
import kotlinx.coroutines.launch

/** Registro de productos (Figura 2 del informe). También sirve para editar uno existente. */
class ProductoFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProductoFormBinding
    private var productoEditado: Producto? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProductoFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurarToolbar(binding.toolbar)

        binding.edtModelo.opciones(resources.getStringArray(R.array.modelos).toList())
        binding.edtTamano.opciones(resources.getStringArray(R.array.tamanos).toList())
        binding.btnGuardar.setOnClickListener { guardar() }

        val id = intent.getLongExtra(EXTRA_ID, 0L)
        if (id != 0L) cargarParaEditar(id)
    }

    private fun cargarParaEditar(id: Long) {
        lifecycleScope.launch {
            val p = dao.obtenerProducto(id) ?: return@launch finish()
            productoEditado = p
            binding.toolbar.title = getString(R.string.editar_producto)
            binding.toolbar.inflateMenu(R.menu.menu_producto_form)
            binding.toolbar.setOnMenuItemClickListener { confirmarEliminar(p); true }

            binding.edtNombre.setText(p.nombre)
            binding.edtCodigo.setText(p.codigo)
            binding.edtModelo.setText(p.modelo, false)
            binding.edtTamano.setText(p.tamano, false)
            binding.edtMinimo.setText(p.stockMinimo.toString())
            // El stock no se edita a mano: cambia con las entradas y salidas.
            binding.tilCantidad.hint = getString(R.string.stock_actual)
            binding.edtCantidad.setText(p.stock.toString())
            binding.tilCantidad.isEnabled = false
            binding.txtAyuda.text = getString(R.string.ayuda_stock_edicion)
        }
    }

    private fun guardar() {
        listOf(binding.tilNombre, binding.tilCodigo, binding.tilModelo, binding.tilTamano,
            binding.tilCantidad, binding.tilMinimo).forEach { it.error = null }

        val nombre = binding.edtNombre.texto()
        val codigo = binding.edtCodigo.texto().uppercase()
        val modelo = binding.edtModelo.texto()
        val tamano = binding.edtTamano.texto()
        val cantidad = binding.edtCantidad.texto().toIntOrNull()
        val minimo = binding.edtMinimo.texto().toIntOrNull()

        var ok = true
        if (nombre.isEmpty()) { binding.tilNombre.error = getString(R.string.error_obligatorio); ok = false }
        if (codigo.isEmpty()) { binding.tilCodigo.error = getString(R.string.error_obligatorio); ok = false }
        if (modelo.isEmpty()) { binding.tilModelo.error = getString(R.string.error_obligatorio); ok = false }
        if (tamano.isEmpty()) { binding.tilTamano.error = getString(R.string.error_obligatorio); ok = false }
        if (cantidad == null || cantidad < 0) { binding.tilCantidad.error = getString(R.string.error_numero); ok = false }
        if (minimo == null || minimo < 0) { binding.tilMinimo.error = getString(R.string.error_numero); ok = false }
        if (!ok) return

        lifecycleScope.launch {
            val editado = productoEditado
            if (dao.contarCodigo(codigo, excluirId = editado?.id ?: 0L) > 0) {
                binding.tilCodigo.error = getString(R.string.error_codigo_repetido)
                return@launch
            }
            if (editado == null) {
                dao.registrarProducto(
                    Producto(nombre = nombre, codigo = codigo, modelo = modelo, tamano = tamano,
                        stock = cantidad!!, stockMinimo = minimo!!)
                )
            } else {
                dao.actualizarProducto(
                    editado.copy(nombre = nombre, codigo = codigo, modelo = modelo, tamano = tamano,
                        stockMinimo = minimo!!)
                )
            }
            Toast.makeText(this@ProductoFormActivity, R.string.producto_guardado, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun confirmarEliminar(p: Producto) {
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.confirmar_eliminar, p.nombre))
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.eliminar) { _, _ ->
                lifecycleScope.launch {
                    dao.eliminarProducto(p)
                    Toast.makeText(this@ProductoFormActivity, R.string.producto_eliminado, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            .show()
    }

    companion object {
        private const val EXTRA_ID = "producto_id"

        fun intent(context: Context, productoId: Long? = null) =
            Intent(context, ProductoFormActivity::class.java).apply {
                if (productoId != null) putExtra(EXTRA_ID, productoId)
            }
    }
}
