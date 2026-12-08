package com.jade.inventario.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.jade.inventario.R
import com.jade.inventario.data.Repositorio
import com.jade.inventario.data.Venta
import com.jade.inventario.databinding.ActivityListaBinding
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.TipoDocumento
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Comprobantes emitidos (boletas y facturas), del más reciente al más antiguo. */
class VentasActivity : AppCompatActivity() {

    private lateinit var binding: ActivityListaBinding
    private val soloEsteLocal = MutableStateFlow(true)
    private val formato = SimpleDateFormat("dd/MM/yy HH:mm", Locale("es", "PE"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)
        binding.toolbar.title = getString(R.string.comprobantes)
        binding.toolbar.subtitle = localActual.nombre
        binding.txtVacio.text = getString(R.string.sin_ventas)
        binding.txtCabecera.visibility = View.VISIBLE
        binding.chipsFiltro.visibility = View.VISIBLE
        binding.chipsFiltro.setOnCheckedStateChangeListener { _, ids ->
            soloEsteLocal.value = ids.contains(R.id.chipEsteLocal)
        }
        if (localActual.vende) {
            binding.fab.visibility = View.VISIBLE
            binding.fab.text = getString(R.string.nueva_venta)
            binding.fab.setOnClickListener { startActivity(android.content.Intent(this, NuevaVentaActivity::class.java)) }
        }

        val adapter = RegistroAdapter<Venta>({ it.id }, { b, v ->
            b.imgIcono.setImageResource(R.drawable.ic_comprobante)
            b.imgIcono.setBackgroundResource(if (v.tipo.name == "FACTURA") R.drawable.bg_circulo_naranja else R.drawable.bg_circulo_azul)
            b.txtTitulo.text = v.numero
            val cliente = if (v.cliente.tipoDocumento == TipoDocumento.SIN_DOCUMENTO) getString(R.string.clientes_varios)
            else "${v.cliente.nombre} (${v.cliente.tipoDocumento.etiqueta} ${v.cliente.numeroDocumento})"
            val cambios = v.cambiados.values.sum()
            b.txtDetalle.text = buildString {
                append(cliente).append("\n").append(formato.format(v.fecha)).append(" · ").append(v.localNombre)
                append(" · ").append(v.vendedor)
                if (cambios > 0) append("\n").append(getString(R.string.con_cambios, cambios))
            }
            b.txtValor.text = Montos.soles(v.total)
            b.txtSubvalor.text = v.metodoPago.etiqueta
        }) { v -> startActivity(ComprobanteActivity.intent(this, v.id)) }
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        val inicioHoy = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
        val filtradas = combine(Repositorio.observarVentas(), soloEsteLocal) { ventas, solo ->
            if (solo) ventas.filter { it.localId == localActual.id } else ventas
        }
        observar(filtradas) { ventas ->
            adapter.submitList(ventas)
            binding.txtVacio.visibility = if (ventas.isEmpty()) View.VISIBLE else View.GONE
            val hoy = ventas.filter { it.fecha >= inicioHoy }
            binding.txtCabecera.text = getString(R.string.resumen_hoy, Montos.soles(hoy.sumOf { it.total }), hoy.size)
        }
    }
}
