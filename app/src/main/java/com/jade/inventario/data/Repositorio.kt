package com.jade.inventario.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Transaction
import com.jade.inventario.dominio.Cliente
import com.jade.inventario.dominio.Empresa
import com.jade.inventario.dominio.LineaVenta
import com.jade.inventario.dominio.Local
import com.jade.inventario.dominio.MetodoPago
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.ReglaNegocioException
import com.jade.inventario.dominio.ReglasCambio
import com.jade.inventario.dominio.ReglasStock
import com.jade.inventario.dominio.ReglasVenta
import com.jade.inventario.dominio.Rol
import com.jade.inventario.dominio.TipoComprobante
import com.jade.inventario.dominio.TipoLocal
import com.jade.inventario.dominio.Usuario
import com.jade.inventario.sunat.EmisorElectronico
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Acceso a Firebase (Firestore + Authentication). Todas las tiendas, almacenes y vendedores
 * comparten la misma base de datos en la nube.
 *
 * Colecciones:
 *  empresa/config   datos del RUC para los comprobantes
 *  locales/{id}     tienda1, tienda2, almacen1, almacen2 (con series y correlativos)
 *  usuarios/{uid}   nombre, rol y local de cada persona
 *  productos/{id}   precios y stock por local (mapa stock.{localId})
 *  movimientos      entradas, salidas, traslados, ventas y cambios
 *  ventas           comprobantes emitidos (nunca se anulan ni se borran)
 *  cambios          cambios de producto con su sustento
 */
object Repositorio {

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    private val empresaRef get() = db.collection("empresa").document("config")
    private val locales get() = db.collection("locales")
    private val usuarios get() = db.collection("usuarios")
    private val productos get() = db.collection("productos")
    private val movimientos get() = db.collection("movimientos")
    private val ventas get() = db.collection("ventas")
    private val cambios get() = db.collection("cambios")

    // ---------------- Empresa, locales y usuarios ----------------

    suspend fun obtenerEmpresa(): Empresa? = empresaRef.get().await().aEmpresa()

    suspend fun existeEmpresa(): Boolean = empresaRef.get().await().exists()

    suspend fun obtenerLocales(): List<Local> =
        locales.get().await().documents.map { it.aLocal() }.ordenados()

    private fun List<Local>.ordenados() = sortedWith(compareBy({ it.tipo != TipoLocal.TIENDA }, { it.id }))

    suspend fun obtenerUsuario(uid: String): Usuario? = usuarios.document(uid).get().await().aUsuario()

    /**
     * Primer arranque: guarda los datos de la empresa, crea las 2 tiendas y los 2 almacenes
     * y deja como administrador a quien está configurando.
     */
    suspend fun configurarEmpresa(empresa: Empresa, locales: List<Local>, admin: Usuario) {
        val batch = db.batch()
        batch.set(empresaRef, empresa.aMapa())
        locales.forEach { batch.set(this.locales.document(it.id), it.aMapa()) }
        batch.set(usuarios.document(admin.uid), admin.aMapa())
        batch.commit().await()
    }

    /** Actualiza datos de la empresa y nombres/direcciones de los locales (no toca series ni correlativos). */
    suspend fun actualizarEmpresa(empresa: Empresa, locales: List<Local>) {
        val batch = db.batch()
        batch.set(empresaRef, empresa.aMapa())
        locales.forEach {
            batch.update(this.locales.document(it.id), mapOf<String, Any>("nombre" to it.nombre, "direccion" to it.direccion))
        }
        batch.commit().await()
    }

    fun observarUsuarios(): Flow<List<Usuario>> = callbackFlow {
        val reg = usuarios.addSnapshotListener { snap, error ->
            if (error != null) { close(error); return@addSnapshotListener }
            trySend(snap?.documents.orEmpty().mapNotNull { it.aUsuario() }.sortedBy { it.nombre.lowercase() })
        }
        awaitClose { reg.remove() }
    }

