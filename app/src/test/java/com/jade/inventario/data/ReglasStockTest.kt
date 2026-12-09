package com.jade.inventario.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasStockTest {

    @Test
    fun entradaSumaAlStock() {
        assertEquals(30, ReglasStock.stockDespues(20, TipoMovimiento.ENTRADA, 10))
    }

    @Test
    fun salidaRestaDelStock() {
        assertEquals(15, ReglasStock.stockDespues(20, TipoMovimiento.SALIDA, 5))
    }

    @Test
    fun salidaDeTodoElStockDejaCero() {
        assertEquals(0, ReglasStock.stockDespues(7, TipoMovimiento.SALIDA, 7))
    }

    @Test(expected = StockInsuficienteException::class)
    fun salidaMayorAlStockSeRechaza() {
        ReglasStock.stockDespues(3, TipoMovimiento.SALIDA, 4)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cantidadCeroSeRechaza() {
        ReglasStock.stockDespues(3, TipoMovimiento.ENTRADA, 0)
    }

    @Test
    fun alertaDeStockBajo() {
        assertTrue(ReglasStock.esStockBajo(stock = 3, stockMinimo = 5))
        assertTrue(ReglasStock.esStockBajo(stock = 5, stockMinimo = 5))
        assertFalse(ReglasStock.esStockBajo(stock = 6, stockMinimo = 5))
    }
}
