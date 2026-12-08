package com.jade.inventario.dominio

/** Reglas del inventario (separadas de Firebase para probarlas con pruebas unitarias). */
object ReglasStock {

    const val ENTRADA = "ENTRADA"
    const val SALIDA = "SALIDA"

    /** Un producto tiene stock bajo cuando su cantidad llega al mínimo o queda por debajo. */
    fun esStockBajo(stock: Int, stockMinimo: Int): Boolean = stock <= stockMinimo

    /**
     * Calcula el stock que queda después de un movimiento.
     * @throws StockInsuficienteException si una salida pide más unidades de las que hay.
     */
    fun stockDespues(stockActual: Int, direccion: String, cantidad: Int, nombre: String = ""): Int {
        require(cantidad > 0) { "La cantidad debe ser mayor que cero" }
        return when (direccion) {
            ENTRADA -> stockActual + cantidad
            SALIDA -> {
                if (cantidad > stockActual) throw StockInsuficienteException(nombre, stockActual, cantidad)
                stockActual - cantidad
            }
            else -> throw IllegalArgumentException("Dirección desconocida: $direccion")
        }
    }
}

/** Error de una regla del negocio, con un mensaje listo para mostrar al usuario. */
open class ReglaNegocioException(mensaje: String) : Exception(mensaje)

class StockInsuficienteException(val producto: String, val disponible: Int, val solicitado: Int) :
    ReglaNegocioException(
        (if (producto.isNotEmpty()) "$producto: " else "") +
            "stock insuficiente, hay $disponible y se pidieron $solicitado"
    )
