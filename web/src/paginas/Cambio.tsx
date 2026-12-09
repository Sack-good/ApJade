import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { observarProductos, observarVenta, registrarCambio } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { admiteCambio, METODOS_PAGO, type MetodoPago, type Producto, type Venta } from '../dominio/modelos'
import { ReglasCambio } from '../dominio/reglas'
import { useListo } from '../sesion'
import { avisar } from '../ui/Aviso'
import { BuscadorProducto } from '../ui/BuscadorProducto'
import { Campo, Cargando, Selector, Vacio } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'

/**
 * Cambio de producto con sustento, solo para peluches nacionales. No se anulan ventas ni se
 * devuelve dinero: el cliente entrega lo que compró y se lleva otro peluche nacional.
 */
export default function Cambio() {
  const { id = '' } = useParams()
  const navegar = useNavigate()
  const { usuario, local } = useListo()
  const [venta, cargando] = useEnVivo<Venta | null>((cb, err) => observarVenta(id, cb, err), null, [id])
  const [productos] = useEnVivo<Producto[]>(observarProductos, [])
  const [devueltoId, setDevueltoId] = useState('')
  const [cantidad, setCantidad] = useState('1')
  const [nuevoId, setNuevoId] = useState('')
  const [metodo, setMetodo] = useState<MetodoPago>('EFECTIVO')
  const [sustento, setSustento] = useState('')
  const [err, setErr] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)

  if (cargando) return <Cargando />
  if (!venta) return <Vacio>No se encontró la venta.</Vacio>

  const nacionales = productos.filter(p => admiteCambio(p.origen))
  const disponibles = venta.items.filter(i => admiteCambio(i.origen)).map(i => ({ item: i, quedan: i.cantidad - (venta.cambiados[i.productoId] ?? 0) })).filter(x => x.quedan > 0)
  const elegido = disponibles.find(x => x.item.productoId === devueltoId) ?? disponibles[0]
  const nuevo = productos.find(p => p.id === nuevoId)
  const cant = Number(cantidad)
  const diferencia = elegido && nuevo && cant > 0
    ? ReglasCambio.diferencia(ReglasCambio.pagadoPorUnidad(elegido.item.importe, elegido.item.cantidad),
        elegido.item.porMayor ? nuevo.precioMayor : nuevo.precioUnidad, cant)
    : 0

  async function registrar() {
    if (!elegido) return
    const e: Record<string, string> = {}
    if (!nuevo) e.nuevo = 'Elige el producto que se lleva'
    const error = ReglasCambio.validar(cant, elegido.quedan, sustento, elegido.item.origen, nuevo?.origen ?? 'NACIONAL')
    if (error) (/sustento/.test(error) ? (e.sustento = error) : /nacional|importado/i.test(error) ? (e.nuevo = error) : (e.cantidad = error))
    setErr(e)
    if (Object.keys(e).length) return
    setOcupado(true)
    try {
      const cobrado = await registrarCambio(venta!, elegido.item, cant, nuevo!.id, sustento, diferencia > 0 ? metodo : null, local, usuario)
      avisar(cobrado > 0 ? `Cambio registrado. Cobrar diferencia: ${Montos.soles(cobrado)}` : 'Cambio registrado')
      navegar(`/comprobante/${venta!.id}`)
    } catch (x) {
      avisar(mensajeError(x), 'error')
    } finally {
      setOcupado(false)
    }
  }

  if (!venta.items.some(i => admiteCambio(i.origen))) return <Vacio>{venta.numero} solo tiene peluches importados: no admiten cambio.</Vacio>
  if (!elegido) return <Vacio>Todos los productos de {venta.numero} ya fueron cambiados.</Vacio>
  return (
    <div className="formulario">
      <h2>Cambio sobre {venta.numero}</h2>
      <p className="nota">Solo los peluches nacionales admiten cambio, y por otro nacional, con sustento. No se devuelve dinero ni se anula la venta.
        Si el nuevo cuesta más, el cliente paga la diferencia; si cuesta menos, la diferencia no se devuelve.</p>
      <Selector etiqueta="Producto que devuelve" value={elegido.item.productoId} onChange={e => setDevueltoId(e.target.value)}
        opciones={disponibles.map(x => ({ valor: x.item.productoId,
          texto: `${x.item.nombre} · pagó ${Montos.soles(ReglasCambio.pagadoPorUnidad(x.item.importe, x.item.cantidad))} c/u · quedan ${x.quedan}` }))} />
      <Campo etiqueta="Cantidad" inputMode="numeric" value={cantidad} onChange={e => setCantidad(e.target.value)} error={err.cantidad} />
      <BuscadorProducto productos={nacionales} localId={local.id} valor={nuevoId} alElegir={setNuevoId} soloConStock
        etiqueta="Producto que se lleva" error={err.nuevo} />
      {nuevo && (
        <p className={`vuelto ${diferencia > 0 ? 'falta' : ''}`}>
          {diferencia > 0 ? `El cliente paga la diferencia: ${Montos.soles(diferencia)}`
            : diferencia < 0 ? `El nuevo cuesta ${Montos.soles(-diferencia)} menos; esa diferencia no se devuelve`
            : 'Mismo precio: no hay diferencia'}
        </p>
      )}
      {diferencia > 0 && (
        <Selector etiqueta="Cómo paga la diferencia" value={metodo} onChange={e => setMetodo(e.target.value as MetodoPago)}
          opciones={(Object.keys(METODOS_PAGO) as MetodoPago[]).map(m => ({ valor: m, texto: METODOS_PAGO[m] }))} />
      )}
      <div className={`campo ${err.sustento ? 'con-error' : ''}`}>
        <label htmlFor="sustento">Sustento del cambio</label>
        <div className="entrada"><textarea id="sustento" rows={3} placeholder="Ej.: costura abierta en el brazo, verificado por el encargado"
          value={sustento} onChange={e => setSustento(e.target.value)} /></div>
        {err.sustento && <small className="error">{err.sustento}</small>}
      </div>
      <button className="boton" disabled={ocupado} onClick={() => void registrar()}>{ocupado ? 'Registrando…' : 'Registrar cambio'}</button>
    </div>
  )
}
