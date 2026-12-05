package com.jade.inventario.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.jade.inventario.R
import com.jade.inventario.data.Producto
import com.jade.inventario.data.stockBajo
import com.jade.inventario.databinding.ItemProductoBinding

/**
 * Lista de productos con su stock. Los que tienen stock bajo se pintan en rojo
 * y muestran la etiqueta "Stock bajo" (Figura 4 del informe).
 */
class ProductoAdapter(
    private val alTocar: (Producto) -> Unit
) : ListAdapter<Producto, ProductoAdapter.ViewHolder>(Diff) {

    class ViewHolder(val binding: ItemProductoBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemProductoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val producto = getItem(position)
        val b = holder.binding
        val ctx = b.root.context

        b.txtNombre.text = producto.nombre
        b.txtDetalle.text = ctx.getString(
            R.string.detalle_producto, producto.codigo, producto.modelo, producto.tamano, producto.stockMinimo
        )
        b.txtStock.text = producto.stock.toString()

        if (producto.stockBajo) {
            b.tarjeta.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.rojo_fondo))
            b.tarjeta.strokeColor = ContextCompat.getColor(ctx, R.color.rojo_alerta)
            b.txtStock.setTextColor(ContextCompat.getColor(ctx, R.color.rojo_alerta))
            b.txtEtiquetaStockBajo.visibility = View.VISIBLE
        } else {
            b.tarjeta.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.blanco))
            b.tarjeta.strokeColor = 0xFFDDDDDD.toInt()
            b.txtStock.setTextColor(ContextCompat.getColor(ctx, R.color.jade))
            b.txtEtiquetaStockBajo.visibility = View.GONE
        }
        b.tarjeta.setOnClickListener { alTocar(producto) }
    }

    private object Diff : DiffUtil.ItemCallback<Producto>() {
        override fun areItemsTheSame(a: Producto, b: Producto) = a.id == b.id
        override fun areContentsTheSame(a: Producto, b: Producto) = a == b
    }
}
