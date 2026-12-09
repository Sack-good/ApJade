import { useMemo, useState } from 'react'
import { Montos } from '../dominio/documentos'
import { stockEn, type Producto } from '../dominio/modelos'

/** Buscador de productos por nombre o código, con stock y precios a la vista. */
export function BuscadorProducto({ productos, localId, valor, alElegir, error, etiqueta = 'Producto', soloConStock = false }: {
  productos: Producto[]; localId: string; valor: string; alElegir: (id: string) => void; error?: string; etiqueta?: string
  soloConStock?: boolean
}) {
  const elegido = productos.find(p => p.id === valor)
  const [texto, setTexto] = useState('')
  const [abierto, setAbierto] = useState(false)
  const resultados = useMemo(() => {
    const t = texto.trim().toLowerCase()
    return productos
      .filter(p => !t || `${p.nombre} ${p.codigo} ${p.modelo}`.toLowerCase().includes(t))
      .filter(p => !soloConStock || stockEn(p, localId) > 0)
      .slice(0, 30)
  }, [productos, texto, localId, soloConStock])

  return (
    <div className={`campo buscador-producto ${error ? 'con-error' : ''}`}>
      <label>{etiqueta}</label>
      <div className="entrada">
        <input role="combobox" aria-expanded={abierto} aria-label={etiqueta}
          placeholder="Escribe nombre o código…" value={abierto ? texto : elegido ? `${elegido.nombre} (${elegido.codigo})` : texto}
          onFocus={() => { setAbierto(true); setTexto('') }}
          onBlur={() => setTimeout(() => setAbierto(false), 150)}
          onChange={e => { setTexto(e.target.value); setAbierto(true) }}
          onKeyDown={e => { if (e.key === 'Enter' && resultados[0]) { e.preventDefault(); alElegir(resultados[0].id); setAbierto(false); setTexto(''); (e.target as HTMLInputElement).blur() } }} />
      </div>
      {abierto && (
        <ul className="sugerencias" role="listbox">
          {resultados.length === 0 && <li className="sin">Sin resultados</li>}
          {resultados.map(p => (
            <li key={p.id} role="option" aria-selected={p.id === valor}
              onMouseDown={e => { e.preventDefault(); alElegir(p.id); setAbierto(false); setTexto(''); (document.activeElement as HTMLElement)?.blur() }}>
              <span><strong>{p.nombre}</strong><small>{p.codigo} · {Montos.soles(p.precioUnidad)} / mayor {Montos.soles(p.precioMayor)}</small></span>
              <span className={`stock ${stockEn(p, localId) === 0 ? 'cero' : ''}`}>{stockEn(p, localId)} u.</span>
            </li>
          ))}
        </ul>
      )}
      {error && <small className="error">{error}</small>}
    </div>
  )
}
