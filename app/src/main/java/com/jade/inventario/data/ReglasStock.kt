package com.jade.inventario.data

/**
 * Reglas del inventario, separadas de Room y de Android para poder probarlas
 * con pruebas unitarias simples (ver app/src/test).
 */
object ReglasStock {

    /** Un producto tiene stock bajo cuando su cantidad llega al mínimo o queda por debajo. */
    fun esStockBajo(stock: Int, stockMinimo: Int): Boolean = stock <= stockMinimo

    /**
     * Calcula el stock que queda después de un movimiento.
     * @throws StockInsuficienteException si una salida pide más unidades de las que hay.
     */
    fun stockDespues(stockActual: Int, direccion: String, cantidad: Int): Int {
        require(cantidad > 0) { "La cantidad debe ser mayor que cero" }
        return when (direccion) {
            TipoMovimiento.ENTRADA -> stockActual + cantidad
            TipoMovimiento.SALIDA -> {
                if (cantidad > stockActual) throw StockInsuficienteException(stockActual, cantidad)
                stockActual - cantidad
            }
            else -> throw IllegalArgumentException("Dirección desconocida: $direccion")
        }
    }
}

class StockInsuficienteException(val disponible: Int, val solicitado: Int) :
    Exception("Stock insuficiente: hay $disponible y se pidieron $solicitado")
