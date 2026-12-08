package com.jade.inventario.dominio

/*
 * Modelos del negocio. No dependen de Android ni de Firebase para poder probar
 * las reglas con pruebas unitarias simples (ver app/src/test).
 *
 * Todos los montos se guardan en CÉNTIMOS (Long) para no perder centavos con decimales:
 * S/ 25.90 se guarda como 2590.
 */

enum class Rol(val etiqueta: String) {
    ADMIN("Administrador"),
    ENCARGADO("Encargado"),
    VENDEDOR("Vendedor");

    /** Encargados y administradores pueden autorizar descuentos y gestionar productos. */
    val puedeAutorizar: Boolean get() = this != VENDEDOR
}

enum class TipoLocal(val etiqueta: String) {
    TIENDA("Tienda"),
    ALMACEN("Almacén")
}

/**
 * Origen del peluche. Los importados tienen precio con IGV incluido y pueden ir en
 * boleta o factura; los nacionales (fabricación propia) no llevan IGV y solo van en boleta.
 */
enum class Origen(val etiqueta: String) {
    IMPORTADO("Importado (precio con IGV)"),
    NACIONAL("Nacional (sin IGV, solo boleta)")
}

enum class TipoComprobante(val etiqueta: String, val codigoSunat: String, val inicialSerie: Char) {
    BOLETA("Boleta de venta electrónica", "03", 'B'),
    FACTURA("Factura electrónica", "01", 'F')
}

/** Documento del cliente con el código del catálogo 06 de SUNAT. */
enum class TipoDocumento(val etiqueta: String, val codigoSunat: String) {
    SIN_DOCUMENTO("Sin documento", "0"),
    DNI("DNI", "1"),
    RUC("RUC", "6")
}

enum class MetodoPago(val etiqueta: String) {
    EFECTIVO("Efectivo"),
    YAPE("Yape"),
    TRANSFERENCIA("Transferencia"),
    TARJETA("Tarjeta");

    /** Yape, transferencia y tarjeta piden el número de operación como sustento. */
    val pideOperacion: Boolean get() = this != EFECTIVO
}

data class Empresa(
    val ruc: String,
    val razonSocial: String,
    val nombreComercial: String,
    val direccion: String,
    val telefono: String
)

/** Tienda o almacén. Solo las tiendas venden y tienen series de comprobantes. */
data class Local(
    val id: String,
    val nombre: String,
    val tipo: TipoLocal,
    val direccion: String,
    val serieBoleta: String,
    val serieFactura: String,
    val ultimoBoleta: Long = 0,
    val ultimoFactura: Long = 0
) {
    val vende: Boolean get() = tipo == TipoLocal.TIENDA
    fun serie(tipo: TipoComprobante) = if (tipo == TipoComprobante.BOLETA) serieBoleta else serieFactura
}

data class Usuario(
    val uid: String,
    val nombre: String,
    val email: String,
    val rol: Rol,
    val localId: String,
    val activo: Boolean = true
)

data class Producto(
    val id: String = "",
    val nombre: String,
    val codigo: String,
    val modelo: String,
    val tamano: String,
    val origen: Origen,
    val precioUnidad: Long,
    val precioMayor: Long,
    val stockMinimo: Int,
    /** Unidades por local: id del local -> cantidad. */
    val stock: Map<String, Int> = emptyMap()
) {
    fun stockEn(localId: String): Int = stock[localId] ?: 0
    val stockTotal: Int get() = stock.values.sum()
    fun stockBajoEn(localId: String): Boolean = ReglasStock.esStockBajo(stockEn(localId), stockMinimo)
}

/** Un producto dentro del carrito de venta. */
data class LineaVenta(
    val productoId: String,
    val codigo: String,
    val nombre: String,
    val origen: Origen,
    val cantidad: Int,
    val precioUnidad: Long,
    val precioMayor: Long,
    /** Descuento fijo en soles por cada unidad (lo autoriza un encargado). */
    val descuentoUnitario: Long = 0,
    val autorizadoPor: String? = null
)

data class Cliente(
    val tipoDocumento: TipoDocumento,
    val numeroDocumento: String,
    val nombre: String,
    val direccion: String
) {
    companion object {
        val VARIOS = Cliente(TipoDocumento.SIN_DOCUMENTO, "", "CLIENTES VARIOS", "")
    }
}
