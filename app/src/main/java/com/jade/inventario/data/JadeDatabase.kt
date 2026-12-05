package com.jade.inventario.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Base de datos SQLite que vive en el propio celular (no necesita internet). */
@Database(entities = [Producto::class, Movimiento::class], version = 1, exportSchema = false)
abstract class JadeDatabase : RoomDatabase() {

    abstract fun inventarioDao(): InventarioDao

    companion object {
        @Volatile
        private var instancia: JadeDatabase? = null

        fun get(context: Context): JadeDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    JadeDatabase::class.java,
                    "inventario_jade.db"
                ).build().also { instancia = it }
            }
    }
}
