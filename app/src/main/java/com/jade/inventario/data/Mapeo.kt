package com.jade.inventario.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.jade.inventario.dominio.Cliente
import com.jade.inventario.dominio.Empresa
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.MetodoPago
import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.Rol
import com.jade.inventario.dominio.TipoComprobante
import com.jade.inventario.dominio.TipoDocumento
import com.jade.inventario.dominio.TipoLocal
import com.jade.inventario.dominio.Usuario
import java.util.Date

/*
 * Conversión entre los modelos de la app y los documentos de Firestore.
 * Se hace a mano (mapas) para que el formato guardado sea claro y estable.
 */

internal inline fun <reified E : Enum<E>> enumDe(valor: Any?, porDefecto: E): E =
    enumValues<E>().firstOrNull { it.name == valor } ?: porDefecto

internal fun Any?.comoLong(): Long = (this as? Number)?.toLong() ?: 0L
internal fun Any?.comoInt(): Int = (this as? Number)?.toInt() ?: 0
internal fun Any?.comoTexto(): String = this as? String ?: ""

// ---------- Empresa ----------

fun Empresa.aMapa(): Map<String, Any> = mapOf(
    "ruc" to ruc, "razonSocial" to razonSocial, "nombreComercial" to nombreComercial,
    "direccion" to direccion, "telefono" to telefono
)

fun DocumentSnapshot.aEmpresa(): Empresa? = if (!exists()) null else Empresa(
    ruc = getString("ruc").orEmpty(),
    razonSocial = getString("razonSocial").orEmpty(),
    nombreComercial = getString("nombreComercial").orEmpty(),
    direccion = getString("direccion").orEmpty(),
    telefono = getString("telefono").orEmpty()
)

// ---------- Locales ----------

fun Local.aMapa(): Map<String, Any> = mapOf(
    "nombre" to nombre, "tipo" to tipo.name, "direccion" to direccion,
    "serieBoleta" to serieBoleta, "serieFactura" to serieFactura,
    "ultimoBoleta" to ultimoBoleta, "ultimoFactura" to ultimoFactura
)

fun DocumentSnapshot.aLocal(): Local = Local(
    id = id,
    nombre = getString("nombre").orEmpty(),
    tipo = enumDe(getString("tipo"), TipoLocal.TIENDA),
    direccion = getString("direccion").orEmpty(),
    serieBoleta = getString("serieBoleta").orEmpty(),
    serieFactura = getString("serieFactura").orEmpty(),
    ultimoBoleta = getLong("ultimoBoleta") ?: 0,
    ultimoFactura = getLong("ultimoFactura") ?: 0
)

// ---------- Usuarios ----------

fun Usuario.aMapa(): Map<String, Any> = mapOf(
    "nombre" to nombre, "email" to email, "rol" to rol.name, "localId" to localId, "activo" to activo
)

fun DocumentSnapshot.aUsuario(): Usuario? = if (!exists()) null else Usuario(
    uid = id,
    nombre = getString("nombre").orEmpty(),
    email = getString("email").orEmpty(),
    rol = enumDe(getString("rol"), Rol.VENDEDOR),
    localId = getString("localId").orEmpty(),
    activo = getBoolean("activo") ?: false
)

// ---------- Productos ----------

fun Producto.aMapa(): Map<String, Any> = mapOf(
    "nombre" to nombre, "codigo" to codigo, "modelo" to modelo, "tamano" to tamano,
    "origen" to origen.name, "precioUnidad" to precioUnidad, "precioMayor" to precioMayor,
    "stockMinimo" to stockMinimo, "stock" to stock
)

/** Datos editables del producto (sin el stock, que solo cambia con movimientos y ventas). */
fun Producto.aMapaSinStock(): Map<String, Any> = aMapa() - "stock"

