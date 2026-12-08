package com.jade.inventario.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.jade.inventario.R
import com.jade.inventario.data.MovimientoRegistro
import com.jade.inventario.data.Repositorio
import com.jade.inventario.dominio.ReglasStock
import com.jade.inventario.databinding.ActivityHistorialBinding
import com.jade.inventario.databinding.ItemMovimientoBinding
import java.text.SimpleDateFormat
import java.util.Locale

/** Historial de todas las entradas y salidas, de la más reciente a la más antigua. */
class HistorialActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistorialBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistorialBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!asegurarSesion()) return
        configurarToolbar(binding.toolbar)

        val adapter = MovimientoAdapter()
        binding.lista.layoutManager = LinearLayoutManager(this)
        binding.lista.adapter = adapter

        observar(Repositorio.observarMovimientos()) { movimientos ->
            adapter.submitList(movimientos)
            binding.txtVacio.visibility = if (movimientos.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private class MovimientoAdapter :
        ListAdapter<MovimientoRegistro, MovimientoAdapter.VH>(Diff) {

        class VH(val b: ItemMovimientoBinding) : RecyclerView.ViewHolder(b.root)

        private val formatoFecha = SimpleDateFormat("dd/MM/yy HH:mm", Locale("es", "PE"))

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemMovimientoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val m = getItem(position)
            val ctx = holder.b.root.context
            val entrada = m.direccion == ReglasStock.ENTRADA
            holder.b.txtProducto.text = "${m.nombre} (${m.codigo})"
            holder.b.txtTipo.text = buildString {
                append(m.localNombre).append(" · ").append(m.tipo)
                m.detalle?.let { append(" · ").append(it) }
                if (m.usuario.isNotEmpty()) append("\n").append(m.usuario)
            }
            holder.b.txtFecha.text = formatoFecha.format(m.fecha)
            holder.b.txtCantidad.text = (if (entrada) "+" else "−") + m.cantidad
            holder.b.txtCantidad.setTextColor(
                ContextCompat.getColor(ctx, if (entrada) R.color.jade_inicio else R.color.naranja_inicio)
            )
            holder.b.imgIcono.setImageResource(if (entrada) R.drawable.ic_entrada else R.drawable.ic_salida)
            holder.b.imgIcono.setBackgroundResource(
                if (entrada) R.drawable.bg_circulo_jade else R.drawable.bg_circulo_naranja
            )
        }

        private object Diff : DiffUtil.ItemCallback<MovimientoRegistro>() {
            override fun areItemsTheSame(a: MovimientoRegistro, b: MovimientoRegistro) = a.id == b.id
            override fun areContentsTheSame(a: MovimientoRegistro, b: MovimientoRegistro) = a == b
        }
    }
}
