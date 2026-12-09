import QRCode from 'qrcode'
import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { observarVenta } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { admiteCambio, COMPROBANTES, DOCUMENTOS, METODOS_PAGO, type Empresa, type Venta } from '../dominio/modelos'
import { useListo } from '../sesion'
import { generarComprobante, textoQr } from '../sunat/comprobantePdf'
import { avisar } from '../ui/Aviso'
import { Cargando, Vacio } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'
import { Icono } from '../ui/Iconos'

/** Comprobante emitido: vista previa, PDF para descargar, imprimir o compartir, y acceso a cambios. */
export default function Comprobante() {
  const { id = '' } = useParams()
  const [params] = useSearchParams()
  const { empresa, local } = useListo()
  const [venta, cargando] = useEnVivo<Venta | null>((cb, err) => observarVenta(id, cb, err), null, [id])

  if (cargando) return <Cargando />
  if (!venta) return <Vacio>No se encontró el comprobante.</Vacio>

  async function pdf() {
    const doc = await generarComprobante(empresa, venta!)
    return new File([doc.output('blob')], `${venta!.numero}.pdf`, { type: 'application/pdf' })
  }
  async function descargar() {
    try {
      const f = await pdf()
      const url = URL.createObjectURL(f)
      const a = document.createElement('a')
      a.href = url; a.download = f.name; a.click()
      setTimeout(() => URL.revokeObjectURL(url), 5000)
    } catch (x) { avisar(mensajeError(x), 'error') }
  }
  async function imprimir() {
    try {
      const url = URL.createObjectURL(await pdf())
      window.open(url, '_blank')
    } catch (x) { avisar(mensajeError(x), 'error') }
  }
  async function compartir() {
    try {
      const f = await pdf()
      if (navigator.canShare?.({ files: [f] })) await navigator.share({ files: [f], title: f.name })
      else { avisar('Este equipo no permite compartir archivos; se descargará el PDF', 'info'); await descargar() }
    } catch (x) {
      if ((x as Error).name !== 'AbortError') avisar(mensajeError(x), 'error')
    }
  }

  const cambiables = venta.items.some(i => admiteCambio(i.origen) && i.cantidad > (venta.cambiados[i.productoId] ?? 0))
  return (
    <div className="comprobante-pagina">
      <div className="aviso-demo">Versión demo: este comprobante no se envía a SUNAT y no tiene valor tributario.</div>
      <div className="acciones">
        <button className="boton" onClick={() => void descargar()}><Icono nombre="descargar" /> Descargar PDF</button>
        <button className="boton-sec" onClick={() => void compartir()}><Icono nombre="compartir" /> Compartir</button>
        <button className="boton-sec" onClick={() => void imprimir()}><Icono nombre="imprimir" /> Imprimir</button>
        {cambiables && <Link className="boton-sec" to={`/cambio/${venta.id}`}><Icono nombre="cambio" /> Registrar cambio</Link>}
        {params.get('nuevo') && local.tipo === 'TIENDA' && <Link className="boton-sec" to="/venta"><Icono nombre="venta" /> Nueva venta</Link>}
      </div>
      <TicketHtml empresa={empresa} venta={venta} />
    </div>
  )
}

/** Vista previa del ticket en pantalla (el mismo contenido que el PDF). */
function TicketHtml({ empresa: e, venta: v }: { empresa: Empresa; venta: Venta }) {
  const [qr, setQr] = useState('')
  useEffect(() => { void QRCode.toDataURL(textoQr(e, v), { margin: 0, width: 220 }).then(setQr) }, [e, v])
  const tipo = COMPROBANTES[v.tipo].etiqueta.toUpperCase()
  const c = v.cliente
  return (
    <article className="ticket" aria-label={`${tipo} ${v.numero}`}>
      <div className="sello">SIN VALOR LEGAL</div>
      <header>
        <strong className="emisor">{e.nombreComercial || e.razonSocial}</strong>
        {e.nombreComercial && <div>{e.razonSocial}</div>}
        <div>{e.direccion}</div>
        {v.localDireccion && v.localDireccion !== e.direccion && <div>{v.localNombre}: {v.localDireccion}</div>}
        {e.telefono && <div>Telf. {e.telefono}</div>}
        <strong>RUC {e.ruc}</strong>
        <strong>{tipo}</strong>
        <strong className="numero">{v.numero}</strong>
      </header>
      <section>
        <b>ADQUIRENTE</b>
        {c.tipoDocumento === 'SIN_DOCUMENTO' ? <div>PÚBLICO EN GENERAL</div> : <>
          <div>{DOCUMENTOS[c.tipoDocumento].etiqueta}: {c.numeroDocumento}</div><div>{c.nombre}</div>{c.direccion && <div>{c.direccion}</div>}
        </>}
        <div className="mt"><b>FECHA EMISIÓN:</b> {v.fecha.toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' })}</div>
        <div><b>FECHA DE VENC:</b> {v.fecha.toLocaleDateString('es-PE')}</div>
        <div><b>MONEDA:</b> SOLES</div>
        <div><b>IGV:</b> 18.00 %</div>
        <div><b>FORMA DE PAGO:</b> CONTADO - {METODOS_PAGO[v.metodoPago].toUpperCase()}</div>
      </section>
      <table>
        <thead><tr><th>[ CANT. ] DESCRIPCIÓN</th><th>P/U</th><th>TOTAL</th></tr></thead>
        <tbody>
          {v.items.map(i => (
            <tr key={i.productoId}>
              <td><b>[ {i.cantidad} ]</b> {i.nombre} ({i.codigo}){i.origen === 'NACIONAL' ? ' *' : ''}
                {i.porMayor && <div className="desc">Precio por mayor</div>}</td>
              <td>{Montos.numero(i.precioUnitario)}</td>
              <td>{Montos.numero(i.precioUnitario * i.cantidad)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {v.ahorro > 0 && <small>Ahorro por precio por mayor: {Montos.soles(v.ahorro)}</small>}
      <dl>
        <dt>GRAVADA</dt><dd>S/</dd><dd>{Montos.numero(v.opGravada)}</dd>
        <dt>EXONERADA</dt><dd>S/</dd><dd>{Montos.numero(v.opExonerada)}</dd>
        <dt>IGV</dt><dd>S/</dd><dd>{Montos.numero(v.igv)}</dd>
        <dt className="grande">TOTAL</dt><dd className="grande">S/</dd><dd className="grande">{Montos.numero(v.total)}</dd>
      </dl>
      <div><b>IMPORTE EN LETRAS:</b> {Montos.enLetras(v.total)}</div>
      {v.metodoPago === 'EFECTIVO' && v.vuelto > 0 && <div><b>RECIBIDO:</b> {Montos.soles(v.montoRecibido)} · <b>VUELTO:</b> {Montos.soles(v.vuelto)}</div>}
      {v.numeroOperacion && <div><b>N.° OPERACIÓN:</b> {v.numeroOperacion}</div>}
      <div><b>VENDEDOR:</b> {v.vendedor}</div>
      {v.items.some(i => i.origen === 'NACIONAL') && <small>* Producto nacional, no gravado con IGV.</small>}
      <footer>
        <div>Representación impresa de la {tipo}.</div>
        <b>Resumen:</b>
        <div>Se genera al enviar el comprobante a SUNAT</div>
        {qr && <img src={qr} alt="Código QR del comprobante" width={110} height={110} />}
        <small>Cambios solo de peluches nacionales, con comprobante y sustento. No hay devolución de dinero.</small>
        <b>¡Gracias por su compra!</b>
      </footer>
    </article>
  )
}