    /**
     * Crea la cuenta de un vendedor o encargado sin cerrar la sesión del administrador:
     * se usa una segunda instancia de Firebase solo para crear la cuenta.
     */
    suspend fun crearUsuario(context: Context, nombre: String, email: String, clave: String, rol: Rol, localId: String) {
        val authAux = authSecundaria(context)
        val uid = try {
            authAux.createUserWithEmailAndPassword(email, clave).await().user?.uid
                ?: throw ReglaNegocioException("No se pudo crear la cuenta")
        } finally {
            authAux.signOut()
        }
        usuarios.document(uid).set(Usuario(uid, nombre, email, rol, localId, true).aMapa()).await()
    }

    suspend fun actualizarUsuario(usuario: Usuario) {
        usuarios.document(usuario.uid).set(usuario.aMapa()).await()
    }

    /**
     * Verifica el correo y la contraseña de un encargado para autorizar un descuento,
     * sin cambiar la sesión del vendedor.
     */
    suspend fun verificarAutorizador(context: Context, email: String, clave: String): Usuario {
        val authAux = authSecundaria(context)
        try {
            val uid = authAux.signInWithEmailAndPassword(email, clave).await().user?.uid
                ?: throw ReglaNegocioException("No se pudo verificar")
            val u = obtenerUsuario(uid)
            if (u == null || !u.activo || !u.rol.puedeAutorizar) {
                throw ReglaNegocioException("Esa cuenta no puede autorizar descuentos")
            }
            return u
        } finally {
            authAux.signOut()
        }
    }

