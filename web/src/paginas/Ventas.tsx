import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { observarVentas } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { DOCUMENTOS, puedeAutorizar, METODOS_PAGO, type Venta } from '../dominio/modelos'
import { useListo } from '../sesion'
import { Cargando, Pildora, Vacio } from '../ui/Componentes'
import { inicioDelDia, useEnVivo } from '../ui/hooks'

const fmt = (d: Date) => d.toLocaleString('es-PE', { day: '2-digit', month: '2-digit', year: '2-digit', hour: '2-digit', minute: '2-digit' })

/** Comprobantes emitidos (boletas y facturas). Las ventas no se anulan. */
export default function Ventas() {
  const { local, usuario } = useListo()
  const verTodos = puedeAutorizar(usuario.rol)
  const navegar = useNavigate()
  const [todos, setTodos] = useState(false)
  const [texto, setTexto] = useState('')
  const [ventas, cargando] = useEnVivo<Venta[]>(observarVentas, [])
  const hoy = inicioDelDia()
  const lista = ventas
    .filter(v => todos || v.localId === local.id)
    .filter(v => !texto || `${v.numero} ${v.cliente.nombre} ${v.cliente.numeroDocumento} ${v.vendedor}`.toLowerCase().includes(texto.toLowerCase()))
  const deHoy = lista.filter(v => v.fecha >= hoy)

  return (
    <div>
      <div className="resumen-dia">Hoy: <strong>{Montos.soles(deHoy.reduce((s, v) => s + v.total, 0))}</strong> en {deHoy.length} comprobantes
        {' '}({todos ? 'todos los locales' : local.nombre})</div>
      <div className="acciones">
        <input className="buscador" placeholder="Buscar por número, cliente, DNI/RUC o vendedor" value={texto} onChange={e => setTexto(e.target.value)} />
        {verTodos && <div className="segmentos" role="group">
          <button className={!todos ? 'activo' : ''} onClick={() => setTodos(false)}>{local.nombre}</button>
          <button className={todos ? 'activo' : ''} onClick={() => setTodos(true)}>Todos</button>
        </div>}
      </div>
      {cargando ? <Cargando /> : lista.length === 0 ? <Vacio>Todavía no hay comprobantes.</Vacio> : (
        <div className="tabla-envoltura">
          <table className="tabla">
            <thead><tr><th>Comprobante</th><th>Cliente</th><th>Fecha</th><th>Pago</th><th className="num">Total</th></tr></thead>
            <tbody>
              {lista.map(v => {
                const cambios = Object.values(v.cambiados).reduce((a, b) => a + b, 0)
                return (
                  <tr key={v.id} className="clicable" onClick={() => navegar(`/comprobante/${v.id}`)}>
                    <td><strong>{v.numero}</strong><small>{v.tipo === 'FACTURA' ? 'Factura' : 'Boleta'} · {v.localNombre}</small>
                      {cambios > 0 && <Pildora tono="naranja">{cambios} cambiado(s)</Pildora>}</td>
                    <td>{v.cliente.tipoDocumento === 'SIN_DOCUMENTO' ? 'Público en general'
                      : <>{v.cliente.nombre}<small>{DOCUMENTOS[v.cliente.tipoDocumento].etiqueta} {v.cliente.numeroDocumento}</small></>}</td>
                    <td>{fmt(v.fecha)}<small>{v.vendedor}</small></td>
                    <td>{METODOS_PAGO[v.metodoPago]}</td>
                    <td className="num"><strong>{Montos.soles(v.total)}</strong></td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
