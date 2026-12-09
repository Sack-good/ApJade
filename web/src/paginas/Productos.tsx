import { useState } from 'react'
import { CATALOGO_EJEMPLO, cargarEjemplo } from '../datos/ejemplo'
import { actualizarProducto, crearProducto, eliminarProducto, existeCodigo, observarProductos } from '../datos/repositorio'
import { Montos } from '../dominio/documentos'
import { ORIGENES, puedeAutorizar, stockEn, stockTotal, type Origen, type Producto } from '../dominio/modelos'
import { ReglasStock } from '../dominio/reglas'
import { useListo } from '../sesion'
import { avisar } from '../ui/Aviso'
import { Campo, Cargando, Modal, Pildora, Selector, Vacio } from '../ui/Componentes'
import { mensajeError } from '../ui/errores'
import { useEnVivo } from '../ui/hooks'
import { Icono } from '../ui/Iconos'

/** Catálogo con precio por unidad, precio por mayor, origen y stock por local. */
export default function Productos() {
  const { usuario, local, locales } = useListo()
  const [productos, cargando] = useEnVivo<Producto[]>(observarProductos, [])
  const [cargandoEjemplo, setCargandoEjemplo] = useState(false)

  async function ejemplo() {
    setCargandoEjemplo(true)
    try { await cargarEjemplo(locales, usuario); avisar(`Se cargaron ${CATALOGO_EJEMPLO.length} peluches de ejemplo`) }
    catch (x) { avisar(mensajeError(x), 'error') }
    finally { setCargandoEjemplo(false) }
  }
  const [editando, setEditando] = useState<Producto | 'nuevo' | null>(null)
  const [texto, setTexto] = useState('')
  const puedeEditar = puedeAutorizar(usuario.rol)
  const lista = productos.filter(p => !texto || `${p.nombre} ${p.codigo} ${p.modelo}`.toLowerCase().includes(texto.toLowerCase()))

  return (
    <div>
      <div className="acciones">
        <input className="buscador" placeholder="Buscar por nombre, código o modelo" value={texto} onChange={e => setTexto(e.target.value)} />
        {puedeEditar && <button className="boton" onClick={() => setEditando('nuevo')}><Icono nombre="mas" /> Registrar producto</button>}
      </div>
      {cargando ? <Cargando /> : lista.length === 0 ? (
        <Vacio>Aún no hay productos.{puedeEditar && productos.length === 0 && <><br /><br />
          <button className="boton-sec" disabled={cargandoEjemplo} onClick={() => void ejemplo()}>
            {cargandoEjemplo ? 'Cargando…' : 'Cargar catálogo de ejemplo para la demo'}</button></>}</Vacio>
      ) : (
        <div className="tabla-envoltura">
          <table className="tabla">
            <thead><tr>
              <th>Producto</th><th>Origen</th><th className="num">Precio unidad</th><th className="num">Precio por mayor</th>
              <th className="num">Stock aquí</th><th className="num">Total</th>
            </tr></thead>
            <tbody>
              {lista.map(p => (
                <tr key={p.id} onClick={() => setEditando(p)} className="clicable">
                  <td><strong>{p.nombre}</strong><small>{p.codigo} · {p.modelo} · {p.tamano}</small></td>
                  <td>{p.origen === 'IMPORTADO' ? <Pildora tono="azul">Importado</Pildora> : <Pildora tono="naranja">Nacional</Pildora>}</td>
                  <td className="num">{Montos.soles(p.precioUnidad)}</td>
                  <td className="num">{Montos.soles(p.precioMayor)}</td>
                  <td className={`num ${ReglasStock.esStockBajo(stockEn(p, local.id), p.stockMinimo) ? 'alerta' : ''}`}>{stockEn(p, local.id)}</td>
                  <td className="num">{stockTotal(p)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {editando && <FormProducto producto={editando === 'nuevo' ? null : editando} soloLectura={!puedeEditar}
        alCerrar={() => setEditando(null)} />}
    </div>
  )
}

function FormProducto({ producto, soloLectura, alCerrar }: { producto: Producto | null; soloLectura: boolean; alCerrar: () => void }) {
  const { usuario, locales } = useListo()
  const [f, setF] = useState({
    nombre: producto?.nombre ?? '', codigo: producto?.codigo ?? '', modelo: producto?.modelo ?? '', tamano: producto?.tamano ?? '',
    origen: (producto?.origen ?? 'IMPORTADO') as Origen,
    precioUnidad: producto ? Montos.editable(producto.precioUnidad) : '', precioMayor: producto ? Montos.editable(producto.precioMayor) : '',
    stockMinimo: String(producto?.stockMinimo ?? 5)
  })
  const [iniciales, setIniciales] = useState<Record<string, string>>({})
  const [err, setErr] = useState<Record<string, string>>({})
  const [ocupado, setOcupado] = useState(false)
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value })

  async function guardar() {
    const e: Record<string, string> = {}
    for (const k of ['nombre', 'codigo', 'modelo', 'tamano'] as const) if (!f[k].trim()) e[k] = 'Obligatorio'
    const unidad = Montos.leer(f.precioUnidad)
    const mayor = Montos.leer(f.precioMayor)
    const minimo = Number(f.stockMinimo)
    if (!unidad) e.precioUnidad = 'Precio no válido'
    if (!mayor) e.precioMayor = 'Precio no válido'
    if (unidad && mayor && mayor > unidad) e.precioMayor = 'No puede ser mayor que el precio por unidad'
    if (!Number.isInteger(minimo) || minimo < 0) e.stockMinimo = 'Número entero'
    const stock: Record<string, number> = {}
    for (const l of locales) {
      const v = iniciales[l.id] ?? ''
      if (v && (!/^\d+$/.test(v))) e['ini' + l.id] = 'Número entero'
      else if (v) stock[l.id] = Number(v)
    }
    setErr(e)
    if (Object.keys(e).length) return
    setOcupado(true)
    try {
      const codigo = f.codigo.trim().toUpperCase()
      if (await existeCodigo(codigo, producto?.id)) { setErr({ codigo: 'Ya existe un producto con ese código' }); return }
      const datos = {
        nombre: f.nombre.trim(), codigo, modelo: f.modelo.trim(), tamano: f.tamano.trim(), origen: f.origen,
        precioUnidad: unidad!, precioMayor: mayor!, stockMinimo: minimo
      }
      if (producto) await actualizarProducto({ ...producto, ...datos })
      else await crearProducto({ ...datos, stock }, locales, usuario)
      avisar('Producto guardado')
      alCerrar()
    } catch (x) {
      avisar(mensajeError(x), 'error')
    } finally {
      setOcupado(false)
    }
  }

  async function eliminar() {
    if (!producto || !confirm(`¿Eliminar ${producto.nombre}? Las ventas ya emitidas no cambian.`)) return
    try { await eliminarProducto(producto.id); avisar('Producto eliminado'); alCerrar() } catch (x) { avisar(mensajeError(x), 'error') }
  }

  return (
    <Modal titulo={producto ? (soloLectura ? producto.nombre : 'Editar producto') : 'Registrar producto'} alCerrar={alCerrar}
      pie={soloLectura ? <button className="boton" onClick={alCerrar}>Cerrar</button> : <>
        {producto && <button className="boton-texto peligro" onClick={() => void eliminar()}>Eliminar</button>}
        <button className="boton-texto" onClick={alCerrar}>Cancelar</button>
        <button className="boton" disabled={ocupado} onClick={() => void guardar()}>{ocupado ? 'Guardando…' : 'Guardar'}</button>
      </>}>
      <fieldset disabled={soloLectura}>
        <Campo etiqueta="Nombre del producto" value={f.nombre} onChange={set('nombre')} error={err.nombre} />
        <div className="fila">
          <Campo etiqueta="Código" placeholder="PEL-001" value={f.codigo} onChange={set('codigo')} error={err.codigo} />
          <Selector etiqueta="Origen" value={f.origen} onChange={set('origen')}
            opciones={(Object.keys(ORIGENES) as Origen[]).map(o => ({ valor: o, texto: ORIGENES[o] }))} />
        </div>
        <div className="fila">
          <Campo etiqueta="Modelo" list="modelos" value={f.modelo} onChange={set('modelo')} error={err.modelo} />
          <Campo etiqueta="Tamaño" list="tamanos" value={f.tamano} onChange={set('tamano')} error={err.tamano} />
        </div>
        <datalist id="modelos">{['Oso', 'Conejo', 'Panda', 'Unicornio', 'Perro', 'Gato', 'Dinosaurio', 'Personaje'].map(m => <option key={m} value={m} />)}</datalist>
        <datalist id="tamanos">{['10 cm', '15 cm', '20 cm', '25 cm', '30 cm', '40 cm', '50 cm', '70 cm', '100 cm'].map(m => <option key={m} value={m} />)}</datalist>
        <div className="fila">
          <Campo etiqueta="Precio por unidad" prefijo="S/" inputMode="decimal" value={f.precioUnidad} onChange={set('precioUnidad')} error={err.precioUnidad} />
          <Campo etiqueta="Precio por mayor (3+ u.)" prefijo="S/" inputMode="decimal" value={f.precioMayor} onChange={set('precioMayor')} error={err.precioMayor} />
        </div>
        <Campo etiqueta="Stock mínimo (alerta)" inputMode="numeric" value={f.stockMinimo} onChange={set('stockMinimo')} error={err.stockMinimo}
          ayuda="Cuando el stock de un local llegue a este número se marca como stock bajo" />
        {producto ? (
          <div className="detalle-stock">
            <strong>Stock por local</strong>
            {locales.map(l => <span key={l.id}>{l.nombre}: <b>{stockEn(producto, l.id)}</b></span>)}
            <small className="ayuda">El stock cambia con entradas, salidas, traslados, ventas y cambios.</small>
          </div>
        ) : (
          <>
            <h3>Cantidad inicial por local</h3>
            <div className="fila cuatro">
              {locales.map(l => (
                <Campo key={l.id} etiqueta={l.nombre} inputMode="numeric" placeholder="0" value={iniciales[l.id] ?? ''}
                  onChange={e => setIniciales({ ...iniciales, [l.id]: e.target.value })} error={err['ini' + l.id]} />
              ))}
            </div>
          </>
        )}
      </fieldset>
    </Modal>
  )
}
