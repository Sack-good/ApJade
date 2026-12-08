package com.jade.inventario.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.R
import com.jade.inventario.data.CambioRegistro
import com.jade.inventario.data.Repositorio
import com.jade.inventario.databinding.ActivityListaBinding
import com.jade.inventario.dominio.Montos
import java.text.SimpleDateFormat
import java.util.Locale

/** Historial de cambios de producto con su sustento (no hay anulaciones ni devoluciones de dinero). */
class CambiosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityListaBinding
    private val formato = SimpleDateFormat("dd/MM/yy HH:mm", Locale("es", "PE"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.title = getString(R.string.cambios_producto)
        binding.txtVacio.text = getString(R.string.sin_cambios)
        binding.txtCabecera.visibility = View.VISIBLE
        binding.txtCabecera.text = getString(R.string.como_registrar_cambio)

        val adapter = RegistroAdapter<CambioRegistro>({ it.id }, { b, c ->
            b.imgIcono.setImageResource(R.drawable.ic_cambio)
            b.imgIcono.setBackgroundResource(R.drawable.bg_circulo_rosa)
            b.txtTitulo.text = "${c.cantidad} × ${c.devueltoNombre} → ${c.entregadoNombre}"
            b.txtDetalle.text = "${c.comprobante} · ${c.localNombre} · ${c.usuario}\n" +
                getString(R.string.sustento_x, c.sustento)
            b.txtValor.text = if (c.diferencia > 0) "+" + Montos.soles(c.diferencia) else ""
            b.txtSubvalor.text = formato.format(c.fecha)
        }) { c -> startActivity(ComprobanteActivity.intent(this, c.ventaId)) }
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        observar(Repositorio.observarCambios()) { lista ->
            adapter.submitList(lista)
            binding.txtVacio.visibility = if (lista.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