fun DocumentSnapshot.aProducto(): Producto = Producto(
    id = id,
    nombre = getString("nombre").orEmpty(),
    codigo = getString("codigo").orEmpty(),
    modelo = getString("modelo").orEmpty(),
    tamano = getString("tamano").orEmpty(),
    origen = enumDe(getString("origen"), Origen.IMPORTADO),
    precioUnidad = getLong("precioUnidad") ?: 0,
    precioMayor = getLong("precioMayor") ?: 0,
    stockMinimo = (getLong("stockMinimo") ?: 0).toInt(),
    stock = (get("stock") as? Map<*, *>)?.entries
        ?.associate { (k, v) -> k.toString() to v.comoInt() } ?: emptyMap()
)

// ---------- Movimientos ----------

data class MovimientoRegistro(
    val id: String,
    val productoId: String,
    val codigo: String,
    val nombre: String,
    val localId: String,
    val localNombre: String,
    val direccion: String,
    val cantidad: Int,
    val tipo: String,
    val detalle: String?,
    val usuario: String,
    val fecha: Date
)

fun DocumentSnapshot.aMovimiento(): MovimientoRegistro = MovimientoRegistro(
    id = id,
    productoId = getString("productoId").orEmpty(),
    codigo = getString("codigo").orEmpty(),
    nombre = getString("nombre").orEmpty(),
    localId = getString("localId").orEmpty(),
    localNombre = getString("localNombre").orEmpty(),
    direccion = getString("direccion").orEmpty(),
    cantidad = (getLong("cantidad") ?: 0).toInt(),
    tipo = getString("tipo").orEmpty(),
    detalle = getString("detalle"),
    usuario = getString("usuario").orEmpty(),
    fecha = getTimestamp("fecha")?.toDate() ?: Date()
)

// ---------- Ventas ----------

/** Un producto vendido, tal como quedó en el comprobante. */
data class ItemVendido(
    val productoId: String,
    val codigo: String,
    val nombre: String,
    val origen: Origen,
    val cantidad: Int,
    val precioUnitario: Long,
    val descuentoUnitario: Long,
    val descuento: Long,
    val importe: Long,
    val autorizadoPor: String?
)

/** Venta registrada con su comprobante. Las ventas nunca se anulan ni se borran. */
data class Venta(
    val id: String,
    val tipo: TipoComprobante,
    val serie: String,
    val correlativo: Long,
    val fecha: Date,
    val localId: String,
    val localNombre: String,
    val localDireccion: String,
    val vendedor: String,
    val cliente: Cliente,
    val items: List<ItemVendido>,
    val porMayor: Boolean,
    val opGravada: Long,
    val igv: Long,
    val opExonerada: Long,
    val descuentos: Long,
    val total: Long,
    val metodoPago: MetodoPago,
    val montoRecibido: Long,
    val vuelto: Long,
    val numeroOperacion: String?,
    /** Estado frente a SUNAT. En la demo siempre queda "NO_ENVIADO". */
    val estadoSunat: String,
    /** Unidades ya cambiadas por producto (para no cambiar más de lo vendido). */
    val cambiados: Map<String, Int>
) {
    val numero: String get() = com.jade.inventario.dominio.ReglasVenta.numeroComprobante(serie, correlativo)
}

fun ItemVendido.aMapa(): Map<String, Any?> = mapOf(
    "productoId" to productoId, "codigo" to codigo, "nombre" to nombre, "origen" to origen.name,
    "cantidad" to cantidad, "precioUnitario" to precioUnitario, "descuentoUnitario" to descuentoUnitario,
    "descuento" to descuento, "importe" to importe, "autorizadoPor" to autorizadoPor
)

fun Venta.aMapa(): Map<String, Any?> = mapOf(
    "tipo" to tipo.name, "serie" to serie, "correlativo" to correlativo, "numero" to numero,
    "fecha" to Timestamp(fecha), "localId" to localId, "localNombre" to localNombre,
    "localDireccion" to localDireccion, "vendedor" to vendedor,
    "cliente" to mapOf(
        "tipoDocumento" to cliente.tipoDocumento.name, "numeroDocumento" to cliente.numeroDocumento,
        "nombre" to cliente.nombre, "direccion" to cliente.direccion
    ),
    "items" to items.map { it.aMapa() },
    "porMayor" to porMayor, "opGravada" to opGravada, "igv" to igv, "opExonerada" to opExonerada,
    "descuentos" to descuentos, "total" to total, "metodoPago" to metodoPago.name,
    "montoRecibido" to montoRecibido, "vuelto" to vuelto, "numeroOperacion" to numeroOperacion,
    "estadoSunat" to estadoSunat, "cambiados" to cambiados
)

