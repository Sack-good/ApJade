import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useCarrito } from '../carrito'
import { observarProductos, registrarVenta } from '../datos/repositorio'
import { Documentos, Montos } from '../dominio/documentos'
import {
  CLIENTES_VARIOS, DOCUMENTOS, METODOS_PAGO, pideOperacion, stockEn,
  type Cliente, type MetodoPago, type Producto, type TipoComprobante, type TipoDocumento
} from '../dominio/modelos'
import { ReglasVenta } from '../dominio/reglas'
import { useListo } from '../sesion'
import { avisar } from '../ui/Aviso'
import { BuscadorProducto } from '../ui/BuscadorProducto'
import { Campo, Pildora, Selector, Vacio } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'
import { Icono } from '../ui/Iconos'

/**
 * Punto de venta. La app aplica sola las reglas: con 3 o más unidades del mismo precio (surtidas)
 * esos peluches pasan a precio por mayor, sin autorización de nadie; los nacionales no llevan IGV
 * y solo van con boleta.
 */
export default function Venta() {
  const { usuario, local } = useListo()
  const carrito = useCarrito()
  const navegar = useNavigate()
  const [productos] = useEnVivo<Producto[]>(observarProductos, [])

  const [productoId, setProductoId] = useState('')
  const [cantidad, setCantidad] = useState('1')

  const [tipo, setTipo] = useState<TipoComprobante>('BOLETA')
  const [tipoDoc, setTipoDoc] = useState<TipoDocumento>('SIN_DOCUMENTO')
  const [numDoc, setNumDoc] = useState('')
  const [nombre, setNombre] = useState('')
  const [direccion, setDireccion] = useState('')
  const [metodo, setMetodo] = useState<MetodoPago>('EFECTIVO')
  const [recibido, setRecibido] = useState('')
  const [operacion, setOperacion] = useState('')
  const [err, setErr] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)

  const r = carrito.resumen
  const enCarrito = (id: string) => carrito.lineas.find(l => l.productoId === id)?.cantidad ?? 0
  const facturaPosible = r.puedeFactura
  const tipoEfectivo: TipoComprobante = tipo === 'FACTURA' && !facturaPosible ? 'BOLETA' : tipo
  const docsPermitidos: TipoDocumento[] = tipoEfectivo === 'FACTURA' ? ['RUC'] : ['SIN_DOCUMENTO', 'DNI', 'RUC']
  const tipoDocEfectivo = docsPermitidos.includes(tipoDoc) ? tipoDoc : docsPermitidos[0]
  const recibidoCent = Montos.leer(recibido)
  const vuelto = recibidoCent === null ? null : ReglasVenta.vuelto(r.total, recibidoCent)

  if (local.tipo !== 'TIENDA') {
    return <Vacio>Las ventas se hacen desde una tienda. Cambia el local arriba a la derecha.</Vacio>
  }

  function agregar() {
    const p = productos.find(x => x.id === productoId)
    const cant = Number(cantidad)
    if (!p) return setErr({ producto: 'Elige un producto' })
    if (!Number.isInteger(cant) || cant <= 0) return setErr({ cantidad: 'Cantidad no válida' })
    const disponible = stockEn(p, local.id) - enCarrito(p.id)
    if (cant > disponible) return setErr({ cantidad: `Solo quedan ${Math.max(disponible, 0)} en ${local.nombre}` })
    setErr({})
    carrito.agregar(p, cant)
    setProductoId(''); setCantidad('1')
  }

  function mas(id: string, actual: number) {
    const p = productos.find(x => x.id === id)
    if (p && actual + 1 > stockEn(p, local.id)) return avisar(`Solo hay ${stockEn(p, local.id)} en ${local.nombre}`, 'error')
    carrito.cambiarCantidad(id, actual + 1)
  }

  async function emitir() {
    const e: Record<string, string> = {}
    const cliente: Cliente = tipoDocEfectivo === 'SIN_DOCUMENTO' ? CLIENTES_VARIOS : {
      tipoDocumento: tipoDocEfectivo, numeroDocumento: numDoc.trim(), nombre: nombre.trim().toUpperCase(), direccion: direccion.trim()
    }
    const errorCliente = ReglasVenta.validarCliente(tipoEfectivo, cliente, r.total)
    if (errorCliente) {
      if (/DNI|RUC/.test(errorCliente) && tipoDocEfectivo !== 'SIN_DOCUMENTO') e.numDoc = errorCliente
      else if (/dirección/.test(errorCliente)) e.direccion = errorCliente
      else if (/700/.test(errorCliente)) e.tipoDoc = errorCliente
      else e.nombre = errorCliente
    }
    if (metodo === 'EFECTIVO' && (recibidoCent === null || vuelto === null)) e.recibido = 'El monto recibido no alcanza'
    if (pideOperacion(metodo) && !operacion.trim()) e.operacion = 'Escribe el número de operación'
    setErr(e)
    if (Object.keys(e).length) return
    setOcupado(true)
    try {
      const id = await registrarVenta(tipoEfectivo, cliente, carrito.lineas,
        { metodo, recibido: metodo === 'EFECTIVO' ? recibidoCent! : r.total, numeroOperacion: operacion.trim() || null },
        local, usuario)
      carrito.vaciar()
      navegar(`/comprobante/${id}?nuevo=1`)
    } catch (x) {
      avisar(mensajeError(x), 'error')
    } finally {
      setOcupado(false)
    }
  }

  return (
    <div className="venta">
      <section className="carrito">
        <div className="agregar">
          <BuscadorProducto productos={productos} localId={local.id} valor={productoId} soloConStock
            alElegir={id => { setProductoId(id); setErr({}) }} error={err.producto} etiqueta="Agregar producto" />
          <Campo etiqueta="Cant." className="corto" inputMode="numeric" value={cantidad} onChange={e => setCantidad(e.target.value)}
            onKeyDown={e => { if (e.key === 'Enter') agregar() }} error={err.cantidad} />
          <button className="boton redondo" aria-label="Agregar al carrito" onClick={agregar}><Icono nombre="mas" /></button>
        </div>

        {r.items.length === 0 ? <Vacio>El carrito está vacío. Busca un peluche para empezar.</Vacio> : (
          <ul className="lineas">
            {r.items.map(it => {
              const l = it.linea
              const esMayor = it.porMayor && l.precioMayor !== l.precioUnidad
              return (
                <li key={l.productoId} className="linea">
                  <div className="info">
                    <strong>{l.nombre}</strong>
                    <small>{l.codigo} · {l.origen === 'NACIONAL' ? 'Nacional (sin IGV)' : 'Importado'}</small>
                    <small>{l.cantidad} × {Montos.soles(it.precioAplicado)} {esMayor ? <Pildora tono="jade">por mayor</Pildora> : 'por unidad'}</small>
                    {!it.porMayor && <small className="desc">{it.faltanParaMayor === 1 ? 'Falta 1' : `Faltan ${it.faltanParaMayor}`} de {Montos.soles(l.precioUnidad)} (surtidos) para precio por mayor ({Montos.soles(l.precioMayor)})</small>}
                  </div>
                  <div className="importe">{Montos.soles(it.importe)}</div>
                  <div className="controles">
                    <button className="boton-icono" aria-label={`Quitar una unidad de ${l.nombre}`} onClick={() => carrito.cambiarCantidad(l.productoId, l.cantidad - 1)}><Icono nombre="menos" /></button>
                    <b aria-label="Cantidad">{l.cantidad}</b>
                    <button className="boton-icono" aria-label={`Agregar una unidad de ${l.nombre}`} onClick={() => mas(l.productoId, l.cantidad)}><Icono nombre="mas" /></button>
                    <button className="boton-texto peligro" onClick={() => carrito.quitar(l.productoId)}>Quitar</button>
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </section>

      <section className="cobro">
        <div className="resumen">
          <div className="unidades">
            <span>{r.unidades} {r.unidades === 1 ? 'unidad' : 'unidades'}</span>
            {r.items.length > 0 && (r.porMayor ? <Pildora tono="jade">Precio por mayor</Pildora>
              : <Pildora tono="rosa">Por mayor desde 3 del mismo precio</Pildora>)}
          </div>
          <dl>
            {r.ahorro > 0 && <><dt>Ahorro por mayor</dt><dd>−{Montos.soles(r.ahorro)}</dd></>}
            <dt>Op. gravada</dt><dd>{Montos.soles(r.opGravada)}</dd>
            <dt>IGV (18 %)</dt><dd>{Montos.soles(r.igv)}</dd>
            {r.opExonerada > 0 && <><dt>Op. exonerada</dt><dd>{Montos.soles(r.opExonerada)}</dd></>}
          </dl>
          <div className="total"><span>Total</span><strong>{Montos.soles(r.total)}</strong></div>
        </div>

        <h3>Comprobante</h3>
        <div className="segmentos grande" role="group" aria-label="Tipo de comprobante">
          <button className={tipoEfectivo === 'BOLETA' ? 'activo' : ''} onClick={() => setTipo('BOLETA')}>Boleta</button>
          <button className={tipoEfectivo === 'FACTURA' ? 'activo' : ''} disabled={!facturaPosible} onClick={() => setTipo('FACTURA')}>Factura</button>
        </div>
        {!facturaPosible && r.items.length > 0 && <small className="ayuda alerta">Hay peluches nacionales: esta venta solo puede ir con boleta.</small>}

        <h3>Cliente</h3>
        <Selector etiqueta="Documento" value={tipoDocEfectivo} onChange={e => setTipoDoc(e.target.value as TipoDocumento)} error={err.tipoDoc}
          opciones={docsPermitidos.map(d => ({ valor: d, texto: DOCUMENTOS[d].etiqueta }))}
          ayuda={tipoDocEfectivo === 'SIN_DOCUMENTO' && r.total >= ReglasVenta.TOPE_BOLETA_SIN_DOCUMENTO ? 'Desde S/ 700 se necesita DNI o RUC' : null} />
        {tipoDocEfectivo !== 'SIN_DOCUMENTO' && (
          <>
            <Campo etiqueta={DOCUMENTOS[tipoDocEfectivo].etiqueta} inputMode="numeric" maxLength={tipoDocEfectivo === 'RUC' ? 11 : 8}
              value={numDoc} onChange={e => setNumDoc(e.target.value.replace(/\D/g, ''))} error={err.numDoc}
              ayuda={tipoDocEfectivo === 'RUC' && numDoc.length === 11 && !Documentos.esRucValido(numDoc) ? 'Revisa el RUC: el dígito verificador no coincide' : null} />
            <Campo etiqueta={tipoDocEfectivo === 'RUC' ? 'Razón social' : 'Nombre del cliente'} value={nombre} onChange={e => setNombre(e.target.value)} error={err.nombre} />
            <Campo etiqueta={tipoEfectivo === 'FACTURA' ? 'Dirección fiscal' : 'Dirección (opcional)'} value={direccion}
              onChange={e => setDireccion(e.target.value)} error={err.direccion} />
          </>
        )}

        <h3>Pago al contado</h3>
        <div className="segmentos pago" role="group" aria-label="Forma de pago">
          {(Object.keys(METODOS_PAGO) as MetodoPago[]).map(m => (
            <button key={m} className={metodo === m ? 'activo' : ''} onClick={() => setMetodo(m)}>{METODOS_PAGO[m]}</button>
          ))}
        </div>
        {metodo === 'EFECTIVO' ? (
          <>
            <Campo etiqueta="Monto recibido" prefijo="S/" inputMode="decimal" value={recibido} onChange={e => setRecibido(e.target.value)} error={err.recibido} />
            {recibidoCent !== null && <p className={`vuelto ${vuelto === null ? 'falta' : ''}`}>
              {vuelto === null ? `Faltan ${Montos.soles(r.total - recibidoCent)}` : `Vuelto: ${Montos.soles(vuelto)}`}</p>}
          </>
        ) : (
          <Campo etiqueta="N.° de operación" value={operacion} onChange={e => setOperacion(e.target.value)} error={err.operacion}
            ayuda={`Del ${METODOS_PAGO[metodo]}, como sustento del pago`} />
        )}
        <button className="boton" disabled={ocupado || r.items.length === 0} onClick={() => void emitir()}>
          {ocupado ? 'Emitiendo…' : `Emitir ${tipoEfectivo === 'BOLETA' ? 'boleta' : 'factura'} · ${Montos.soles(r.total)}`}
        </button>
        {r.items.length > 0 && <button className="boton-texto" onClick={() => { if (confirm('¿Vaciar el carrito?')) carrito.vaciar() }}>Vaciar carrito</button>}
      </section>

    </div>
  )
}
