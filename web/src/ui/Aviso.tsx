import { useEffect, useState } from 'react'

type Tipo = 'ok' | 'error' | 'info'
interface Mensaje { id: number; texto: string; tipo: Tipo }
let oyente: ((m: Mensaje) => void) | null = null
let contador = 0

/** Muestra un aviso corto abajo de la pantalla. */
export function avisar(texto: string, tipo: Tipo = 'ok') {
  oyente?.({ id: ++contador, texto, tipo })
}

export function Avisos() {
  const [lista, setLista] = useState<Mensaje[]>([])
  useEffect(() => {
    oyente = m => {
      setLista(l => [...l, m])
      setTimeout(() => setLista(l => l.filter(x => x.id !== m.id)), 4500)
    }
    return () => { oyente = null }
  }, [])
  return (
    <div className="avisos" role="status" aria-live="polite">
      {lista.map(m => <div key={m.id} className={`aviso aviso-${m.tipo}`}>{m.texto}</div>)}
    </div>
  )
}
