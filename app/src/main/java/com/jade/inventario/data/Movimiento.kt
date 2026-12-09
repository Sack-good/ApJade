package com.jade.inventario.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Entrada o salida de unidades de un producto. */
@Entity(
    tableName = "movimientos",
    foreignKeys = [ForeignKey(
        entity = Producto::class,
        parentColumns = ["id"],
        childColumns = ["productoId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("productoId")]
)
data class Movimiento(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productoId: Long,
    /** [TipoMovimiento.ENTRADA] o [TipoMovimiento.SALIDA]. */
    val direccion: String,
    val cantidad: Int,
    /** Ej.: "Compra de importación", "Venta al por mayor", "Otro". */
    val tipo: String,
    /** Procedencia (entradas) o destino (salidas), opcional: proveedor, cliente o ciudad. */
    val procedenciaDestino: String?,
    @ColumnInfo(name = "fecha") val fechaMillis: Long = System.currentTimeMillis()
)

object TipoMovimiento {
    const val ENTRADA = "ENTRADA"
    const val SALIDA = "SALIDA"
}

/** Movimiento con los datos del producto, para el historial. */
data class MovimientoConProducto(
    val id: Long,
    val direccion: String,
    val cantidad: Int,
    val tipo: String,
    val procedenciaDestino: String?,
    val fechaMillis: Long,
    val nombreProducto: String,
    val codigoProducto: String
)
