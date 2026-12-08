package com.jade.inventario.dominio

import java.math.BigDecimal
import java.math.RoundingMode

/** Una línea del carrito ya con su precio aplicado (unidad o por mayor) y su descuento. */
data class ItemCalculado(
    val linea: LineaVenta,
    /** Precio por unidad que se cobra: unidad o por mayor según el total de la venta. */
    val precioAplicado: Long,
    /** Descuento por unidad realmente aplicado (nunca mayor que el precio). */
    val descuentoUnitario: Long,
    /** Precio aplicado x cantidad, antes del descuento. */
    val bruto: Long,
    val descuento: Long,
    /** Lo que paga el cliente por esta línea. */
    val importe: Long
)

data class ResumenVenta(
    val items: List<ItemCalculado>,
    val unidades: Int,
    val porMayor: Boolean,
    /** Valor de venta de los importados, sin IGV. */
    val opGravada: Long,
    val igv: Long,
    /** Peluches nacionales, que no llevan IGV. */
    val opExonerada: Long,
    val descuentos: Long,
    val total: Long
) {
    /** Cuántas unidades faltan para que todo pase a precio por mayor (0 si ya aplica). */
    val faltanParaMayor: Int get() = (ReglasVenta.MINIMO_POR_MAYOR - unidades).coerceAtLeast(0)
    val puedeFactura: Boolean get() = ReglasVenta.puedeEmitirFactura(items.map { it.linea })
}

/**
 * Reglas de venta de Importaciones Jade:
 * - Cada peluche tiene precio por unidad y precio por mayor.
 * - Si la venta suma 3 unidades o más (modelos mezclados), TODOS los productos pasan a su precio por mayor.
 * - El descuento es un monto fijo por unidad de cada producto y lo autoriza un encargado.
 * - Importados: el precio ya incluye IGV (18 %). Nacionales: sin IGV y solo con boleta.
 */
object ReglasVenta {

    const val MINIMO_POR_MAYOR = 3
    const val TASA_IGV = 18

    /** Desde este total SUNAT exige identificar al cliente en una boleta (S/ 700). */
    const val TOPE_BOLETA_SIN_DOCUMENTO = 700_00L

    fun esPorMayor(unidades: Int): Boolean = unidades >= MINIMO_POR_MAYOR

    fun calcular(lineas: List<LineaVenta>): ResumenVenta {
        val unidades = lineas.sumOf { it.cantidad }
        val porMayor = esPorMayor(unidades)
        val items = lineas.map { l ->
            val precio = if (porMayor) l.precioMayor else l.precioUnidad
            val descUnit = l.descuentoUnitario.coerceIn(0, precio)
            val bruto = precio * l.cantidad
            val descuento = descUnit * l.cantidad
            ItemCalculado(l, precio, descUnit, bruto, descuento, bruto - descuento)
        }
        val totalImportados = items.filter { it.linea.origen == Origen.IMPORTADO }.sumOf { it.importe }
        val totalNacionales = items.filter { it.linea.origen == Origen.NACIONAL }.sumOf { it.importe }
        val opGravada = valorSinIgv(totalImportados)
        return ResumenVenta(
            items = items,
            unidades = unidades,
            porMayor = porMayor,
            opGravada = opGravada,
            igv = totalImportados - opGravada,
            opExonerada = totalNacionales,
            descuentos = items.sumOf { it.descuento },
            total = totalImportados + totalNacionales
        )
    }

    /** Separa el IGV de un precio que ya lo incluye: valor = precio / 1.18, redondeado al céntimo. */
    fun valorSinIgv(precioConIgv: Long): Long =
        BigDecimal.valueOf(precioConIgv * 100)
            .divide(BigDecimal.valueOf(100L + TASA_IGV), 0, RoundingMode.HALF_UP)
            .toLong()

    /** La factura solo se puede emitir si todos los productos son importados. */
    fun puedeEmitirFactura(lineas: List<LineaVenta>): Boolean =
        lineas.isNotEmpty() && lineas.all { it.origen == Origen.IMPORTADO }

