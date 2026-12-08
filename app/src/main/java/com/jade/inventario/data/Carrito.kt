package com.jade.inventario.data

import com.jade.inventario.dominio.LineaVenta
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.ReglasVenta
import com.jade.inventario.dominio.ResumenVenta

/** Carrito de la venta en curso (se comparte entre la pantalla de venta y la de cobro). */
object Carrito {

    var lineas: List<LineaVenta> = emptyList()
        private set

    val unidades: Int get() = lineas.sumOf { it.cantidad }
    val resumen: ResumenVenta get() = ReglasVenta.calcular(lineas)

    /** Agrega unidades; si el producto ya está en el carrito, suma la cantidad. */
    fun agregar(p: Producto, cantidad: Int) {
        val existente = lineas.find { it.productoId == p.id }
        lineas = if (existente != null) {
            lineas.map { if (it.productoId == p.id) it.copy(cantidad = it.cantidad + cantidad) else it }
        } else {
            lineas + LineaVenta(p.id, p.codigo, p.nombre, p.origen, cantidad, p.precioUnidad, p.precioMayor)
        }
    }

    fun cambiarCantidad(productoId: String, cantidad: Int) {
        lineas = if (cantidad <= 0) lineas.filterNot { it.productoId == productoId }
        else lineas.map { if (it.productoId == productoId) it.copy(cantidad = cantidad) else it }
    }

    fun aplicarDescuento(productoId: String, descuentoUnitario: Long, autorizadoPor: String?) {
        lineas = lineas.map {
            if (it.productoId == productoId) {
                it.copy(descuentoUnitario = descuentoUnitario, autorizadoPor = autorizadoPor.takeIf { descuentoUnitario > 0 })
            } else it
        }
    }

    fun quitar(productoId: String) {
        lineas = lineas.filterNot { it.productoId == productoId }
    }

    fun vaciar() {
        lineas = emptyList()
    }
}
