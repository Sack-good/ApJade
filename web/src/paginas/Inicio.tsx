import { Link } from 'react-router-dom'
import { observarMovimientos, observarProductos, observarVentasDesde } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { puedeAutorizar, stockEn, type Movimiento, type Producto, type Venta } from '../dominio/modelos'
import { ReglasStock } from '../dominio/reglas'
import { useCarrito } from '../carrito'
import { useListo } from '../sesion'
import { inicioDelDia, useEnVivo } from '../ui/hooks'
import { Icono } from '../ui/Iconos'

/** Panel de inicio: lo vendido hoy en el local y accesos a cada módulo (se actualiza en vivo). */
export default function Inicio() {
  const { usuario, local } = useListo()
  const carrito = useCarrito()
  const hoy = inicioDelDia()
  const [productos] = useEnVivo<Producto[]>(observarProductos, [])
  const [ventas] = useEnVivo<Venta[]>((cb, err) => observarVentasDesde(hoy, cb, err), [], [])
  const [movs] = useEnVivo<Movimiento[]>((cb, err) => observarMovimientos(cb, err, 500), [])

  const delLocal = ventas.filter(v => v.localId === local.id)
  const vendido = delLocal.reduce((s, v) => s + v.total, 0)
  const unidades = productos.reduce((s, p) => s + stockEn(p, local.id), 0)
  const bajos = productos.filter(p => ReglasStock.esStockBajo(stockEn(p, local.id), p.stockMinimo)).length
  const movHoy = movs.filter(m => m.localId === local.id && m.fecha >= hoy).length

  return (
    <div className="inicio">
      <section className="cabecera-inicio">
        <p>Hola, <strong>{usuario.nombre.split(' ')[0]}</strong>. Estás en <strong>{local.nombre}</strong>.</p>
        <div className="indicadores">
          <div><small>Vendido hoy</small><strong>{Montos.soles(vendido)}</strong></div>
          <div><small>Comprobantes hoy</small><strong>{delLocal.length}</strong></div>
          <div><small>Movimientos hoy</small><strong>{movHoy}</strong></div>
        </div>
      </section>
      <div className="tarjetas">
        <Acceso a="/venta" tono="jade" icono="venta" numero={carrito.resumen.unidades} titulo="Nueva venta"
          sub={local.tipo === 'TIENDA' ? 'boleta o factura' : 'solo en tiendas'} deshabilitado={local.tipo !== 'TIENDA'} />
        <Acceso a="/ventas" tono="azul" icono="comprobante" numero={delLocal.length} titulo="Comprobantes" sub="emitidos hoy" />
        <Acceso a="/productos" tono="naranja" icono="producto" numero={productos.length} titulo="Productos" sub="con sus dos precios" />
        <Acceso a="/existencias" tono="jade" icono="existencias" numero={unidades} titulo="Existencias" sub={`unidades en ${local.nombre}`} />
        <Acceso a="/existencias?bajo=1" tono="rosa" icono="alerta" numero={bajos} titulo="Stock bajo" sub="por reponer" />
        {puedeAutorizar(usuario.rol) && <Acceso a="/movimientos" tono="azul" icono="movimientos" numero={movHoy} titulo="Entradas y salidas" sub="y traslados" />}
      </div>
    </div>
  )
}

function Acceso({ a, tono, icono, numero, titulo, sub, deshabilitado }: {
  a: string; tono: string; icono: string; numero: number; titulo: string; sub: string; deshabilitado?: boolean
}) {
  return (
    <Link to={a} onClick={e => { if (deshabilitado) e.preventDefault() }} className={`acceso acceso-${tono} ${deshabilitado ? 'apagado' : ''}`}
      aria-disabled={deshabilitado}>
      <span className="circulo"><Icono nombre={icono} tam={30} /></span>
      <span className="texto"><strong>{numero}</strong><span>{titulo}</span><small>{sub}</small></span>
    </Link>
  )
}
