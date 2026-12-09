import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import type { LineaVenta, Producto } from './dominio/modelos'
import { ReglasVenta, type ResumenVenta } from './dominio/reglas'

/** Carrito de la venta en curso. Se guarda en el navegador para no perderlo al recargar. */
interface ValorCarrito {
  lineas: LineaVenta[]
  resumen: ResumenVenta
  agregar: (p: Producto, cantidad: number) => void
  cambiarCantidad: (productoId: string, cantidad: number) => void
  quitar: (productoId: string) => void
  vaciar: () => void
}

const Contexto = createContext<ValorCarrito | null>(null)
const CLAVE = 'jade.carrito'

export function ProveedorCarrito({ children }: { children: ReactNode }) {
  const [lineas, setLineas] = useState<LineaVenta[]>(() => {
    try { return JSON.parse(sessionStorage.getItem(CLAVE + '.v2') ?? '[]') } catch { return [] }
  })
  useEffect(() => { sessionStorage.setItem(CLAVE + '.v2', JSON.stringify(lineas)) }, [lineas])

  const valor = useMemo<ValorCarrito>(() => ({
    lineas,
    resumen: ReglasVenta.calcular(lineas),
    agregar: (p, cantidad) => setLineas(ls => ls.some(l => l.productoId === p.id)
      ? ls.map(l => l.productoId === p.id ? { ...l, cantidad: l.cantidad + cantidad } : l)
      : [...ls, {
          productoId: p.id, codigo: p.codigo, nombre: p.nombre, origen: p.origen, cantidad,
          precioUnidad: p.precioUnidad, precioMayor: p.precioMayor
        }]),
    cambiarCantidad: (id, cantidad) => setLineas(ls => cantidad <= 0 ? ls.filter(l => l.productoId !== id)
      : ls.map(l => l.productoId === id ? { ...l, cantidad } : l)),
    quitar: id => setLineas(ls => ls.filter(l => l.productoId !== id)),
    vaciar: () => setLineas([])
  }), [lineas])

  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>
}

export function useCarrito(): ValorCarrito {
  const v = useContext(Contexto)
  if (!v) throw new Error('useCarrito fuera del proveedor')
  return v
}
