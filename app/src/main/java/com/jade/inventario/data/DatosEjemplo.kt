package com.jade.inventario.data

/** Productos de ejemplo (los mismos de los bocetos) para probar la app sin datos reales. */
object DatosEjemplo {
    val productos = listOf(
        Producto(nombre = "Peluche oso 30 cm", codigo = "PEL-001", modelo = "Oso", tamano = "30 cm", stock = 24, stockMinimo = 5),
        Producto(nombre = "Peluche conejo 25 cm", codigo = "PEL-002", modelo = "Conejo", tamano = "25 cm", stock = 3, stockMinimo = 5),
        Producto(nombre = "Peluche panda 40 cm", codigo = "PEL-003", modelo = "Panda", tamano = "40 cm", stock = 12, stockMinimo = 4),
        Producto(nombre = "Peluche unicornio 30 cm", codigo = "PEL-004", modelo = "Unicornio", tamano = "30 cm", stock = 2, stockMinimo = 5),
        Producto(nombre = "Peluche perro 20 cm", codigo = "PEL-005", modelo = "Perro", tamano = "20 cm", stock = 18, stockMinimo = 6)
    )
}
