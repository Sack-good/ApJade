import { Link } from 'react-router-dom'
import { observarCambios } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { METODOS_PAGO, type Cambio } from '../dominio/modelos'
import { Cargando, Vacio } from '../ui/Componentes'
import { useEnVivo } from '../ui/hooks'

/** Historial de cambios de producto con su sustento. */
export default function Cambios() {
  const [cambios, cargando] = useEnVivo<Cambio[]>(observarCambios, [])
  return (
    <div>
      <p className="nota">Para registrar un cambio, abre el comprobante en <Link to="/ventas">Comprobantes</Link> y toca
        “Registrar cambio”. No hay anulaciones ni devoluciones de dinero.</p>
      {cargando ? <Cargando /> : cambios.length === 0 ? <Vacio>Todavía no hay cambios.</Vacio> : (
        <div className="tabla-envoltura">
          <table className="tabla">
            <thead><tr><th>Cambio</th><th>Sustento</th><th>Comprobante</th><th className="num">Diferencia cobrada</th></tr></thead>
            <tbody>
              {cambios.map(c => (
                <tr key={c.id}>
                  <td><strong>{c.cantidad} × {c.devueltoNombre} → {c.entregadoNombre}</strong>
                    <small>{c.fecha.toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' })} · {c.localNombre} · {c.usuario}</small></td>
                  <td>{c.sustento}</td>
                  <td><Link to={`/comprobante/${c.ventaId}`}>{c.comprobante}</Link></td>
                  <td className="num">{c.diferencia > 0 ? <>{Montos.soles(c.diferencia)}<small>{c.metodoDiferencia ? METODOS_PAGO[c.metodoDiferencia] : ''}</small></> : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
