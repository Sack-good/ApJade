import { useState } from 'react'
import { observarMovimientos } from '../datos/repositorio'
import type { Movimiento } from '../dominio/modelos'
import { useListo } from '../sesion'
import { Cargando, Vacio } from '../ui/Componentes'
import { useEnVivo } from '../ui/hooks'

const fmt = (d: Date) => d.toLocaleString('es-PE', { day: '2-digit', month: '2-digit', year: '2-digit', hour: '2-digit', minute: '2-digit' })

/** Historial de entradas, salidas, traslados, ventas y cambios, del más reciente al más antiguo. */
export default function Historial() {
  const { local } = useListo()
  const [todos, setTodos] = useState(false)
  const [movs, cargando] = useEnVivo<Movimiento[]>(observarMovimientos, [])
  const lista = todos ? movs : movs.filter(m => m.localId === local.id)
  return (
    <div>
      <div className="acciones">
        <div className="segmentos" role="group">
          <button className={!todos ? 'activo' : ''} onClick={() => setTodos(false)}>{local.nombre}</button>
          <button className={todos ? 'activo' : ''} onClick={() => setTodos(true)}>Todos los locales</button>
        </div>
      </div>
      {cargando ? <Cargando /> : lista.length === 0 ? <Vacio>Todavía no hay movimientos.</Vacio> : (
        <ul className="linea-tiempo">
          {lista.map(m => (
            <li key={m.id} className={m.direccion === 'ENTRADA' ? 'entrada' : 'salida'}>
              <span className="punto">{m.direccion === 'ENTRADA' ? '↓' : '↑'}</span>
              <div>
                <strong>{m.nombre} ({m.codigo})</strong>
                <small>{m.localNombre} · {m.tipo}{m.detalle ? ` · ${m.detalle}` : ''} · {m.usuario}</small>
              </div>
              <div className="derecha">
                <b>{m.direccion === 'ENTRADA' ? '+' : '−'}{m.cantidad}</b>
                <small>{fmt(m.fecha)}</small>
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
