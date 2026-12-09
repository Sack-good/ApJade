import { useState } from 'react'
import { Link } from 'react-router-dom'
import { observarProductos, registrarMovimiento, registrarTraslado } from '../datos/repositorio'
import { stockEn, type Producto } from '../dominio/modelos'
import { ReglasStock } from '../dominio/reglas'
import { useListo } from '../sesion'
import { avisar } from '../ui/Aviso'
import { Campo, Selector } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'
import { BuscadorProducto } from '../ui/BuscadorProducto'

const TIPOS = {
  ENTRADA: ['Compra de importación', 'Compra local', 'Producción propia', 'Ajuste de inventario', 'Otro'],
  SALIDA: ['Producto dañado', 'Muestra o regalo', 'Ajuste de inventario', 'Venta de exportación', 'Otro']
}
type Modo = 'ENTRADA' | 'SALIDA' | 'TRASLADO'

/**
 * Entradas, salidas y traslados del local actual. Las ventas no se registran aquí sino en
 * "Nueva venta", que además emite el comprobante y descuenta el stock.
 */
export default function Movimientos() {
  const { usuario, local, locales } = useListo()
  const [productos] = useEnVivo<Producto[]>(observarProductos, [])
  const [modo, setModo] = useState<Modo>('ENTRADA')
  const [productoId, setProductoId] = useState('')
  const [cantidad, setCantidad] = useState('')
  const [tipo, setTipo] = useState(TIPOS.ENTRADA[0])
  const [detalle, setDetalle] = useState('')
  const destinos = locales.filter(l => l.id !== local.id)
  const [destinoId, setDestinoId] = useState(destinos[0]?.id ?? '')
  const [err, setErr] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)
  const producto = productos.find(p => p.id === productoId)

  function cambiarModo(m: Modo) {
    setModo(m); setErr({})
    if (m !== 'TRASLADO') setTipo(TIPOS[m][0])
  }

  async function registrar() {
    const e: Record<string, string> = {}
    const cant = Number(cantidad)
    if (!producto) e.producto = 'Elige un producto'
    if (!Number.isInteger(cant) || cant <= 0) e.cantidad = 'Ingresa una cantidad mayor que 0'
    setErr(e)
    if (Object.keys(e).length) return
    setOcupado(true)
    try {
      const destino = locales.find(l => l.id === destinoId)!
      const r = modo === 'TRASLADO'
        ? await registrarTraslado(producto!.id, local, destino, cant, usuario)
        : await registrarMovimiento(producto!.id, local, modo, cant, tipo, detalle.trim() || null, usuario)
      const queda = stockEn(r, local.id)
      avisar(ReglasStock.esStockBajo(queda, r.stockMinimo)
        ? `Atención: ${r.nombre} quedó con stock bajo (${queda})` : `Registrado. Stock de ${r.nombre} en ${local.nombre}: ${queda}`,
        ReglasStock.esStockBajo(queda, r.stockMinimo) ? 'info' : 'ok')
      setCantidad(''); setDetalle('')
    } catch (x) {
      setErr({ cantidad: mensajeError(x) })
    } finally {
      setOcupado(false)
    }
  }

  return (
    <div className="formulario">
      <div className="segmentos grande" role="tablist">
        {(['ENTRADA', 'SALIDA', 'TRASLADO'] as Modo[]).map(m => (
          <button key={m} role="tab" aria-selected={modo === m} className={modo === m ? 'activo' : ''} onClick={() => cambiarModo(m)}>
            {m === 'ENTRADA' ? 'Entrada' : m === 'SALIDA' ? 'Salida' : 'Traslado'}
          </button>
        ))}
      </div>
      <p className="ayuda">
        {modo === 'TRASLADO' ? `Mueve unidades desde ${local.nombre} hacia otra tienda o almacén.`
          : `Se registra en ${local.nombre}. Las ventas se hacen en `}{modo !== 'TRASLADO' && <Link to="/venta">Nueva venta</Link>}
      </p>
      <BuscadorProducto productos={productos} localId={local.id} valor={productoId} alElegir={setProductoId} error={err.producto} />
      {producto && <p className="ayuda">Stock en {local.nombre}: <b>{stockEn(producto, local.id)}</b> · mínimo {producto.stockMinimo}</p>}
      <div className="fila">
        <Campo etiqueta="Cantidad" inputMode="numeric" value={cantidad} onChange={e => setCantidad(e.target.value)} error={err.cantidad} />
        {modo === 'TRASLADO'
          ? <Selector etiqueta="Hacia" value={destinoId} onChange={e => setDestinoId(e.target.value)}
              opciones={destinos.map(l => ({ valor: l.id, texto: l.nombre }))} />
          : <Selector etiqueta="Tipo" value={tipo} onChange={e => setTipo(e.target.value)} opciones={TIPOS[modo].map(t => ({ valor: t, texto: t }))} />}
      </div>
      {modo !== 'TRASLADO' && (
        <Campo etiqueta={modo === 'ENTRADA' ? 'Procedencia (opcional)' : 'Destino o motivo (opcional)'} value={detalle}
          onChange={e => setDetalle(e.target.value)} ayuda={modo === 'ENTRADA' ? 'Ej.: proveedor o ciudad de origen' : 'Ej.: costura rota'} />
      )}
      <button className={`boton ${modo === 'ENTRADA' ? 'boton-jade' : ''}`} disabled={ocupado} onClick={() => void registrar()}>
        {ocupado ? 'Registrando…' : modo === 'ENTRADA' ? 'Registrar entrada' : modo === 'SALIDA' ? 'Registrar salida' : 'Registrar traslado'}
      </button>
    </div>
  )
}