    /** Valida el descuento por unidad que se quiere dar; devuelve el error o null si está bien. */
    fun validarDescuento(descuentoUnitario: Long, linea: LineaVenta): String? = when {
        descuentoUnitario < 0 -> "El descuento no puede ser negativo"
        descuentoUnitario >= minOf(linea.precioUnidad, linea.precioMayor) ->
            "El descuento debe ser menor que el precio por mayor (${Montos.soles(linea.precioMayor)})"
        else -> null
    }

    /** Devuelve el mensaje de error del cliente o null si los datos son válidos para el comprobante. */
    fun validarCliente(tipo: TipoComprobante, cliente: Cliente, total: Long): String? {
        val doc = cliente.numeroDocumento.trim()
        return when {
            tipo == TipoComprobante.FACTURA && cliente.tipoDocumento != TipoDocumento.RUC ->
                "La factura necesita el RUC del cliente"
            tipo == TipoComprobante.FACTURA && cliente.direccion.isBlank() ->
                "La factura necesita la dirección fiscal del cliente"
            cliente.tipoDocumento == TipoDocumento.DNI && !Documentos.esDniValido(doc) ->
                "El DNI debe tener 8 dígitos"
            cliente.tipoDocumento == TipoDocumento.RUC && !Documentos.esRucValido(doc) ->
                "El RUC no es válido (11 dígitos)"
            cliente.tipoDocumento != TipoDocumento.SIN_DOCUMENTO && cliente.nombre.isBlank() ->
                if (cliente.tipoDocumento == TipoDocumento.RUC) "Escribe la razón social" else "Escribe el nombre del cliente"
            cliente.tipoDocumento == TipoDocumento.SIN_DOCUMENTO && total >= TOPE_BOLETA_SIN_DOCUMENTO ->
                "Desde S/ 700 la boleta debe llevar DNI o RUC del cliente"
            else -> null
        }
    }

    /** Vuelto del pago en efectivo; null si el monto recibido no alcanza. */
    fun vuelto(total: Long, recibido: Long): Long? = if (recibido >= total) recibido - total else null

    /** Número del comprobante con el formato de SUNAT: serie de 4 caracteres y correlativo de 8 dígitos. */
    fun numeroComprobante(serie: String, correlativo: Long): String =
        serie + "-" + correlativo.toString().padStart(8, '0')

    /** Serie de una tienda: B001/F001 para la tienda 1, B002/F002 para la tienda 2... */
    fun serieParaTienda(tipo: TipoComprobante, numeroTienda: Int): String =
        tipo.inicialSerie + numeroTienda.toString().padStart(3, '0')
}

/**
 * Cambio de producto: no se devuelve dinero ni se anulan ventas. El cliente entrega un
 * producto que compró y se lleva otro. Si el nuevo cuesta más, paga la diferencia; si cuesta
 * menos, la diferencia no se devuelve.
 */
object ReglasCambio {

    /** Lo que pagó el cliente por cada unidad del producto que devuelve. */
    fun pagadoPorUnidad(importeLinea: Long, cantidadLinea: Int): Long =
        if (cantidadLinea <= 0) 0 else importeLinea / cantidadLinea

    /** Positivo: el cliente paga esa diferencia. Negativo o cero: no se cobra (ni se devuelve). */
    fun diferencia(pagadoPorUnidad: Long, precioNuevo: Long, cantidad: Int): Long =
        (precioNuevo - pagadoPorUnidad) * cantidad

    fun validar(cantidad: Int, disponibleParaCambio: Int, sustento: String): String? = when {
        cantidad <= 0 -> "Ingresa una cantidad mayor que 0"
        cantidad > disponibleParaCambio -> "Solo se pueden cambiar $disponibleParaCambio unidades de este producto"
        sustento.trim().length < 10 -> "Describe el sustento del cambio (mínimo 10 caracteres)"
        else -> null
    }
}