    private fun authSecundaria(context: Context): FirebaseAuth {
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == APP_SECUNDARIA }
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, APP_SECUNDARIA)
        return FirebaseAuth.getInstance(app)
    }

    private const val APP_SECUNDARIA = "secundaria"

    // ---------------- Productos ----------------

    fun observarProductos(): Flow<List<Producto>> = callbackFlow {
        val reg = productos.addSnapshotListener { snap, error ->
            if (error != null) { close(error); return@addSnapshotListener }
            trySend(snap?.documents.orEmpty().map { it.aProducto() }.sortedBy { it.nombre.lowercase() })
        }
        awaitClose { reg.remove() }
    }

    suspend fun obtenerProductos(): List<Producto> =
        productos.get().await().documents.map { it.aProducto() }.sortedBy { it.nombre.lowercase() }

    suspend fun obtenerProducto(id: String): Producto? =
        productos.document(id).get().await().takeIf { it.exists() }?.aProducto()

    suspend fun existeCodigo(codigo: String, excluirId: String?): Boolean =
        productos.whereEqualTo("codigo", codigo).get().await().documents.any { it.id != excluirId }

    suspend fun contarProductos(): Int = productos.get().await().size()

    /** Registra un producto nuevo y su inventario inicial en el local indicado. */
    suspend fun crearProducto(producto: Producto, stockInicial: Int, local: Local, usuario: Usuario) {
        val ref = productos.document()
        val batch = db.batch()
        batch.set(ref, producto.copy(stock = mapOf(local.id to stockInicial)).aMapa())
        if (stockInicial > 0) {
            batch.set(movimientos.document(), movimiento(ref.id, producto, local, ReglasStock.ENTRADA,
                stockInicial, "Inventario inicial", null, usuario))
        }
        batch.commit().await()
    }

    suspend fun actualizarProducto(producto: Producto) {
        productos.document(producto.id).update(producto.aMapaSinStock()).await()
    }

    suspend fun eliminarProducto(id: String) {
        productos.document(id).delete().await()
    }

    // ---------------- Movimientos ----------------

    private fun movimiento(
        productoId: String, producto: Producto, local: Local, direccion: String, cantidad: Int,
        tipo: String, detalle: String?, usuario: Usuario
    ): Map<String, Any?> = mapOf(
        "productoId" to productoId, "codigo" to producto.codigo, "nombre" to producto.nombre,
        "localId" to local.id, "localNombre" to local.nombre, "direccion" to direccion,
        "cantidad" to cantidad, "tipo" to tipo, "detalle" to detalle,
        "usuario" to usuario.nombre, "fecha" to Timestamp.now()
    )

    private fun Transaction.leerProducto(id: String): Producto {
        val snap = get(productos.document(id))
        if (!snap.exists()) throw ReglaNegocioException("El producto ya no existe")
        return snap.aProducto()
    }

    private fun Transaction.ponerStock(productoId: String, localId: String, stock: Int) {
        update(productos.document(productoId), "stock.$localId", stock)
    }

    /** Entrada o salida manual en un local. Devuelve el producto con el stock actualizado. */
    suspend fun registrarMovimiento(
        productoId: String, local: Local, direccion: String, cantidad: Int,
        tipo: String, detalle: String?, usuario: Usuario
    ): Producto = db.runTransaction { tx ->
        val p = tx.leerProducto(productoId)
        val nuevo = ReglasStock.stockDespues(p.stockEn(local.id), direccion, cantidad, p.nombre)
        tx.ponerStock(productoId, local.id, nuevo)
        tx.set(movimientos.document(), movimiento(productoId, p, local, direccion, cantidad, tipo, detalle, usuario))
        p.copy(stock = p.stock + (local.id to nuevo))
    }.await()

    /** Traslado entre locales (por ejemplo, del almacén a la tienda): sale de uno y entra al otro. */
    suspend fun registrarTraslado(
        productoId: String, origen: Local, destino: Local, cantidad: Int, usuario: Usuario
    ): Producto = db.runTransaction { tx ->
        if (origen.id == destino.id) throw ReglaNegocioException("El origen y el destino deben ser distintos")
        val p = tx.leerProducto(productoId)
        val enOrigen = ReglasStock.stockDespues(p.stockEn(origen.id), ReglasStock.SALIDA, cantidad, p.nombre)
        val enDestino = p.stockEn(destino.id) + cantidad
        tx.ponerStock(productoId, origen.id, enOrigen)
        tx.ponerStock(productoId, destino.id, enDestino)
        tx.set(movimientos.document(), movimiento(productoId, p, origen, ReglasStock.SALIDA, cantidad,
            "Traslado", "hacia ${destino.nombre}", usuario))
        tx.set(movimientos.document(), movimiento(productoId, p, destino, ReglasStock.ENTRADA, cantidad,
            "Traslado", "desde ${origen.nombre}", usuario))
        p.copy(stock = p.stock + (origen.id to enOrigen) + (destino.id to enDestino))
    }.await()

    fun observarMovimientos(limite: Long = 300): Flow<List<MovimientoRegistro>> = callbackFlow {
        val reg = movimientos.orderBy("fecha", Query.Direction.DESCENDING).limit(limite)
            .addSnapshotListener { snap, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                trySend(snap?.documents.orEmpty().map { it.aMovimiento() })
            }
        awaitClose { reg.remove() }
    }

    // ---------------- Ventas ----------------

    data class Pago(val metodo: MetodoPago, val recibido: Long, val numeroOperacion: String?)

    /**
     * Registra la venta en una sola transacción: toma el siguiente número de la serie de la
     * tienda, descuenta el stock de cada producto y guarda el comprobante. Si algo falla
     * (por ejemplo, falta stock) no se guarda nada.
     * Necesita internet: así dos vendedores nunca reciben el mismo número de comprobante.
     * @return el id de la venta registrada.
     */
    suspend fun registrarVenta(
        tipo: TipoComprobante, cliente: Cliente, lineas: List<LineaVenta>, pago: Pago,
        local: Local, usuario: Usuario
    ): String {
        if (lineas.isEmpty()) throw ReglaNegocioException("El carrito está vacío")
        if (!local.vende) throw ReglaNegocioException("Solo se puede vender desde una tienda")
        val resumen = ReglasVenta.calcular(lineas)
        if (tipo == TipoComprobante.FACTURA && !resumen.puedeFactura) {
            throw ReglaNegocioException("Los peluches nacionales solo se venden con boleta")
        }
        ReglasVenta.validarCliente(tipo, cliente, resumen.total)?.let { throw ReglaNegocioException(it) }
        val vuelto = if (pago.metodo == MetodoPago.EFECTIVO) {
            ReglasVenta.vuelto(resumen.total, pago.recibido)
                ?: throw ReglaNegocioException("El monto recibido no alcanza para el total")
        } else 0L

        val ventaRef = ventas.document()
        val localRef = locales.document(local.id)
        db.runTransaction { tx ->
            // 1) Lecturas (Firestore exige leer todo antes de escribir)
            val localSnap = tx.get(localRef)
            val porProducto = lineas.groupBy { it.productoId }.mapValues { (_, ls) -> ls.sumOf { it.cantidad } }
            val actuales = porProducto.keys.associateWith { tx.leerProducto(it) }

            // 2) Validar stock y calcular el nuevo
            val nuevosStocks = porProducto.mapValues { (id, cant) ->
                val p = actuales.getValue(id)
                ReglasStock.stockDespues(p.stockEn(local.id), ReglasStock.SALIDA, cant, p.nombre)
            }
            val campo = if (tipo == TipoComprobante.BOLETA) "ultimoBoleta" else "ultimoFactura"
            val correlativo = (localSnap.getLong(campo) ?: 0L) + 1
            val serie = localSnap.getString(if (tipo == TipoComprobante.BOLETA) "serieBoleta" else "serieFactura")
                ?: local.serie(tipo)

            val venta = Venta(
                id = ventaRef.id, tipo = tipo, serie = serie, correlativo = correlativo, fecha = Date(),
                localId = local.id, localNombre = local.nombre, localDireccion = local.direccion,
                vendedor = usuario.nombre, cliente = cliente,
                items = resumen.items.map {
                    ItemVendido(it.linea.productoId, it.linea.codigo, it.linea.nombre, it.linea.origen,
                        it.linea.cantidad, it.precioAplicado, it.descuentoUnitario, it.descuento, it.importe,
                        it.linea.autorizadoPor)
                },
                porMayor = resumen.porMayor, opGravada = resumen.opGravada, igv = resumen.igv,
                opExonerada = resumen.opExonerada, descuentos = resumen.descuentos, total = resumen.total,
                metodoPago = pago.metodo,
                montoRecibido = if (pago.metodo == MetodoPago.EFECTIVO) pago.recibido else resumen.total,
                vuelto = vuelto, numeroOperacion = pago.numeroOperacion,
                estadoSunat = EmisorElectronico.ESTADO_NO_ENVIADO, cambiados = emptyMap()
            )

            // 3) Escrituras
            tx.update(localRef, campo, correlativo)
            nuevosStocks.forEach { (id, stock) -> tx.ponerStock(id, local.id, stock) }
            tx.set(ventaRef, venta.aMapa())
            resumen.items.forEach {
                tx.set(movimientos.document(), movimiento(it.linea.productoId, actuales.getValue(it.linea.productoId),
                    local, ReglasStock.SALIDA, it.linea.cantidad,
                    if (resumen.porMayor) "Venta al por mayor" else "Venta al por menor", venta.numero, usuario))
            }
        }.await()
        return ventaRef.id
    }

    fun observarVenta(id: String): Flow<Venta?> = callbackFlow {
        val reg = ventas.document(id).addSnapshotListener { snap, error ->
            if (error != null) { close(error); return@addSnapshotListener }
            trySend(snap?.takeIf { it.exists() }?.aVenta())
        }
        awaitClose { reg.remove() }
    }

    fun observarVentas(limite: Long = 300): Flow<List<Venta>> = callbackFlow {
        val reg = ventas.orderBy("fecha", Query.Direction.DESCENDING).limit(limite)
            .addSnapshotListener { snap, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                trySend(snap?.documents.orEmpty().map { it.aVenta() })
            }
        awaitClose { reg.remove() }
    }

    fun observarVentasDesde(desde: Date): Flow<List<Venta>> = callbackFlow {
        val reg = ventas.whereGreaterThanOrEqualTo("fecha", Timestamp(desde))
            .addSnapshotListener { snap, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                trySend(snap?.documents.orEmpty().map { it.aVenta() })
            }
        awaitClose { reg.remove() }
    }

    // ---------------- Cambios de producto ----------------

    /**
     * Cambio de producto con sustento: el cliente devuelve [cantidad] unidades de [item] y se lleva
     * el producto [nuevoId]. No se devuelve dinero ni se anula la venta.
     * @return la diferencia que paga el cliente (0 si el nuevo no cuesta más).
     */
    suspend fun registrarCambio(
        venta: Venta, item: ItemVendido, cantidad: Int, nuevoId: String, sustento: String,
        metodoDiferencia: MetodoPago?, local: Local, usuario: Usuario
    ): Long {
        val ventaRef = ventas.document(venta.id)
        return db.runTransaction { tx ->
            val ventaSnap = tx.get(ventaRef)
            if (!ventaSnap.exists()) throw ReglaNegocioException("La venta ya no existe")
            val ventaActual = ventaSnap.aVenta()
            val yaCambiado = ventaActual.cambiados[item.productoId] ?: 0
            ReglasCambio.validar(cantidad, item.cantidad - yaCambiado, sustento)
                ?.let { throw ReglaNegocioException(it) }

            val devueltoSnap = tx.get(productos.document(item.productoId))
            val nuevo = tx.leerProducto(nuevoId)

            val precioNuevo = if (venta.porMayor) nuevo.precioMayor else nuevo.precioUnidad
            val diferencia = ReglasCambio.diferencia(
                ReglasCambio.pagadoPorUnidad(item.importe, item.cantidad), precioNuevo, cantidad
            )
            if (diferencia > 0 && metodoDiferencia == null) {
                throw ReglaNegocioException("Elige cómo paga el cliente la diferencia")
            }

            // Stock: el devuelto vuelve a este local y el nuevo sale de este local.
            val mismoProducto = nuevoId == item.productoId
            if (mismoProducto) {
                // Cambio por otra unidad del mismo peluche (por ejemplo, venía fallado): el stock no varía.
                ReglasStock.stockDespues(nuevo.stockEn(local.id) + cantidad, ReglasStock.SALIDA, cantidad, nuevo.nombre)
            } else {
                val stockNuevo = ReglasStock.stockDespues(nuevo.stockEn(local.id), ReglasStock.SALIDA, cantidad, nuevo.nombre)
                tx.ponerStock(nuevoId, local.id, stockNuevo)
                if (devueltoSnap.exists()) {
                    val devuelto = devueltoSnap.aProducto()
                    tx.ponerStock(item.productoId, local.id, devuelto.stockEn(local.id) + cantidad)
                }
            }

            tx.update(ventaRef, "cambiados.${item.productoId}", yaCambiado + cantidad)
            tx.set(cambios.document(), mapOf(
                "ventaId" to venta.id, "comprobante" to venta.numero,
                "devueltoId" to item.productoId, "devueltoNombre" to item.nombre,
                "entregadoId" to nuevoId, "entregadoNombre" to nuevo.nombre,
                "cantidad" to cantidad, "diferencia" to diferencia.coerceAtLeast(0),
                "metodoDiferencia" to metodoDiferencia?.name, "sustento" to sustento.trim(),
                "usuario" to usuario.nombre, "localId" to local.id, "localNombre" to local.nombre,
                "fecha" to Timestamp.now()
            ))
            val devueltoComoProducto = Producto(nombre = item.nombre, codigo = item.codigo, modelo = "", tamano = "",
                origen = item.origen, precioUnidad = 0, precioMayor = 0, stockMinimo = 0)
            tx.set(movimientos.document(), movimiento(item.productoId, devueltoComoProducto, local,
                ReglasStock.ENTRADA, cantidad, "Cambio (devuelve cliente)", venta.numero, usuario))
            tx.set(movimientos.document(), movimiento(nuevoId, nuevo, local,
                ReglasStock.SALIDA, cantidad, "Cambio (se entrega)", venta.numero, usuario))
            diferencia.coerceAtLeast(0)
        }.await()
    }

    fun observarCambios(limite: Long = 200): Flow<List<CambioRegistro>> = callbackFlow {
        val reg = cambios.orderBy("fecha", Query.Direction.DESCENDING).limit(limite)
            .addSnapshotListener { snap, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                trySend(snap?.documents.orEmpty().map { it.aCambio() })
            }
        awaitClose { reg.remove() }
    }
}
