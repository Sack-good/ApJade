# Importaciones Jade · Control de inventario (Android)

Aplicación móvil Android para registrar los peluches de la tienda Importaciones Jade,
anotar entradas y salidas, consultar existencias y ver alertas de stock bajo.
Proyecto del curso de Aplicaciones Móviles (UCV, 2026).

## Tecnologías

| Herramienta | Uso |
|---|---|
| Android Studio | Entorno de desarrollo |
| Kotlin | Lógica de la aplicación |
| XML + Material Components 3 | Pantallas |
| RecyclerView | Listas de productos y movimientos |
| SQLite con Room | Base de datos local, sin internet |
| JUnit | Pruebas de las reglas de stock |

Requisitos: Android Studio Ladybug (2024.2) o más reciente (probado en Android Studio 2026.1 con JBR 25 y Gradle 9.2.1). El celular o emulador debe tener Android 8.0 (API 26) o superior.

## Funciones (las 5 operaciones de la lista de cotejo)

1. **Registrar productos**: nombre, código (ej. PEL-001), modelo, tamaño, cantidad inicial y stock mínimo.
2. **Registrar entradas**: compra de importación, compra local, devolución u otro, con procedencia opcional.
3. **Registrar salidas**: venta al por menor, al por mayor, de exportación, producto dañado u otro, con destino opcional. No deja sacar más unidades de las que hay.
4. **Consultar existencias**: búsqueda por nombre o código y filtro *Todos / Stock bajo*.
5. **Alertas de stock bajo**: el inicio muestra cuántos productos hay que reponer; en la lista se ven en rojo con la etiqueta *Stock bajo*. Un producto tiene stock bajo cuando su cantidad es **igual o menor** a su stock mínimo.

Extra: historial de movimientos, edición y eliminación de productos, y la opción
*⋮ → Cargar datos de ejemplo* en el inicio (los 5 peluches de los bocetos) para probar o tomar capturas.

## Cómo abrir y ejecutar en Android Studio

1. Descarga el proyecto: en GitHub, botón **Code → Download ZIP** (y descomprímelo), o
   en Android Studio **File → New → Project from Version Control** con la URL del repositorio.
2. En Android Studio: **File → Open** y elige la carpeta `ApJade` (la que tiene `settings.gradle.kts`).
3. Espera a que termine **Gradle Sync** (la primera vez descarga librerías, necesita internet).
   Si Android Studio pide instalar el *SDK Platform 35* o actualizar algo, acepta.
4. Crea un emulador si no tienes: **Tools → Device Manager → +** (por ejemplo un Pixel con Android 14 o 15).
   O conecta tu celular con la *Depuración USB* activada.
5. Pulsa ▶ **Run 'app'**.

Para correr las pruebas unitarias: clic derecho en `app/src/test` → **Run 'Tests in ...'**.

## Estructura

```
app/src/main/java/com/jade/inventario/
├── data/
│   ├── Producto.kt          Tabla de productos
│   ├── Movimiento.kt        Tabla de entradas y salidas
│   ├── InventarioDao.kt     Consultas y transacciones (registrar movimiento + actualizar stock)
│   ├── ReglasStock.kt       Cálculo del stock y regla de stock bajo
│   ├── JadeDatabase.kt      Base de datos Room (SQLite en el celular)
│   └── DatosEjemplo.kt      Productos de ejemplo de los bocetos
└── ui/
    ├── MainActivity.kt          Inicio (Figura 1)
    ├── ProductosActivity.kt     Lista de productos
    ├── ProductoFormActivity.kt  Registro de productos (Figura 2)
    ├── MovimientosActivity.kt   Entradas y salidas (Figura 3)
    ├── ExistenciasActivity.kt   Existencias y alertas (Figura 4)
    ├── HistorialActivity.kt     Historial de movimientos
    └── ProductoAdapter.kt       Tarjetas de producto (rojo si hay stock bajo)
```
