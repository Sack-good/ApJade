package com.jade.inventario.data

import com.jade.inventario.dominio.Origen
import com.jade.inventario.dominio.Producto
import com.jade.inventario.dominio.ReglasStock
import com.jade.inventario.dominio.Usuario
import com.jade.inventario.ui.EmpresaActivity

/** Catálogo de ejemplo para la demo: peluches importados y nacionales con stock en cada local. */
object DatosEjemplo {

    private fun p(nombre: String, codigo: String, modelo: String, tamano: String, origen: Origen,
                  unidad: Long, mayor: Long, minimo: Int, t1: Int, t2: Int, a1: Int, a2: Int) =
        Producto(
            nombre = nombre, codigo = codigo, modelo = modelo, tamano = tamano, origen = origen,
            precioUnidad = unidad, precioMayor = mayor, stockMinimo = minimo,
            stock = mapOf(
                EmpresaActivity.TIENDA_1 to t1, EmpresaActivity.TIENDA_2 to t2,
                EmpresaActivity.ALMACEN_1 to a1, EmpresaActivity.ALMACEN_2 to a2
            )
        )

    val productos = listOf(
        p("Peluche oso 30 cm", "PEL-001", "Oso", "30 cm", Origen.IMPORTADO, 35_00, 28_00, 5, 24, 10, 60, 40),
        p("Peluche conejo 25 cm", "PEL-002", "Conejo", "25 cm", Origen.IMPORTADO, 29_90, 24_00, 5, 3, 8, 30, 0),
        p("Peluche panda 40 cm", "PEL-003", "Panda", "40 cm", Origen.IMPORTADO, 55_00, 45_00, 4, 12, 6, 20, 15),
        p("Peluche unicornio 30 cm", "PEL-004", "Unicornio", "30 cm", Origen.IMPORTADO, 39_90, 32_00, 5, 2, 7, 25, 10),
        p("Peluche perro 20 cm", "PEL-005", "Perro", "20 cm", Origen.IMPORTADO, 25_00, 20_00, 6, 18, 9, 40, 20),
        p("Llavero osito Jade", "NAC-001", "Oso", "10 cm", Origen.NACIONAL, 8_00, 6_00, 10, 40, 30, 100, 50),
        p("Peluche gato artesanal 25 cm", "NAC-002", "Gato", "25 cm", Origen.NACIONAL, 30_00, 25_00, 4, 6, 4, 15, 10)
    )

    /** Crea los productos con su stock por local (solo cuando el catálogo está vacío). */
    suspend fun cargar(usuario: Usuario) {
        productos.forEach { prod ->
            val local = Sesion.local(EmpresaActivity.TIENDA_1) ?: return
            // Se crea con el stock de la tienda 1 y luego se completa el resto de locales con entradas.
            Repositorio.crearProducto(prod.copy(stock = emptyMap()), prod.stockEn(local.id), local, usuario)
        }
        val creados = Repositorio.obtenerProductos()
        creados.forEach { creado ->
            val ejemplo = productos.find { it.codigo == creado.codigo } ?: return@forEach
            Sesion.locales.filter { it.id != EmpresaActivity.TIENDA_1 }.forEach { local ->
                val cant = ejemplo.stockEn(local.id)
                if (cant > 0) {
                    Repositorio.registrarMovimiento(creado.id, local, ReglasStock.ENTRADA,
                        cant, "Inventario inicial", null, usuario)
                }
            }
        }
    }
}
