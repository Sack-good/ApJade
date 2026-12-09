import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { observarProductos } from '../datos/repositorio'
import { stockEn, stockTotal, type Producto } from '../dominio/modelos'
import { ReglasStock } from '../dominio/reglas'
import { useListo } from '../sesion'
import { Cargando, Pildora, Vacio } from '../ui/Componentes'
import { useEnVivo } from '../ui/hooks'

/** Existencias del local actual, con el detalle de cuánto hay en cada tienda y almacén. */
export default function Existencias() {
  const { local, locales } = useListo()
  const [params, setParams] = useSearchParams()
  const soloBajo = params.get('bajo') === '1'
  const [texto, setTexto] = useState('')
  const [productos, cargando] = useEnVivo<Producto[]>(observarProductos, [])
  const bajo = (p: Producto) => ReglasStock.esStockBajo(stockEn(p, local.id), p.stockMinimo)
  const lista = productos
    .filter(p => !texto || `${p.nombre} ${p.codigo}`.toLowerCase().includes(texto.toLowerCase()))
    .filter(p => !soloBajo || bajo(p))

  return (
    <div>
      <div className="acciones">
        <input className="buscador" placeholder="Buscar por nombre o código" value={texto} onChange={e => setTexto(e.target.value)} />
        <div className="segmentos" role="group" aria-label="Filtro">
          <button className={!soloBajo ? 'activo' : ''} onClick={() => setParams({})}>Todos</button>
          <button className={soloBajo ? 'activo' : ''} onClick={() => setParams({ bajo: '1' })}>Stock bajo</button>
        </div>
      </div>
      {cargando ? <Cargando /> : lista.length === 0 ? (
        <Vacio>{soloBajo ? `Ningún producto tiene stock bajo en ${local.nombre}.` : 'No hay productos que coincidan.'}</Vacio>
      ) : (
        <div className="tabla-envoltura">
          <table className="tabla">
            <thead><tr>
              <th>Producto</th>
              {locales.map(l => <th key={l.id} className={`num ${l.id === local.id ? 'resaltado' : ''}`}>{l.nombre}</th>)}
              <th className="num">Total</th><th className="num">Mínimo</th>
            </tr></thead>
            <tbody>
              {lista.map(p => (
                <tr key={p.id} className={bajo(p) ? 'fila-alerta' : ''}>
                  <td><strong>{p.nombre}</strong><small>{p.codigo}</small>{bajo(p) && <Pildora tono="rosa">Stock bajo</Pildora>}</td>
                  {locales.map(l => <td key={l.id} className={`num ${l.id === local.id ? 'resaltado' : ''}`}>{stockEn(p, l.id)}</td>)}
                  <td className="num">{stockTotal(p)}</td>
                  <td className="num">{p.stockMinimo}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
