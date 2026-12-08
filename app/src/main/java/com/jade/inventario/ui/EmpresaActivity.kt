package com.jade.inventario.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Sesion
import com.jade.inventario.databinding.ActivityEmpresaBinding
import com.jade.inventario.dominio.Documentos
import com.jade.inventario.dominio.Empresa
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.ReglasVenta
import com.jade.inventario.dominio.Rol
import com.jade.inventario.dominio.TipoComprobante
import com.jade.inventario.dominio.TipoLocal
import com.jade.inventario.dominio.Usuario
import kotlinx.coroutines.launch

/**
 * Datos del RUC que salen en los comprobantes y nombres de las tiendas y almacenes.
 * En el primer arranque también crea los locales y deja como administrador a quien configura.
 */
class EmpresaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmpresaBinding
    private val inicial get() = intent.getBooleanExtra(EXTRA_INICIAL, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEmpresaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!inicial && !asegurarSesion()) return

        if (inicial) {
            binding.toolbar.title = getString(R.string.configuracion_inicial)
            binding.toolbar.navigationIcon = null
            binding.txtIntro.visibility = View.VISIBLE
            binding.edtTienda1.setText(R.string.tienda_1)
            binding.edtTienda2.setText(R.string.tienda_2)
            binding.edtAlmacen1.setText(R.string.almacen_1)
            binding.edtAlmacen2.setText(R.string.almacen_2)
        } else {
            configurarToolbar(binding.toolbar)
            binding.txtSeccionAdmin.visibility = View.GONE
            binding.tilNombreAdmin.visibility = View.GONE
            binding.tilRuc.isEnabled = false   // el RUC no cambia una vez emitidos comprobantes
            Sesion.empresa?.let { e ->
                binding.edtRuc.setText(e.ruc)
                binding.edtRazonSocial.setText(e.razonSocial)
                binding.edtNombreComercial.setText(e.nombreComercial)
                binding.edtDireccion.setText(e.direccion)
                binding.edtTelefono.setText(e.telefono)
            }
            fun nombre(id: String) = Sesion.local(id)?.nombre.orEmpty()
            fun direccion(id: String) = Sesion.local(id)?.direccion.orEmpty()
            binding.edtTienda1.setText(nombre(TIENDA_1)); binding.edtDirTienda1.setText(direccion(TIENDA_1))
            binding.edtTienda2.setText(nombre(TIENDA_2)); binding.edtDirTienda2.setText(direccion(TIENDA_2))
            binding.edtAlmacen1.setText(nombre(ALMACEN_1))
            binding.edtAlmacen2.setText(nombre(ALMACEN_2))
        }
        binding.btnGuardar.setOnClickListener { guardar() }
    }

    private fun obligatorio(til: TextInputLayout, edt: TextInputEditText): String? {
        val t = edt.texto()
        til.error = if (t.isEmpty()) getString(R.string.error_obligatorio) else null
        return t.ifEmpty { null }
    }

    private fun guardar() {
        val b = binding
        val ruc = b.edtRuc.texto()
        b.tilRuc.error = if (Documentos.esRucValido(ruc)) null else getString(R.string.error_ruc)
        val campos = listOf(
            obligatorio(b.tilRazonSocial, b.edtRazonSocial), obligatorio(b.tilDireccion, b.edtDireccion),
            obligatorio(b.tilTienda1, b.edtTienda1), obligatorio(b.tilTienda2, b.edtTienda2),
            obligatorio(b.tilAlmacen1, b.edtAlmacen1), obligatorio(b.tilAlmacen2, b.edtAlmacen2),
            if (inicial) obligatorio(b.tilNombreAdmin, b.edtNombreAdmin) else "ok"
        )
        if (b.tilRuc.error != null || campos.any { it == null }) return

        val empresa = Empresa(ruc, b.edtRazonSocial.texto().uppercase(), b.edtNombreComercial.texto(),
            b.edtDireccion.texto(), b.edtTelefono.texto())
        val locales = listOf(
            tienda(TIENDA_1, 1, b.edtTienda1.texto(), b.edtDirTienda1.texto().ifEmpty { empresa.direccion }),
            tienda(TIENDA_2, 2, b.edtTienda2.texto(), b.edtDirTienda2.texto()),
            Local(ALMACEN_1, b.edtAlmacen1.texto(), TipoLocal.ALMACEN, "", "", ""),
            Local(ALMACEN_2, b.edtAlmacen2.texto(), TipoLocal.ALMACEN, "", "", "")
        )

        b.btnGuardar.isEnabled = false
        lifecycleScope.launch {
            try {
                if (inicial) {
                    val cuenta = Repositorio.auth.currentUser ?: return@launch finish()
                    val admin = Usuario(cuenta.uid, b.edtNombreAdmin.texto(), cuenta.email.orEmpty(),
                        Rol.ADMIN, TIENDA_1, true)
                    Repositorio.configurarEmpresa(empresa, locales, admin)
                    Sesion.cargar(this@EmpresaActivity)
                    startActivity(Intent(this@EmpresaActivity, MainActivity::class.java))
                } else {
                    Repositorio.actualizarEmpresa(empresa, locales)
                    Sesion.recargarEmpresa()
                    aviso(getString(R.string.datos_guardados))
                }
                finish()
            } catch (e: Exception) {
                b.btnGuardar.isEnabled = true
                aviso(mensajeError(e))
            }
        }
    }

    private fun tienda(id: String, numero: Int, nombre: String, direccion: String) = Local(
        id, nombre, TipoLocal.TIENDA, direccion,
        ReglasVenta.serieParaTienda(TipoComprobante.BOLETA, numero),
        ReglasVenta.serieParaTienda(TipoComprobante.FACTURA, numero)
    )

    companion object {
        const val TIENDA_1 = "tienda1"
        const val TIENDA_2 = "tienda2"
        const val ALMACEN_1 = "almacen1"
        const val ALMACEN_2 = "almacen2"
        private const val EXTRA_INICIAL = "inicial"

        fun intent(context: Context, configuracionInicial: Boolean = false) =
            Intent(context, EmpresaActivity::class.java).putExtra(EXTRA_INICIAL, configuracionInicial)
    }
}
