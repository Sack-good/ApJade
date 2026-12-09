import { useEffect, useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes } from 'react'

interface CampoProps extends InputHTMLAttributes<HTMLInputElement> {
  etiqueta: string
  error?: string | null
  ayuda?: string | null
  prefijo?: string
}

/** Campo de texto con etiqueta, ayuda y mensaje de error. */
export function Campo({ etiqueta, error, ayuda, prefijo, className, ...resto }: CampoProps) {
  const id = useId()
  return (
    <div className={`campo ${error ? 'con-error' : ''} ${className ?? ''}`}>
      <label htmlFor={id}>{etiqueta}</label>
      <div className="entrada">
        {prefijo && <span className="prefijo">{prefijo}</span>}
        <input id={id} aria-invalid={!!error} {...resto} />
      </div>
      {error ? <small className="error">{error}</small> : ayuda ? <small className="ayuda">{ayuda}</small> : null}
    </div>
  )
}

interface SelectorProps extends SelectHTMLAttributes<HTMLSelectElement> {
  etiqueta: string
  opciones: { valor: string; texto: string; deshabilitada?: boolean }[]
  error?: string | null
  ayuda?: string | null
}

export function Selector({ etiqueta, opciones, error, ayuda, className, ...resto }: SelectorProps) {
  const id = useId()
  return (
    <div className={`campo ${error ? 'con-error' : ''} ${className ?? ''}`}>
      <label htmlFor={id}>{etiqueta}</label>
      <div className="entrada">
        <select id={id} {...resto}>
          {opciones.map(o => <option key={o.valor} value={o.valor} disabled={o.deshabilitada}>{o.texto}</option>)}
        </select>
      </div>
      {error ? <small className="error">{error}</small> : ayuda ? <small className="ayuda">{ayuda}</small> : null}
    </div>
  )
}

export function Modal({ titulo, children, alCerrar, pie }: { titulo: string; children: ReactNode; alCerrar: () => void; pie?: ReactNode }) {
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => { if (e.key === 'Escape') alCerrar() }
    window.addEventListener('keydown', tecla)
    return () => window.removeEventListener('keydown', tecla)
  }, [alCerrar])
  return (
    <div className="fondo-modal" onMouseDown={e => { if (e.target === e.currentTarget) alCerrar() }}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={titulo}>
        <h2>{titulo}</h2>
        <div className="modal-cuerpo">{children}</div>
        {pie && <div className="modal-pie">{pie}</div>}
      </div>
    </div>
  )
}

export function Vacio({ children }: { children: ReactNode }) {
  return <p className="vacio">{children}</p>
}

export function Cargando() {
  return <div className="cargando" aria-label="Cargando"><span /></div>
}

export function Pildora({ children, tono = 'jade' }: { children: ReactNode; tono?: 'jade' | 'rosa' | 'naranja' | 'azul' }) {
  return <span className={`pildora pildora-${tono}`}>{children}</span>
}
