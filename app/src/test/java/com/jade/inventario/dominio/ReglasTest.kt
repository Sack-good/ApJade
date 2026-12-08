package com.jade.inventario.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasStockTest {
    @Test fun stockBajoCuandoLlegaAlMinimo() {
        assertTrue(ReglasStock.esStockBajo(5, 5))
        assertTrue(ReglasStock.esStockBajo(2, 5))
        assertFalse(ReglasStock.esStockBajo(6, 5))
    }

    @Test fun entradaSuma() = assertEquals(15, ReglasStock.stockDespues(10, ReglasStock.ENTRADA, 5))

    @Test fun salidaResta() = assertEquals(7, ReglasStock.stockDespues(10, ReglasStock.SALIDA, 3))

    @Test(expected = StockInsuficienteException::class)
    fun salidaMayorAlStockSeRechaza() {
        ReglasStock.stockDespues(2, ReglasStock.SALIDA, 3)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cantidadCeroSeRechaza() {
        ReglasStock.stockDespues(2, ReglasStock.ENTRADA, 0)
    }
}

class ReglasVentaTest {
    private fun linea(cant: Int, unidad: Long, mayor: Long, origen: Origen = Origen.IMPORTADO, desc: Long = 0) =
        LineaVenta("id$unidad", "C", "Peluche", origen, cant, unidad, mayor, desc)

    @Test fun dosUnidadesVanAPrecioUnidad() {
        val r = ReglasVenta.calcular(listOf(linea(1, 3000, 2500), linea(1, 4000, 3500)))
        assertFalse(r.porMayor)
        assertEquals(7000, r.total)
        assertEquals(1, r.faltanParaMayor)
    }

    @Test fun tresUnidadesMezcladasPasanTodasAPrecioMayor() {
        val r = ReglasVenta.calcular(listOf(linea(2, 3000, 2500), linea(1, 4000, 3500)))
        assertTrue(r.porMayor)
        assertEquals(2 * 2500 + 3500L, r.total)
        assertEquals(0, r.faltanParaMayor)
    }

    @Test fun igvSeSeparaDelPrecioDeImportados() {
        val r = ReglasVenta.calcular(listOf(linea(1, 11800, 10000)))
        assertEquals(10000, r.opGravada)
        assertEquals(1800, r.igv)
        assertEquals(11800, r.total)
    }

    @Test fun nacionalesVanSinIgv() {
        val r = ReglasVenta.calcular(listOf(linea(1, 2000, 1500, Origen.NACIONAL), linea(1, 11800, 10000)))
        assertEquals(2000, r.opExonerada)
        assertEquals(10000, r.opGravada)
        assertEquals(1800, r.igv)
        assertEquals(13800, r.total)
        assertFalse(r.puedeFactura)
    }

    @Test fun descuentoFijoPorUnidad() {
        val r = ReglasVenta.calcular(listOf(linea(2, 3000, 2500, desc = 500)))
        assertEquals(1000, r.descuentos)
        assertEquals(5000, r.total)
    }

    @Test fun descuentoNoPuedeIgualarElPrecioMayor() {
        assertNotNull(ReglasVenta.validarDescuento(2500, linea(1, 3000, 2500)))
        assertNull(ReglasVenta.validarDescuento(500, linea(1, 3000, 2500)))
    }

    @Test fun facturaSoloConImportados() {
        assertTrue(ReglasVenta.puedeEmitirFactura(listOf(linea(1, 100, 90))))
        assertFalse(ReglasVenta.puedeEmitirFactura(listOf(linea(1, 100, 90, Origen.NACIONAL))))
        assertFalse(ReglasVenta.puedeEmitirFactura(emptyList()))
    }

    @Test fun facturaExigeRucYDireccion() {
        val sinRuc = Cliente(TipoDocumento.DNI, "12345678", "Ana", "Lima")
        assertNotNull(ReglasVenta.validarCliente(TipoComprobante.FACTURA, sinRuc, 1000))
        val ok = Cliente(TipoDocumento.RUC, "20100070970", "EMPRESA SAC", "Av. Lima 123")
        assertNull(ReglasVenta.validarCliente(TipoComprobante.FACTURA, ok, 1000))
    }

    @Test fun boletaDesde700ExigeDocumento() {
        assertNull(ReglasVenta.validarCliente(TipoComprobante.BOLETA, Cliente.VARIOS, 69999))
        assertNotNull(ReglasVenta.validarCliente(TipoComprobante.BOLETA, Cliente.VARIOS, 70000))
    }

    @Test fun numeracionSunat() {
        assertEquals("B001-00000123", ReglasVenta.numeroComprobante("B001", 123))
        assertEquals("F002", ReglasVenta.serieParaTienda(TipoComprobante.FACTURA, 2))
    }

    @Test fun vuelto() {
        assertEquals(1500L, ReglasVenta.vuelto(3500, 5000))
        assertNull(ReglasVenta.vuelto(3500, 3000))
    }

    @Test fun cambioCobraSoloDiferenciaPositiva() {
        assertEquals(1000L, ReglasCambio.diferencia(2500, 3500, 1))
        assertEquals(-500L, ReglasCambio.diferencia(3000, 2500, 1))
        assertNotNull(ReglasCambio.validar(3, 2, "Costura rota en el brazo"))
        assertNotNull(ReglasCambio.validar(1, 2, "corto"))
        assertNull(ReglasCambio.validar(1, 2, "Costura rota en el brazo"))
    }
}

class DocumentosTest {
    @Test fun ruc() {
        assertTrue(Documentos.esRucValido("20100070970"))
        assertTrue(Documentos.esRucValido("20131312955"))
        assertFalse(Documentos.esRucValido("20100070971"))
        assertFalse(Documentos.esRucValido("12345678"))
    }

    @Test fun dni() {
        assertTrue(Documentos.esDniValido("12345678"))
        assertFalse(Documentos.esDniValido("1234567a"))
    }

    @Test fun montos() {
        assertEquals("S/ 2,590.50", Montos.soles(259050))
        assertEquals("S/ 0.05", Montos.soles(5))
        assertEquals(2590L, Montos.leer("25.9"))
        assertEquals(2590L, Montos.leer("25,90"))
        assertNull(Montos.leer("2.999"))
        assertNull(Montos.leer("abc"))
    }

    @Test fun letras() {
        assertEquals("CIENTO VEINTE CON 50/100 SOLES", Montos.enLetras(12050))
        assertEquals("CIEN CON 00/100 SOLES", Montos.enLetras(10000))
        assertEquals("VEINTIÚN MIL QUINIENTOS TREINTA Y UNO CON 00/100 SOLES", Montos.enLetras(2153100))
        assertEquals("UN MILLÓN DOSCIENTOS MIL CON 00/100 SOLES", Montos.enLetras(120000000))
        assertEquals("CERO CON 90/100 SOLES", Montos.enLetras(90))
    }
}
