package com.jade.inventario.dominio

import java.math.BigDecimal
import java.math.RoundingMode

/** Validación de DNI y RUC peruanos. */
object Documentos {

    fun esDniValido(dni: String): Boolean = dni.length == 8 && dni.all { it.isDigit() }

    /**
     * RUC: 11 dígitos, empieza en 10, 15, 17 o 20, y el último dígito es el verificador
     * (módulo 11 con los pesos 5,4,3,2,7,6,5,4,3,2).
     */
    fun esRucValido(ruc: String): Boolean {
        if (ruc.length != 11 || !ruc.all { it.isDigit() }) return false
        if (ruc.substring(0, 2) !in listOf("10", "15", "17", "20")) return false
        val pesos = intArrayOf(5, 4, 3, 2, 7, 6, 5, 4, 3, 2)
        val suma = (0 until 10).sumOf { (ruc[it] - '0') * pesos[it] }
        val verificador = when (val r = 11 - suma % 11) {
            10 -> 0
            11 -> 1
            else -> r
        }
        return verificador == ruc[10] - '0'
    }
}

/** Formato y lectura de montos en soles (guardados en céntimos). */
object Montos {

    /** 259050 -> "S/ 2,590.50" */
    fun soles(centimos: Long): String = "S/ " + numero(centimos)

    /** 259050 -> "2,590.50" */
    fun numero(centimos: Long): String {
        val signo = if (centimos < 0) "-" else ""
        val abs = kotlin.math.abs(centimos)
        val enteros = (abs / 100).toString().reversed().chunked(3).joinToString(",").reversed()
        return signo + enteros + "." + (abs % 100).toString().padStart(2, '0')
    }

    /** "25.9" -> 2590; "25,90" -> 2590; null si no es un monto válido. */
    fun leer(texto: String): Long? {
        val limpio = texto.trim().replace("S/", "").replace(" ", "").replace(',', '.')
        if (limpio.isEmpty()) return null
        return try {
            val valor = BigDecimal(limpio)
            if (valor.scale() > 2 || valor.signum() < 0) null
            else valor.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).toLong()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Monto en letras como va en los comprobantes: "CIENTO VEINTE CON 50/100 SOLES". */
    fun enLetras(centimos: Long): String {
        val enteros = centimos / 100
        val cent = (centimos % 100).toString().padStart(2, '0')
        return "${NumeroEnLetras.convertir(enteros)} CON $cent/100 SOLES"
    }
}

object NumeroEnLetras {

    private val unidades = arrayOf(
        "", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE",
        "DIEZ", "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE", "DIECIOCHO", "DIECINUEVE",
        "VEINTE", "VEINTIUNO", "VEINTIDÓS", "VEINTITRÉS", "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS",
        "VEINTISIETE", "VEINTIOCHO", "VEINTINUEVE"
    )
    private val decenas = arrayOf(
        "", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"
    )
    private val centenas = arrayOf(
        "", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS", "SEISCIENTOS",
        "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"
    )

    fun convertir(n: Long): String {
        require(n >= 0) { "Número negativo" }
        if (n == 0L) return "CERO"
        return convertirSinCero(n).trim()
    }

    private fun convertirSinCero(n: Long): String = when {
        n >= 1_000_000 -> {
            val millones = n / 1_000_000
            val resto = n % 1_000_000
            (if (millones == 1L) "UN MILLÓN" else "${apocopar(convertirSinCero(millones))} MILLONES") +
                (if (resto > 0) " " + convertirSinCero(resto) else "")
        }
        n >= 1000 -> {
            val miles = n / 1000
            val resto = n % 1000
            (if (miles == 1L) "MIL" else "${apocopar(convertirSinCero(miles))} MIL") +
                (if (resto > 0) " " + convertirSinCero(resto) else "")
        }
        else -> menorQueMil(n.toInt())
    }

    private fun menorQueMil(n: Int): String {
        if (n == 100) return "CIEN"
        val c = n / 100
        val resto = n % 100
        val partes = mutableListOf<String>()
        if (c > 0) partes += centenas[c]
        if (resto in 1..29) partes += unidades[resto]
        else if (resto >= 30) {
            val u = resto % 10
            partes += if (u == 0) decenas[resto / 10] else "${decenas[resto / 10]} Y ${unidades[u]}"
        }
        return partes.joinToString(" ")
    }

    /** "VEINTIUNO MIL" -> "VEINTIÚN MIL", "UNO" -> "UN" delante de MIL/MILLONES. */
    private fun apocopar(texto: String): String = when {
        texto.endsWith("VEINTIUNO") -> texto.removeSuffix("VEINTIUNO") + "VEINTIÚN"
        texto.endsWith("UNO") -> texto.removeSuffix("UNO") + "UN"
        else -> texto
    }
}
