package com.jade.inventario.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un peluche del inventario. [stock] es la cantidad disponible en la tienda y
 * [stockMinimo] es el límite desde el cual se muestra la alerta de stock bajo.
 */
@Entity(tableName = "productos", indices = [Index(value = ["codigo"], unique = true)])
data class Producto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val codigo: String,
    val modelo: String,
    val tamano: String,
    val stock: Int,
    val stockMinimo: Int
)

/** true cuando el producto debe reponerse (se muestra en rojo con la etiqueta "Stock bajo"). */
val Producto.stockBajo: Boolean get() = ReglasStock.esStockBajo(stock, stockMinimo)
