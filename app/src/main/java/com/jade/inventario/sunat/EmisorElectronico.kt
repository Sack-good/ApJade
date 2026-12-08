package com.jade.inventario.sunat

import com.jade.inventario.data.Venta
import com.jade.inventario.dominio.Empresa

/**
 * Punto de conexión con SUNAT.
 *
 * Para que un comprobante tenga validez tributaria debe enviarse a SUNAT a través de un
 * proveedor autorizado (OSE/PSE, por ejemplo Nubefact, Efact o Bizlinks), que pide el
 * certificado digital del RUC y normalmente cobra una mensualidad.
 *
 * En la DEMO se usa [EmisorDemo], que no envía nada: el comprobante queda con estado
 * "NO_ENVIADO" y el PDF lo indica. Cuando la empresa contrate el proveedor, basta con
 * escribir otra implementación (por ejemplo, una que llame a la API JSON del proveedor
 * con los datos de [Venta]) y usarla en lugar de EmisorDemo.
 */
interface EmisorElectronico {

    data class Resultado(val aceptado: Boolean, val estado: String, val mensaje: String)

    suspend fun enviar(empresa: Empresa, venta: Venta): Resultado

    companion object {
        const val ESTADO_NO_ENVIADO = "NO_ENVIADO"
        const val ESTADO_ACEPTADO = "ACEPTADO"
        const val ESTADO_RECHAZADO = "RECHAZADO"

        /** Implementación en uso. Cambiar aquí cuando se contrate el proveedor. */
        val actual: EmisorElectronico = EmisorDemo
    }
}

object EmisorDemo : EmisorElectronico {
    override suspend fun enviar(empresa: Empresa, venta: Venta) = EmisorElectronico.Resultado(
        aceptado = false,
        estado = EmisorElectronico.ESTADO_NO_ENVIADO,
        mensaje = "Versión demo: el comprobante no se envía a SUNAT"
    )
}
