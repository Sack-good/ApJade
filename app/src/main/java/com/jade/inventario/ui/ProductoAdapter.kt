package com.jade.inventario.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.jade.inventario.R
import com.jade.inventario.dominio.Montos
import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.Producto
import com.jade.inventario.databinding.ItemProductoBinding

/**
 * Lista de productos con su stock. Los que tienen stock bajo se resaltan en rosa/rojo
 * y muestran la etiqueta "Stock bajo" (Figura 4 del informe).
 */
class ProductoAdapter(
    private val localId: String,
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
            R.string.detalle_producto, producto.codigo,
            if (producto.origen == Origen.IMPORTADO) ctx.getString(R.string.importado) else ctx.getString(R.string.nacional),
            Montos.soles(producto.precioUnidad), Montos.soles(producto.precioMayor), producto.stockMinimo
        )
        b.txtStock.text = producto.stockEn(localId).toString()
        val otros = producto.stockTotal - producto.stockEn(localId)
        b.txtOtrosLocales.text = ctx.getString(R.string.en_otros_locales, otros)

        if (producto.stockBajoEn(localId)) {
            b.tarjeta.setBackgroundResource(R.drawable.bg_tarjeta_alerta)
            b.imgIcono.setBackgroundResource(R.drawable.bg_circulo_rosa)
            ImageViewCompat.setImageTintList(b.imgIcono, ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.blanco)))
            b.txtStock.setTextColor(ContextCompat.getColor(ctx, R.color.rosa_inicio))
            b.txtEtiquetaStockBajo.visibility = View.VISIBLE
        } else {
            b.tarjeta.setBackgroundResource(R.drawable.bg_tarjeta)
            b.imgIcono.setBackgroundResource(R.drawable.bg_circulo_blanco)
            ImageViewCompat.setImageTintList(b.imgIcono, ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.naranja)))
            b.txtStock.setTextColor(ContextCompat.getColor(ctx, R.color.naranja_inicio))
            b.txtEtiquetaStockBajo.visibility = View.GONE
        }
        b.tarjeta.setOnClickListener { alTocar(producto) }
    }

    private object Diff : DiffUtil.ItemCallback<Producto>() {
        override fun areItemsTheSame(a: Producto, b: Producto) = a.id == b.id
        override fun areContentsTheSame(a: Producto, b: Producto) = a == b
    }
}
