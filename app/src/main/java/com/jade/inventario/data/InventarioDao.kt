package com.jade.inventario.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class InventarioDao {

    // ---------- Productos ----------

    @Query("SELECT * FROM productos ORDER BY nombre COLLATE NOCASE")
    abstract fun observarProductos(): Flow<List<Producto>>

    /** Búsqueda por nombre o código; si [soloStockBajo] es true solo devuelve los que necesitan reposición. */
    @Query(
        """
        SELECT * FROM productos
        WHERE (nombre LIKE '%' || :texto || '%' OR codigo LIKE '%' || :texto || '%')
          AND (:soloStockBajo = 0 OR stock <= stockMinimo)
        ORDER BY nombre COLLATE NOCASE
        """
    )
    abstract fun buscarProductos(texto: String, soloStockBajo: Boolean): Flow<List<Producto>>

    @Query("SELECT COUNT(*) FROM productos WHERE stock <= stockMinimo")
    abstract fun contarStockBajo(): Flow<Int>

    @Query("SELECT COUNT(*) FROM productos")
    abstract suspend fun contarProductos(): Int

    @Query("SELECT COUNT(*) FROM productos")
    abstract fun observarCantidadProductos(): Flow<Int>

    @Query("SELECT COALESCE(SUM(stock), 0) FROM productos")
    abstract fun observarTotalUnidades(): Flow<Int>

    @Query("SELECT COUNT(*) FROM movimientos")
    abstract fun observarCantidadMovimientos(): Flow<Int>

    /** Unidades que entraron o salieron desde [desdeMillis] (sin contar el inventario inicial). */
    @Query(
        """
        SELECT COALESCE(SUM(cantidad), 0) FROM movimientos
        WHERE direccion = :direccion AND fecha >= :desdeMillis AND tipo != 'Inventario inicial'
        """
    )
    abstract fun observarUnidadesDesde(direccion: String, desdeMillis: Long): Flow<Int>

    @Query("SELECT * FROM productos WHERE id = :id")
    abstract suspend fun obtenerProducto(id: Long): Producto?

    @Query("SELECT COUNT(*) FROM productos WHERE codigo = :codigo COLLATE NOCASE AND id != :excluirId")
    abstract suspend fun contarCodigo(codigo: String, excluirId: Long): Int

    @Insert
    abstract suspend fun insertarProducto(producto: Producto): Long

    @Update
    abstract suspend fun actualizarProducto(producto: Producto)

    @Delete
    abstract suspend fun eliminarProducto(producto: Producto)

    @Query("UPDATE productos SET stock = :stock WHERE id = :id")
    abstract suspend fun actualizarStock(id: Long, stock: Int)

    // ---------- Movimientos ----------

    @Insert
    abstract suspend fun insertarMovimiento(movimiento: Movimiento): Long

    @Query(
        """
        SELECT m.id, m.direccion, m.cantidad, m.tipo, m.procedenciaDestino, m.fecha AS fechaMillis,
               p.nombre AS nombreProducto, p.codigo AS codigoProducto
        FROM movimientos m INNER JOIN productos p ON p.id = m.productoId
        ORDER BY m.fecha DESC, m.id DESC
        """
    )
    abstract fun observarHistorial(): Flow<List<MovimientoConProducto>>

    /**
     * Guarda un producto nuevo. Si trae cantidad inicial, también deja anotada
     * una entrada de "Inventario inicial" para que el historial cuadre con el stock.
     */
    @Transaction
    open suspend fun registrarProducto(producto: Producto): Long {
        val id = insertarProducto(producto)
        if (producto.stock > 0) {
            insertarMovimiento(
                Movimiento(
                    productoId = id,
                    direccion = TipoMovimiento.ENTRADA,
                    cantidad = producto.stock,
                    tipo = "Inventario inicial",
                    procedenciaDestino = null
                )
            )
        }
        return id
    }

    /**
     * Registra una entrada o salida y actualiza el stock del producto en la misma
     * transacción: o se guardan los dos cambios, o ninguno.
     * @return el producto con el stock ya actualizado.
     */
    @Transaction
    open suspend fun registrarMovimiento(movimiento: Movimiento): Producto {
        val producto = obtenerProducto(movimiento.productoId)
            ?: throw IllegalArgumentException("El producto ya no existe")
        val nuevoStock = ReglasStock.stockDespues(producto.stock, movimiento.direccion, movimiento.cantidad)
        insertarMovimiento(movimiento)
        actualizarStock(producto.id, nuevoStock)
        return producto.copy(stock = nuevoStock)
    }
}
