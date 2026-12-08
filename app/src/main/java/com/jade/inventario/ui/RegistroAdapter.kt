package com.jade.inventario.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.jade.inventario.databinding.ItemRegistroBinding

/** Adaptador genérico para las listas de comprobantes, cambios y usuarios. */
class RegistroAdapter<T : Any>(
    private val clave: (T) -> String,
    private val enlazar: (ItemRegistroBinding, T) -> Unit,
    private val alTocar: (T) -> Unit
) : ListAdapter<T, RegistroAdapter.VH>(Diferencia(clave)) {

    class VH(val b: ItemRegistroBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemRegistroBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        enlazar(holder.b, item)
        holder.b.tarjeta.setOnClickListener { alTocar(item) }
    }

    private class Diferencia<T : Any>(val clave: (T) -> String) : DiffUtil.ItemCallback<T>() {
        override fun areItemsTheSame(a: T, b: T) = clave(a) == clave(b)
        @Suppress("DiffUtilEquals")
        override fun areContentsTheSame(a: T, b: T) = a == b
    }
}
