import type { Local, Origen, Producto, Usuario } from '../dominio/modelos'
import { crearProducto, LOCALES_ID } from './repositorio'

/** Catálogo de ejemplo para la demo: peluches importados y nacionales con stock en cada local. */
const p = (nombre: string, codigo: string, modelo: string, tamano: string, origen: Origen, unidad: number, mayor: number,
  minimo: number, [t1, t2, a1, a2]: number[]): Omit<Producto, 'id'> => ({
  nombre, codigo, modelo, tamano, origen, precioUnidad: unidad, precioMayor: mayor, stockMinimo: minimo,
  stock: { [LOCALES_ID.tienda1]: t1, [LOCALES_ID.tienda2]: t2, [LOCALES_ID.almacen1]: a1, [LOCALES_ID.almacen2]: a2 }
})

export const CATALOGO_EJEMPLO = [
  p('Peluche oso 30 cm', 'PEL-001', 'Oso', '30 cm', 'IMPORTADO', 35_00, 28_00, 5, [24, 10, 60, 40]),
  p('Peluche conejo 25 cm', 'PEL-002', 'Conejo', '25 cm', 'IMPORTADO', 29_90, 24_00, 5, [3, 8, 30, 0]),
  p('Peluche panda 40 cm', 'PEL-003', 'Panda', '40 cm', 'IMPORTADO', 55_00, 45_00, 4, [12, 6, 20, 15]),
  p('Peluche unicornio 30 cm', 'PEL-004', 'Unicornio', '30 cm', 'IMPORTADO', 39_90, 32_00, 5, [2, 7, 25, 10]),
  p('Peluche perro 20 cm', 'PEL-005', 'Perro', '20 cm', 'IMPORTADO', 25_00, 20_00, 6, [18, 9, 40, 20]),
  p('Peluche koala 30 cm', 'PEL-006', 'Koala', '30 cm', 'IMPORTADO', 35_00, 28_00, 5, [15, 8, 30, 20]),
  p('Llavero osito Jade', 'NAC-001', 'Oso', '10 cm', 'NACIONAL', 8_00, 6_00, 10, [40, 30, 100, 50]),
  p('Peluche gato artesanal 25 cm', 'NAC-002', 'Gato', '25 cm', 'NACIONAL', 30_00, 25_00, 4, [6, 4, 15, 10]),
  p('Llavero conejito Jade', 'NAC-003', 'Conejo', '10 cm', 'NACIONAL', 8_00, 6_00, 10, [35, 25, 80, 40])
]

export async function cargarEjemplo(locales: Local[], usuario: Usuario) {
  for (const prod of CATALOGO_EJEMPLO) await crearProducto(prod, locales, usuario)
}