fun DocumentSnapshot.aVenta(): Venta {
    val c = get("cliente") as? Map<*, *> ?: emptyMap<String, Any>()
    val items = (get("items") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map { m ->
        ItemVendido(
            productoId = m["productoId"].comoTexto(),
            codigo = m["codigo"].comoTexto(),
            nombre = m["nombre"].comoTexto(),
            origen = enumDe(m["origen"], Origen.IMPORTADO),
            cantidad = m["cantidad"].comoInt(),
            precioUnitario = m["precioUnitario"].comoLong(),
            descuentoUnitario = m["descuentoUnitario"].comoLong(),
            descuento = m["descuento"].comoLong(),
            importe = m["importe"].comoLong(),
            autorizadoPor = m["autorizadoPor"] as? String
        )
    }
    return Venta(
        id = id,
        tipo = enumDe(getString("tipo"), TipoComprobante.BOLETA),
        serie = getString("serie").orEmpty(),
        correlativo = getLong("correlativo") ?: 0,
        fecha = getTimestamp("fecha")?.toDate() ?: Date(),
        localId = getString("localId").orEmpty(),
        localNombre = getString("localNombre").orEmpty(),
        localDireccion = getString("localDireccion").orEmpty(),
        vendedor = getString("vendedor").orEmpty(),
        cliente = Cliente(
            tipoDocumento = enumDe(c["tipoDocumento"], TipoDocumento.SIN_DOCUMENTO),
            numeroDocumento = c["numeroDocumento"].comoTexto(),
            nombre = c["nombre"].comoTexto(),
            direccion = c["direccion"].comoTexto()
        ),
        items = items,
        porMayor = getBoolean("porMayor") ?: false,
        opGravada = getLong("opGravada") ?: 0,
        igv = getLong("igv") ?: 0,
        opExonerada = getLong("opExonerada") ?: 0,
        descuentos = getLong("descuentos") ?: 0,
        total = getLong("total") ?: 0,
        metodoPago = enumDe(getString("metodoPago"), MetodoPago.EFECTIVO),
        montoRecibido = getLong("montoRecibido") ?: 0,
        vuelto = getLong("vuelto") ?: 0,
        numeroOperacion = getString("numeroOperacion"),
        estadoSunat = getString("estadoSunat").orEmpty(),
        cambiados = (get("cambiados") as? Map<*, *>)?.entries
            ?.associate { (k, v) -> k.toString() to v.comoInt() } ?: emptyMap()
    )
}

// ---------- Cambios ----------

data class CambioRegistro(
    val id: String,
    val ventaId: String,
    val comprobante: String,
    val devueltoNombre: String,
    val entregadoNombre: String,
    val cantidad: Int,
    val diferencia: Long,
    val sustento: String,
    val usuario: String,
    val localNombre: String,
    val fecha: Date
)

fun DocumentSnapshot.aCambio(): CambioRegistro = CambioRegistro(
    id = id,
    ventaId = getString("ventaId").orEmpty(),
    comprobante = getString("comprobante").orEmpty(),
    devueltoNombre = getString("devueltoNombre").orEmpty(),
    entregadoNombre = getString("entregadoNombre").orEmpty(),
    cantidad = (getLong("cantidad") ?: 0).toInt(),
    diferencia = getLong("diferencia") ?: 0,
    sustento = getString("sustento").orEmpty(),
    usuario = getString("usuario").orEmpty(),
    localNombre = getString("localNombre").orEmpty(),
    fecha = getTimestamp("fecha")?.toDate() ?: Date()
)
